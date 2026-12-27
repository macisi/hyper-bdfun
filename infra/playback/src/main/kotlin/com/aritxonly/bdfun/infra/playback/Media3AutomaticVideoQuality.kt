@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.aritxonly.bdfun.infra.playback

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.SystemClock
import androidx.media3.common.Player
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.TransferListener
import androidx.media3.exoplayer.ExoPlayer
import com.aritxonly.bdfun.core.application.PlaybackDashSource
import com.aritxonly.bdfun.core.application.PlaybackSource
import com.aritxonly.bdfun.core.application.PlaybackVideoOutputMode
import com.aritxonly.bdfun.core.domain.AdaptiveVideoNetwork
import com.aritxonly.bdfun.core.domain.AdaptiveVideoTrack
import com.aritxonly.bdfun.core.domain.AdaptiveVideoViewport
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

internal class Media3AutomaticVideoQuality(
    private val context: Context,
    private val log: ((String) -> Unit)?,
) {
    private val connectivity = context.getSystemService(ConnectivityManager::class.java)
    private var networkIdentity: Network? = null
    private var network = AdaptiveVideoNetwork(cellular = false, metered = true)
    private var nextNetworkReadMs = 0L
    private var viewport: AdaptiveVideoViewport? = null
    private var enabled = false
    private var source: PlaybackSource? = null
    private var indexJob: Job? = null
    private var verificationStarted = false
    private var previousState = Player.STATE_IDLE
    private var ignoreRebufferUntilMs = 0L
    private var rebufferCount = 0L

    @Volatile var activeSession: Media3AutomaticVideoSession? = null
        private set

    fun setEnabled(enabled: Boolean) {
        this.enabled = enabled
        if (!enabled) clear()
    }

    fun setViewport(width: Int, height: Int) {
        viewport = if (width > 0 && height > 0) AdaptiveVideoViewport(width, height) else null
        activeSession?.let { it.runtime = it.runtime.copy(viewport = viewport) }
    }

    fun canAdapt(source: PlaybackSource): Boolean {
        val dash = source.dash ?: return false
        return enabled && !source.audioOnly && !dash.audioOnly &&
            source.videoTarget?.mode == PlaybackVideoOutputMode.Standard &&
            dash.videoTracks.any { it.id == dash.videoQualityId && it.resource != null } &&
            dash.videoTracks.count { it.resource != null && isOrdinaryVideoGrade(it.id) } >= 2
    }

    fun selectOrKeep(source: PlaybackSource, selectFixed: (Int) -> Boolean): Boolean {
        val dash = source.dash ?: return false
        if (!canAdapt(source)) return selectFixed(dash.videoQualityId)
        return activeSession?.dash?.manifest == dash.manifest && this.source?.mediaKey == source.mediaKey
    }

    fun begin(source: PlaybackSource): Media3AutomaticVideoSession? {
        clear()
        if (!canAdapt(source)) return null
        val session = Media3AutomaticVideoSession(checkNotNull(source.dash), log)
        this.source = source
        activeSession = session
        return session
    }

    fun clear() {
        indexJob?.cancel()
        indexJob = null
        activeSession?.let {
            it.runtime = it.runtime.copy(foreground = false)
            it.throughput.updateNetwork(null, foreground = false)
        }
        activeSession = null
        source = null
        verificationStarted = false
        previousState = Player.STATE_IDLE
        rebufferCount = 0L
    }

    fun markSeek() {
        ignoreRebufferUntilMs = SystemClock.elapsedRealtime() + 1_500
    }

    fun observe(player: ExoPlayer, foreground: Boolean, scope: CoroutineScope, transferred: TransferListener) {
        val session = activeSession ?: return
        val now = SystemClock.elapsedRealtime()
        if (now >= nextNetworkReadMs) readNetwork(now)
        val state = player.playbackState
        if (player.currentMediaItem?.hasDashIdentity(session.dash) != true) return
        if (state == Player.STATE_BUFFERING && previousState == Player.STATE_READY
            && player.playWhenReady && foreground && now >= ignoreRebufferUntilMs
        ) rebufferCount++
        previousState = state
        val activeVideo = foreground && player.playWhenReady
        if (!activeVideo && indexJob?.isActive == true) {
            indexJob?.cancel()
            verificationStarted = false
        }
        session.throughput.updateNetwork(networkIdentity, activeVideo)
        val runtime = AdaptiveVideoRuntime(
            foreground = activeVideo,
            viewport = viewport,
            network = network,
            rebufferCount = rebufferCount,
            audioBitrateBps = player.audioFormat?.bitrate?.takeIf { it > 0 }?.toLong(),
        )
        session.runtime = runtime
        if (foreground && player.isPlaying && player.totalBufferedDuration >= 10_000) {
            verifyWhenBuffered(session, scope, transferred)
        }
    }

    private fun readNetwork(now: Long) {
        nextNetworkReadMs = now + 1_000
        val identity = connectivity?.activeNetwork
        val capabilities = identity?.let { connectivity?.getNetworkCapabilities(it) }
        networkIdentity = identity
        network = AdaptiveVideoNetwork(
            cellular = capabilities?.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) == true,
            metered = capabilities?.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED) != true,
        )
    }

    private fun verifyWhenBuffered(
        session: Media3AutomaticVideoSession,
        scope: CoroutineScope,
        transferred: TransferListener,
    ) {
        if (verificationStarted || session.candidates.size < 2) return
        val current = source ?: return
        verificationStarted = true
        indexJob = scope.launch {
            val factory = HyperHttpEngineFactory.createFactory(
                context, current.userAgent, current.headers,
                connectTimeoutMs = 5_000, readTimeoutMs = 10_000, transferListener = transferred,
            )
            val cache = PlaybackReplayCache.wrap(context, DefaultDataSource.Factory(context, factory))
            val verified = verifyAlignedDashRepresentations(
                session.dash.copy(videoQualityId = session.selectedId), cache, session.candidates, log,
            )
            if (activeSession === session) {
                session.acceptVerified(verified)
                log?.invoke("abr verified=${verified.sorted().joinToString(",")} candidates=${session.candidates.sorted().joinToString(",")}")
            }
        }
    }
}

internal class Media3AutomaticVideoSession(
    val dash: PlaybackDashSource,
    private val log: ((String) -> Unit)?,
    clockMs: () -> Long = SystemClock::elapsedRealtime,
) {
    val startupId = dash.videoQualityId
    val tracksById = dash.videoTracks
        .filter { it.resource != null && isOrdinaryVideoGrade(it.id) && it.bandwidth > 0 && it.width > 0 && it.height > 0 }
        .associate { it.id to AdaptiveVideoTrack(it.id, it.width, it.height, it.bandwidth) }
    val throughput = Media3ForegroundVideoRate(dash.videoTracks.mapNotNull {
        it.resource?.let { resource -> resource.url to resource.firstPossibleMediaByte }
    }.toMap(), clockMs)
    @Volatile var runtime = AdaptiveVideoRuntime()
    @Volatile var candidates: Set<Int> = emptySet()
        private set
    @Volatile var verifiedIds: Set<Int> = setOf(startupId)
        private set
    @Volatile var selectedId: Int = startupId
        private set

    @Synchronized
    fun startSelection(startup: Int, candidates: Set<Int>) {
        if (selectedId !in candidates) selectedId = startup
        this.candidates = candidates
        verifiedIds = verifiedIds.takeIf { selectedId in it }?.intersect(candidates) ?: setOf(selectedId)
    }

    @Synchronized
    fun acceptVerified(verified: Set<Int>) {
        verifiedIds = verified.takeIf { selectedId in it }?.intersect(candidates) ?: setOf(selectedId)
    }

    @Synchronized
    fun onQualitySelected(previous: Int, selected: Int) {
        selectedId = selected
        log?.invoke("abr switch from=$previous to=$selected")
    }
}

internal data class AdaptiveVideoRuntime(
    val foreground: Boolean = false,
    val viewport: AdaptiveVideoViewport? = null,
    val network: AdaptiveVideoNetwork = AdaptiveVideoNetwork(cellular = false, metered = true),
    val rebufferCount: Long = 0L,
    val audioBitrateBps: Long? = null,
)

private val ordinaryVideoGrades = setOf(16, 32, 64, 74, 80, 112, 116, 120, 127)

private fun isOrdinaryVideoGrade(id: Int): Boolean = id in ordinaryVideoGrades

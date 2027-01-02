package com.aritxonly.bdfun.infra.playback

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.annotation.OptIn
import androidx.media3.common.*
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.dash.DashMediaSource
import com.aritxonly.bdfun.core.application.*
import com.aritxonly.bdfun.core.domain.*
import com.aritxonly.bdfun.core.domain.buffering.BufferSession
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicLong

/** 保留原解码、音频焦点；支持纯硬解隧道播放（Tunneled Playback）与真实视频轨帧率输出。 */
@OptIn(UnstableApi::class)
class Media3PlaybackController(
    context: Context,
    decoderMode: Int,
    private val buffering: BufferSession,
    private val bufferOptions: () -> Pair<String, Boolean>,
    private val loudnessEq: Boolean,
    diagnosticLog: ((String) -> Unit)? = null,
    tunneledPlayback: Boolean = DEFAULT_TUNNELED_PLAYBACK,
) : PlaybackController {
    private val receivedBytes = AtomicLong()
    override val transferredBytes: Long get() = receivedBytes.get()
    private val transferCounter = Media3TransferByteCounter(receivedBytes)
    private val appContext = context.applicationContext
    private val network = PlaybackNetworkMonitor(appContext, diagnosticLog)
    private val automaticVideo = Media3AutomaticVideoQuality(appContext, diagnosticLog)
    private val built = buildPlayerWithTrackSelector(appContext, decoderMode, buffering, loudnessEq, diagnosticLog, network, automaticVideo)
    val player: ExoPlayer = built.player
    internal val trackSelector = built.trackSelector
    private val diagnostics = diagnosticLog?.let { PlaybackDiagnostics(appContext, it) }
    private val mutableState = MutableStateFlow(PlaybackSnapshot())
    override val state = mutableState.asStateFlow()
    private val mutableVideoFrameRate = MutableStateFlow(0f)
    /** 当前选中视频轨的真实帧率（`Format.frameRate`）；未知时为 `0f`。 */
    val videoFrameRate: StateFlow<Float> = mutableVideoFrameRate.asStateFlow()
    private val mutableAudioTrackInfo = MutableStateFlow(PlaybackAudioTrackInfo())
    override val audioTrackInfo: StateFlow<PlaybackAudioTrackInfo> = mutableAudioTrackInfo.asStateFlow()
    private val mutableAudioFallbackActive = MutableStateFlow(false)
    override val audioFallbackActive: StateFlow<Boolean> = mutableAudioFallbackActive.asStateFlow()
    private val telemetryCollector = Media3TelemetryCollector { if (!released) sampleTelemetry() }
    override val telemetry: StateFlow<PlaybackTelemetry> = telemetryCollector.telemetry
    override fun sampleTelemetry(): PlaybackTelemetry = telemetryCollector.sample(player, mutableAudioTrackInfo.value, lastSource, transferredBytes)
    override val currentMediaUrl: String?
        get() = lastSource?.let { it.castUrl?.takeIf(String::isNotBlank) ?: it.videoUrl }
            ?.takeIf { it.isNotBlank() }
    private val listeners = CopyOnWriteArrayList<PlaybackController.Listener>()
    private var released = false
    private var lastSource: PlaybackSource? = null
    private var sourceRevision = 0L
    private var retryCount = 0
    private val recoveryScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val videoHandoff = Media3VideoHandoff(player)
    val videoOutputTarget = videoHandoff.target; private var retryJob: Job? = null; private var mediaKey: String? = null
    private var tunneledSetting = tunneledPlayback; private var tunnelingFallbackDone = false
    private var userAudioOnly = false; private var appInBackground = false; private var inPipMode = false
    internal val spatializerMonitor = HyperAudioSpatializerMonitor(appContext) { syncAudioPolicy() }
    val tunneledPlaybackActive: Boolean get() = trackSelector.parameters.tunnelingEnabled
    val audioOffloadActive: Boolean get() = trackSelector.parameters.audioOffloadPreferences.audioOffloadMode == TrackSelectionParameters.AudioOffloadPreferences.AUDIO_OFFLOAD_MODE_ENABLED
    var spatialAudioPreferred: Boolean = false; private set

    private var dashMediaKey: String? = null
    private var dashManifestSignature: String? = null
    private var dashTracks: List<PlaybackDashTrack> = emptyList()
    private var dashQuality = 0
    private var pendingDashQuality: Int? = null
    private var dashFallbackDone = false
    private var dashAudioFallbackDone = false
    private var fullDashSource: PlaybackSource? = null
    private var renderedFirstFrame = false
    private var tunneledRenderedFirstFrame = false
    private var dashWatchdogJob: Job? = null
    private var audioPreference = PlaybackAudioPreference.Auto
    private val sourceRefresh = Media3SourceRefreshCoordinator(recoveryScope, object : Media3RefreshHost {
        override fun currentPositionMs() = this@Media3PlaybackController.currentPositionMs()
        override fun currentAutoPlay() = player.playWhenReady || player.isPlaying
        override fun currentSpeed() = player.playbackParameters.speed
        override fun isRevisionCurrent(revision: Long) = !released && revision == sourceRevision
        override fun commitRefreshedSource(source: PlaybackSource) {
            retryCount = 0; dashFallbackDone = false; dashAudioFallbackDone = false; fullDashSource = null; tunnelingFallbackDone = false
            mutableAudioFallbackActive.value = false; prepareSource(source, recovering = true)
        }
    })
    private val observer = object : Player.Listener {
        override fun onRenderedFirstFrame() {
            renderedFirstFrame = true; if (tunneledPlaybackActive) tunneledRenderedFirstFrame = true
            dashWatchdogJob?.cancel(); refreshVideoFrameRate(); sampleTelemetry(); listeners.forEach { it.onRenderedFirstFrame() }
        }
        override fun onVideoSizeChanged(videoSize: VideoSize) { refreshVideoFrameRate(); refresh() }
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            refresh(); if (isPlaying) mutableState.value = mutableState.value.copy(ended = false); listeners.forEach { it.onPlayingChanged(isPlaying) }
        }
        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) { refresh() }
        override fun onPlaybackStateChanged(playbackState: Int) {
            refreshVideoFrameRate(); refresh(); listeners.forEach { it.onPhaseChanged(mutableState.value.phase) }
        }
        override fun onTracksChanged(tracks: Tracks) {
            pendingDashQuality?.let { applyDashVideoQuality(it, allowSupportedFallback = true) }
            if (audioPreference != PlaybackAudioPreference.Auto && dashMediaKey != null) applyDashAudioPreferenceOverride(player, audioPreference)
            refreshVideoFrameRate(); syncAudioPolicy(); sampleTelemetry(); refresh()
        }
        override fun onPlayerError(error: PlaybackException) = handlePlayerError(error)
    }
    init {
        HyperMediaPreloadManager.init(appContext); syncTunnelingMode(); syncAudioPolicy()
        player.addListener(observer); player.addAnalyticsListener(telemetryCollector); diagnostics?.let(player::addAnalyticsListener)
    }
    fun setTunneledPlaybackEnabled(enabled: Boolean) {
        if (released || tunneledSetting == enabled) return
        tunneledSetting = enabled; if (enabled) tunnelingFallbackDone = false; syncTunnelingMode()
    }
    override fun setBackgroundAudioOnly(enabled: Boolean) = setAudioModeState(userAudioOnly, enabled, inPip = false)
    override fun setAudioModeState(userAudioOnly: Boolean, appInBackground: Boolean, inPip: Boolean) {
        if (released || (this.userAudioOnly == userAudioOnly && this.appInBackground == appInBackground && inPipMode == inPip)) return
        this.userAudioOnly = userAudioOnly; this.appInBackground = appInBackground; inPipMode = inPip
        val policy = resolvePlaybackModePolicy(userAudioOnly, appInBackground, inPip, player.playbackParameters.speed, loudnessEq)
        if (videoHandoff.primaryVideoEnabled != policy.videoTrackEnabled) videoHandoff.setEnabled(policy.videoTrackEnabled)
        built.loadControl.videoTrackEnabled = policy.videoTrackEnabled
        syncTunnelingMode(); syncAudioPolicy()
    }
    private fun syncAudioPolicy(speed: Float = player.playbackParameters.speed) {
        if (released) return
        val policy = resolvePlaybackModePolicy(userAudioOnly, appInBackground, inPipMode, speed, loudnessEq)
        spatialAudioPreferred = syncHyperAudioPolicy(trackSelector, spatializerMonitor.currentState,
            player.audioFormat, player.currentTracks, policy.audioOffloadEnabled, speed, loudnessEq)
        mutableAudioTrackInfo.value = resolveMedia3AudioTrackInfo(player.audioFormat, player.currentTracks, spatialAudioPreferred)
    }
    private fun syncTunnelingMode(speed: Float = player.playbackParameters.speed) {
        if (released) return
        applyMedia3TunnelingParameters(trackSelector, resolveTunneledPlaybackEnabled(
            tunneledSetting, loudnessEq, speed, videoHandoff.primaryVideoEnabled, tunnelingFallbackDone))
    }
    private fun refreshVideoFrameRate() {
        if (released) return
        val fps = resolveMedia3VideoFrameRate(player.videoFormat, player.currentTracks, dashQuality)
        if (fps != mutableVideoFrameRate.value) mutableVideoFrameRate.value = fps
    }

    private fun handlePlayerError(error: PlaybackException) {
        buffering.invalidate(); val source = lastSource
        // 当前会话尚未在硬解隧道模式下成功出帧时，若隧道初始化/切换异常，自动关闭隧道重起。
        val flacDecoderError = isFlacDecoderError(error)
        if (!flacDecoderError && !tunneledRenderedFirstFrame && !tunnelingFallbackDone &&
            tunneledPlaybackActive && source != null) {
            tunnelingFallbackDone = true; syncTunnelingMode()
            prepareSource(source.copy(resumePositionMs = maxOf(source.resumePositionMs, currentPositionMs()).coerceAtLeast(0L)), recovering = true); return
        }
        val failure = PlaybackFailure(error.errorCodeName, error.message)
        mutableState.value = mutableState.value.copy(error = failure)
        if (sourceRefresh.shouldRefreshOnError(source, error) && sourceRefresh.tryRefresh(
                sourceRevision, source, force = true, requestedPositionMs = currentPositionMs(),
                requestedAutoPlay = player.playWhenReady || player.isPlaying, onFallback = { completePlayerError(source, failure, flacDecoderError) })) return
        completePlayerError(source, failure, flacDecoderError)
    }

    private fun completePlayerError(source: PlaybackSource?, failure: PlaybackFailure, flacDecoderError: Boolean) {
        if (source != null && shouldFallbackDashAudio(source.dash?.manifest, dashAudioFallbackDone, failure.code, flacDecoderError)) {
            fullDashSource = source; dashAudioFallbackDone = true; audioPreference = PlaybackAudioPreference.Standard
            mutableAudioFallbackActive.value = true
            val stripped = source.dash?.let { it.copy(manifest = stripNonStandardDashAudio(it.manifest)) }
            prepareSource(source.copy(dash = stripped, resumePositionMs = currentPositionMs().coerceAtLeast(0L)), recovering = true); return
        }
        if (!renderedFirstFrame && !dashFallbackDone && source?.dash != null) { dashFallbackDone = true; clearDash(); prepareSource(source.copy(dash = null), recovering = true); return }
        if (!retryNetworkFailure(failure)) listeners.forEach { it.onError(failure) }
    }

    override fun currentPositionMs(): Long = if (released) 0L else player.currentPosition

    override fun refresh(): PlaybackSnapshot {
        if (released) return mutableState.value
        network.update(player)
        diagnostics?.sample(player, transferredBytes)
        refreshVideoFrameRate()
        automaticVideo.observe(player, !appInBackground && videoHandoff.primaryVideoEnabled, recoveryScope, transferCounter)
        val phase = player.playbackPhase()
        val (owner, enabled) = bufferOptions()
        buffering.configure(owner, enabled)
        buffering.sample(SystemClock.elapsedRealtime(), player.isPlaying,
            phase == PlaybackPhase.Buffering, phase == PlaybackPhase.Ended)
        val next = player.capturePlaybackSnapshot(mutableState.value, phase, videoHandoff.videoSize)
        if (next != mutableState.value) mutableState.value = next
        return mutableState.value
    }

    override fun prepare(source: PlaybackSource) = prepare(source, null)

    override fun prepare(source: PlaybackSource, refresher: PlaybackSourceRefresher?) {
        if (released) return
        videoHandoff.showPrimary(source.videoTarget)
        val dash = source.dash
        if (dash != null && canSwitchDashInPlace(source) && automaticVideo.selectOrKeep(source, ::selectDashQuality)) {
            lastSource = source; sourceRefresh.updateRefresher(sourceRevision, refresher); refresh(); return
        }
        prepareSource(source, recovering = false, refresher = refresher)
    }

    override fun updateSourceRefresher(refresher: PlaybackSourceRefresher?) {
        if (!released) sourceRefresh.updateRefresher(sourceRevision, refresher)
    }

    override fun selectVideoQuality(qualityId: Int): Boolean =
        !released && dashMediaKey != null && dashMediaKey == mediaKey && selectDashQuality(qualityId)

    private fun canSwitchDashInPlace(source: PlaybackSource): Boolean {
        val dash = source.dash ?: return false
        return dashMediaKey != null && dashMediaKey == source.mediaKey &&
            dashManifestSignature == dash.manifest.playbackSignature()
    }

    private fun prepareSource(source: PlaybackSource, recovering: Boolean, refresher: PlaybackSourceRefresher? = null) {
        if (released) return
        if (recovering) videoHandoff.showPrimary(source.videoTarget)
        if (!recovering) {
            sourceRevision++; retryJob?.cancel(); retryCount = 0
            sourceRefresh.bind(sourceRevision, refresher)
            dashFallbackDone = false; dashAudioFallbackDone = false; fullDashSource = null; tunnelingFallbackDone = false
            tunneledRenderedFirstFrame = false; mutableVideoFrameRate.value = 0f; telemetryCollector.reset()
        }
        lastSource = source
        val continued = continuePlaybackSource(mediaKey, source, refresh())
        if (!recovering && continued.mediaKey != mediaKey) {
            audioPreference = PlaybackAudioPreference.Auto
            applyDashAudioPreferenceOverride(player, PlaybackAudioPreference.Auto)
        }
        val targetSpeed = continued.speed.coerceAtLeast(0.1f)
        syncTunnelingMode(speed = targetSpeed)
        syncAudioPolicy(speed = targetSpeed)
        buffering.begin(source.mediaKey ?: source.videoUrl)
        val adaptive = automaticVideo.begin(source)
        val transfer = adaptive?.let { Media3TransferByteCounter(receivedBytes, it.throughput) } ?: transferCounter
        val data = buildMedia3DataSourceFactory(appContext, network, transfer, source)
        val dash = source.dash
        val media = HyperMediaPreloadManager.consumeOrBuildMediaSource(continued.mediaKey, source, data, player.playbackLooper, recovering)
        mutableState.value = mutableState.value.copy(error = null)
        if (!recovering) mutableAudioFallbackActive.value = false
        mediaKey = continued.mediaKey
        renderedFirstFrame = false
        if (dash != null && media is DashMediaSource) {
            dashMediaKey = continued.mediaKey; dashManifestSignature = dash.manifest.playbackSignature()
            dashTracks = dash.videoTracks; dashQuality = dash.videoQualityId
            pendingDashQuality = dash.videoQualityId.takeIf { adaptive == null }
            if (!dash.audioOnly) { applyInitialDashVideoParameters(player, dash, adaptive != null); armDashWatchdog() }
            else { dashWatchdogJob?.cancel(); dashWatchdogJob = null }
        } else { clearDash() }
        player.setMediaSource(media, continued.resumePositionMs.coerceAtLeast(0))
        player.prepare(); player.playWhenReady = continued.autoPlay
        player.playbackParameters = PlaybackParameters(targetSpeed, 1f); refresh(); sampleTelemetry()
    }

    fun attachVideoOutput(output: Media3VideoHandoffOutput) { if (!released) videoHandoff.attach(output) }
    fun detachVideoOutput(output: Media3VideoHandoffOutput) = videoHandoff.detach(output)
    fun setVideoEnabled(enabled: Boolean) {
        if (released) return
        videoHandoff.setEnabled(enabled)
        built.loadControl.videoTrackEnabled = enabled
        syncTunnelingMode(); syncAudioPolicy()
    }

    override fun setAutomaticVideoQuality(enabled: Boolean) {
        built.loadControl.automaticVideoQuality = enabled
        automaticVideo.setEnabled(enabled)
    }

    override fun setVideoViewport(widthPx: Int, heightPx: Int) = automaticVideo.setViewport(widthPx, heightPx)

    private fun armDashWatchdog() {
        dashWatchdogJob?.cancel()
        val revision = sourceRevision
        dashWatchdogJob = recoveryScope.launch {
            val watch = DashStartupWatch(transferredBytes)
            do {
                delay(2_000)
                if (released || renderedFirstFrame || dashFallbackDone || revision != sourceRevision) return@launch
            } while (!watch.expired(transferredBytes, player.playWhenReady && videoHandoff.primaryVideoEnabled, player.playbackState == Player.STATE_READY))
            val source = lastSource ?: return@launch
            if (released || renderedFirstFrame || dashFallbackDone || revision != sourceRevision || source.dash == null) return@launch
            dashFallbackDone = true; clearDash(); prepareSource(source.copy(dash = null), recovering = true)
        }
    }

    private fun applyDashVideoQuality(qualityId: Int, allowSupportedFallback: Boolean = false): Boolean {
        val actualId = applyDashVideoQualityOverride(
            player, dashTracks, qualityId, videoHandoff.primaryVideoEnabled, allowSupportedFallback,
        ) ?: return false
        pendingDashQuality = null
        dashQuality = actualId
        refreshVideoFrameRate()
        return true
    }

    private fun selectDashQuality(qualityId: Int): Boolean {
        if (dashTracks.none { it.id == qualityId }) return false
        if (player.currentTracks.groups.isEmpty()) { pendingDashQuality = qualityId; dashQuality = qualityId; return true }
        return applyDashVideoQuality(qualityId)
    }

    private fun clearDash() {
        dashWatchdogJob?.cancel(); dashWatchdogJob = null; dashMediaKey = null; dashManifestSignature = null
        dashTracks = emptyList(); dashQuality = 0; pendingDashQuality = null; automaticVideo.clear()
    }

    private fun retryNetworkFailure(failure: PlaybackFailure): Boolean {
        if (released || lastSource == null) return false
        val waitMs = playbackNetworkRetryDelay(failure.code, retryCount) ?: return false
        val revision = sourceRevision; retryCount++; retryJob?.cancel()
        retryJob = recoveryScope.launch {
            delay(waitMs)
            if (released || revision != sourceRevision) return@launch
            val current = refresh(); val source = lastSource ?: return@launch
            if (retryCount <= 1) {
                player.seekTo(current.positionMs); player.playWhenReady = current.playWhenReady; player.prepare(); refresh()
            } else {
                prepareSource(source.copy(resumePositionMs = current.positionMs, autoPlay = current.playWhenReady, speed = current.speed), recovering = true)
            }
        }
        return true
    }

    override fun play() {
        if (released) return
        val restartPos = playbackRestartPositionMs(player.playbackState == Player.STATE_ENDED)
        if (sourceRefresh.tryRefresh(sourceRevision, lastSource, force = false,
                requestedPositionMs = restartPos, requestedAutoPlay = true, onFallback = { performPlay(restartPos) })) return
        performPlay(restartPos)
    }

    private fun performPlay(restartPos: Long?) {
        if (released) return
        if (player.playbackState == Player.STATE_IDLE && player.playerError != null &&
            player.currentMediaItem != null && lastSource != null) { retryJob?.cancel(); player.prepare() }
        restartPos?.let { player.seekTo(it); mutableState.value = mutableState.value.copy(ended = false) }; player.play(); refresh()
    }
    override fun pause() {
        if (released) return
        sourceRefresh.updatePendingAutoPlay(sourceRevision, false); player.pause(); refresh()
    }
    override fun seekTo(positionMs: Long) {
        if (released) return
        val target = positionMs.coerceAtLeast(0L)
        automaticVideo.markSeek()
        if (sourceRefresh.tryRefresh(sourceRevision, lastSource, force = false,
                requestedPositionMs = target, onFallback = { if (!released) { player.seekTo(target); refresh() } })) return
        player.seekTo(target); refresh()
    }
    override fun setScrubbingMode(scrubbing: Boolean) { if (!released) applyMedia3ScrubbingSeekParameters(player, scrubbing) }
    override fun selectAudioPreference(preference: PlaybackAudioPreference): Boolean {
        if (released) return false
        val fallbackSource = fullDashSource
        audioPreference = preference; dashAudioFallbackDone = false; mutableAudioFallbackActive.value = false
        if (fallbackSource != null && preference != PlaybackAudioPreference.Standard) {
            fullDashSource = null; prepareSource(fallbackSource.copy(resumePositionMs = currentPositionMs().coerceAtLeast(0L)), recovering = true); return true
        }
        if (dashMediaKey == null || dashMediaKey != mediaKey) return false
        val applied = if (player.currentTracks.groups.isEmpty()) true else applyDashAudioPreferenceOverride(player, preference)
        if (applied) syncAudioPolicy(); return applied
    }
    override fun seekToAndPlay(positionMs: Long) {
        if (released) return
        val target = positionMs.coerceAtLeast(0L)
        automaticVideo.markSeek()
        if (sourceRefresh.tryRefresh(sourceRevision, lastSource, force = false,
                requestedPositionMs = target, requestedAutoPlay = true, onFallback = { performSeekAndPlay(target) })) return
        performSeekAndPlay(target)
    }
    private fun performSeekAndPlay(positionMs: Long) {
        if (released) return
        player.seekTo(positionMs); mutableState.value = mutableState.value.copy(ended = false); player.playWhenReady = true; player.play(); refresh()
    }
    override fun setSpeed(speed: Float) {
        if (released) return
        val clamped = speed.coerceAtLeast(0.1f)
        syncTunnelingMode(speed = clamped); syncAudioPolicy(speed = clamped)
        player.playbackParameters = PlaybackParameters(clamped, 1f); refresh()
    }
    override fun setVolume(volume: Float) { if (!released) player.volume = volume.coerceIn(0f, 1f) }

    override fun acknowledgeEnd() { mutableState.value = mutableState.value.copy(ended = false) }
    override fun addListener(listener: PlaybackController.Listener) { listeners.addIfAbsent(listener) }
    override fun removeListener(listener: PlaybackController.Listener) { listeners.remove(listener) }

    override fun release() {
        if (Looper.myLooper() != player.applicationLooper) {
            Handler(player.applicationLooper).post { release() }; return
        }
        if (released) return
        refresh(); buffering.finish(); released = true; sourceRevision++; sourceRefresh.cancel(); recoveryScope.cancel()
        player.removeListener(observer); listeners.clear(); spatializerMonitor.release()
        player.release(); clearDash(); mutableVideoFrameRate.value = 0f; telemetryCollector.reset()
        mutableState.value = mutableState.value.copy(playing = false, playWhenReady = false, phase = PlaybackPhase.Idle)
    }
}

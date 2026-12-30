package com.aritxonly.bdfun.infra.playback

import android.app.Notification
import android.content.BroadcastReceiver
import android.content.Context
import com.aritxonly.bdfun.core.application.ForegroundMediaSession
import com.aritxonly.bdfun.core.application.MediaControlsRegistry
import com.aritxonly.bdfun.core.application.MediaQueueEntry
import com.aritxonly.bdfun.core.application.PlaybackController
import com.aritxonly.bdfun.core.application.PlaybackPhase
import com.aritxonly.bdfun.core.application.PlaybackSnapshot
import com.aritxonly.bdfun.core.domain.playbackIntentIsPlaying
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

data class MediaSessionQueueCallbacks(
    val onQueueSelected: (Int) -> Unit = {},
    val onNext: (() -> Unit)? = null,
    val onPrevious: (() -> Unit)? = null,
)

/**
 * 系统媒体控件：锁屏 / 通知栏 / 蓝牙耳机都能控制播放。
 * 使用 Media3 [androidx.media3.session.MediaSession] + MediaStyle 通知（播放仍在前台 Activity）。
 */
class MediaPlaybackSession(
    context: Context,
    private val notifications: PlaybackMediaNotificationCoordinator,
    private val registry: MediaControlsRegistry,
    private val actionReceiver: Class<out BroadcastReceiver>,
    private val playback: PlaybackController,
    title: String,
    artist: String,
    artworkUrl: String? = null,
    shareUrl: String = "",
    private val callbacks: MediaSessionQueueCallbacks = MediaSessionQueueCallbacks(),
) : ForegroundMediaSession, NotificationPageHost {
    companion object {
        const val ACTION_TOGGLE = "com.aritxonly.bdfun.MEDIA_TOGGLE"
        const val ACTION_REWIND = "com.aritxonly.bdfun.MEDIA_REWIND"
        const val ACTION_FORWARD = "com.aritxonly.bdfun.MEDIA_FORWARD"
        const val ACTION_PREV = "com.aritxonly.bdfun.MEDIA_PREV"
        const val ACTION_NEXT = "com.aritxonly.bdfun.MEDIA_NEXT"
    }

    private val appContext = context.applicationContext
    private var title = title
    private var artist = artist
    private var artworkUrl = artworkUrl
    private var shareUrl = shareUrl
    private var lastPlaying: Boolean? = null
    @Volatile
    private var released = false
    private var artworkJob: Job? = null
    private var artwork: CachedArtwork? = notifications.artworkFor(artworkUrl)
    private var lastDuration = 0L
    private var queue: List<MediaQueueEntry> = emptyList()
    private var queueIndex = -1
    private val scope = CoroutineScope(Dispatchers.Main.immediate + SupervisorJob())

    private val session = notifications.session(appContext)
    private val player = notifications.player(appContext)
    private val ownsSession get() = !released && notifications.isActivePage(this)
    private val transportHandler = createForegroundTransportHandler(
        playback = playback,
        skipNext = ::next,
        skipPrevious = ::previous,
        selectQueue = { index -> if (index in queue.indices) callbacks.onQueueSelected(index) },
    )

    init {
        notifications.ensureChannel(appContext)
        notifications.attachPage(this)
        if (artwork == null) loadArtwork(artworkUrl)
    }

    override fun onAcquireControl() = takeControl()

    override fun currentNotificationOrNull(): Notification = currentNotification()

    internal fun takeControl() {
        registry.attach(this)
        player.setTransportHandler(transportHandler)
        val art = artwork
        val cover = artworkUrl
        if (!cover.isNullOrBlank() && art != null) notifications.rememberArtwork(cover, art)
        updateMetadata()
        publishQueue()
        lastPlaying = null
        val snapshot = playback.state.value
        if (snapshot.phase != PlaybackPhase.Idle) onPlayerState(snapshot)
    }

    override fun updateMedia(title: String, artist: String, artworkUrl: String?, shareUrl: String) {
        if (released || (this.title == title && this.artist == artist &&
                this.artworkUrl == artworkUrl && this.shareUrl == shareUrl)) return
        val coverChanged = this.artworkUrl != artworkUrl
        this.title = title
        this.artist = artist
        this.shareUrl = shareUrl
        if (coverChanged) {
            this.artworkUrl = artworkUrl
            artworkJob?.cancel()
            artwork = notifications.artworkFor(artworkUrl)
            if (artwork == null) loadArtwork(artworkUrl)
        }
        if (!ownsSession) return
        updateMetadata()
        lastPlaying?.let(::notifyState)
    }

    override fun updateQueue(entries: List<MediaQueueEntry>, currentIndex: Int) {
        if (released) return
        queue = entries
        queueIndex = currentIndex
        if (ownsSession) publishQueue()
    }

    private fun publishQueue() {
        player.updateQueue(queue, queueIndex)
    }

    private fun loadArtwork(url: String?) {
        if (url.isNullOrBlank()) return
        artworkJob = scope.launch {
            val cached = notifications.resolveArtwork(url, appContext) ?: return@launch
            if (!released && artworkUrl == url) {
                artwork = cached
                if (ownsSession) {
                    updateMetadata()
                    lastPlaying?.let(::notifyState)
                }
            }
        }
    }

    private fun currentMetadata() = SessionMediaMetadata(
        title = title,
        artist = artist,
        shareUrl = shareUrl,
        artwork = artwork?.bitmap,
        artworkData = artwork?.data?.takeIf { it.isNotEmpty() },
        durationMs = lastDuration,
    )

    private fun updateMetadata() {
        player.updateMediaMetadata(currentMetadata())
    }

    override fun toggle() = transportHandler.onToggle()

    override fun seekBy(deltaMs: Long) = transportHandler.onSeekBy(deltaMs)

    override fun next() {
        val customNext = callbacks.onNext
        if (customNext != null) {
            customNext.invoke()
        } else if (queueIndex + 1 in queue.indices) {
            callbacks.onQueueSelected(queueIndex + 1)
        }
    }

    override fun previous() {
        val customPrev = callbacks.onPrevious
        if (customPrev != null) {
            customPrev.invoke()
        } else if (queueIndex - 1 in queue.indices) {
            callbacks.onQueueSelected(queueIndex - 1)
        }
    }

    override fun onPlayerState(snapshot: PlaybackSnapshot) {
        if (!ownsSession) return
        val playing = playbackIntentIsPlaying(snapshot.ended, snapshot.playWhenReady)
        if (snapshot.durationMs > 0L && snapshot.durationMs != lastDuration) {
            lastDuration = snapshot.durationMs
            updateMetadata()
        }
        player.updatePlayback(snapshot)
        if (lastPlaying != playing) {
            lastPlaying = playing
            notifyState(playing)
        }
    }

    private fun notifyState(playing: Boolean) {
        if (released) return
        val generation = notifications.currentNotificationGeneration()
        val notification = runCatching { buildStateNotification(playing) }.getOrNull() ?: return
        notifications.publishNotification(appContext, generation, { released || !ownsSession }, notification)
    }

    /** 保活服务使用页面当前的通知样式和同一个 Media3 会话。 */
    internal fun currentNotification(): Notification {
        val snapshot = playback.state.value
        return buildStateNotification(playbackIntentIsPlaying(snapshot.ended, snapshot.playWhenReady))
    }

    private fun buildStateNotification(playing: Boolean): Notification =
        TeakMediaNotificationProvider.buildMediaNotification(
            context = appContext,
            session = session,
            meta = currentMetadata(),
            playing = playing,
            contentIntent = notifications.resolveContentIntent(appContext),
            target = MediaNotificationActionTarget.PageBroadcast(actionReceiver),
        )

    override fun release() {
        if (released) return
        released = true
        scope.cancel()
        registry.detach(this)
        notifications.releasePage(this)
    }
}

package com.aritxonly.bdfun.infra.playback

import android.app.Notification
import android.content.BroadcastReceiver
import android.content.Context
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.toBitmap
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
import kotlinx.coroutines.withContext

/**
 * 系统媒体控件：锁屏 / 通知栏 / 蓝牙耳机都能控制播放。
 * 使用 Media3 [androidx.media3.session.MediaSession] + MediaStyle 通知（播放仍在前台 Activity）。
 */
class MediaPlaybackSession(
    context: Context,
    private val registry: MediaControlsRegistry,
    private val actionReceiver: Class<out BroadcastReceiver>,
    private val playback: PlaybackController,
    title: String,
    artist: String,
    artworkUrl: String? = null,
    shareUrl: String = "",
    private val onQueueSelected: (Int) -> Unit = {},
    private val onNext: (() -> Unit)? = null,
    private val onPrevious: (() -> Unit)? = null,
) : ForegroundMediaSession {
    companion object {
        const val ACTION_TOGGLE = "com.aritxonly.bdfun.MEDIA_TOGGLE"
        const val ACTION_REWIND = "com.aritxonly.bdfun.MEDIA_REWIND"
        const val ACTION_FORWARD = "com.aritxonly.bdfun.MEDIA_FORWARD"
        const val ACTION_PREV = "com.aritxonly.bdfun.MEDIA_PREV"
        const val ACTION_NEXT = "com.aritxonly.bdfun.MEDIA_NEXT"
    }

    private val appContext = context.applicationContext
    private val manager = PlaybackNotificationArbiter.notificationManager(appContext)
    private var title = title
    private var artist = artist
    private var artworkUrl = artworkUrl
    private var shareUrl = shareUrl
    private var lastPlaying: Boolean? = null
    private var released = false
    private var artworkJob: Job? = null
    private var artwork: CachedArtwork? = PlaybackNotificationArbiter.artworkFor(artworkUrl)
    private var lastDuration = 0L
    private var queue: List<MediaQueueEntry> = emptyList()
    private var queueIndex = -1
    /** 通知的 binder 调用偶尔会阻塞近 1 秒，不能压在 compose 的主线程上。 */
    private val notificationExecutor = java.util.concurrent.Executors.newSingleThreadExecutor()
    private val scope = CoroutineScope(Dispatchers.Main.immediate + SupervisorJob())

    private val session = PlaybackNotificationArbiter.session(appContext)
    private val player = PlaybackNotificationArbiter.player(appContext)
    private val ownsSession get() = !released && PlaybackNotificationArbiter.pageSession === this
    private val transportHandler = object : SessionTransportHandler {
        override fun onPlay() = playback.play()
        override fun onPause() = playback.pause()
        override fun onSeekTo(positionMs: Long) = playback.seekTo(positionMs.coerceAtLeast(0L))
        override fun onSeekBy(deltaMs: Long) = seekBy(deltaMs)
        override fun onSkipToNext() = next()
        override fun onSkipToPrevious() = previous()
        override fun onSelectQueueItem(index: Int) {
            if (index in queue.indices) onQueueSelected(index)
        }
        override fun onStop() = playback.pause()
    }

    init {
        PlaybackNotificationArbiter.createChannel(appContext)
        PlaybackNotificationArbiter.attachPageSession(this)
        if (artwork == null) loadArtwork(artworkUrl)
    }

    internal fun takeControl() {
        registry.attach(this)
        player.setTransportHandler(transportHandler)
        val art = artwork
        val cover = artworkUrl
        if (cover != null && art != null) PlaybackNotificationArbiter.rememberArtwork(cover, art)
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
            artwork = PlaybackNotificationArbiter.artworkFor(artworkUrl)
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

    /** 异步拉取视频封面，塞进媒体控件与通知。 */
    private fun loadArtwork(url: String?) {
        if (url.isNullOrBlank()) return
        artworkJob = scope.launch {
            val cached = runCatching {
                withContext(Dispatchers.IO) {
                    val result = SingletonImageLoader.get(appContext).execute(
                        ImageRequest.Builder(appContext)
                            .data(url)
                            .size(512)
                            .allowHardware(false)
                            .build(),
                    )
                    val bitmap = (result as? SuccessResult)?.image?.toBitmap() ?: return@withContext null
                    CachedArtwork(bitmap, encodeNotificationArtwork(bitmap) ?: ByteArray(0))
                }
            }.getOrNull()
            if (cached != null && !released && artworkUrl == url) {
                artwork = cached
                if (ownsSession) {
                    PlaybackNotificationArbiter.rememberArtwork(url, cached)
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

    override fun toggle() {
        // 播完后 playWhenReady 仍是 true，按它判会变成“再暂停一次”，这里要能重播。
        val tick = playback.refresh()
        if (playbackIntentIsPlaying(tick.ended, tick.playWhenReady)) playback.pause() else playback.play()
    }

    override fun seekBy(deltaMs: Long) {
        val duration = playback.refresh().durationMs.coerceAtLeast(0L)
        val target = (playback.refresh().positionMs + deltaMs).coerceIn(0L, duration)
        playback.seekTo(target)
    }

    override fun next() {
        if (onNext != null) {
            onNext.invoke()
        } else if (queueIndex + 1 in queue.indices) {
            onQueueSelected(queueIndex + 1)
        }
    }

    override fun previous() {
        if (onPrevious != null) {
            onPrevious.invoke()
        } else if (queueIndex - 1 in queue.indices) {
            onQueueSelected(queueIndex - 1)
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
        val notification = runCatching { buildStateNotification(playing) }.getOrNull() ?: return
        runCatching {
            notificationExecutor.execute {
                if (released) return@execute
                runCatching { manager.notify(PlaybackNotificationArbiter.NOTIFICATION_ID, notification) }
            }
        }
    }

    /** 保活服务使用页面当前的通知样式和同一个 Media3 会话。 */
    internal fun currentNotification(): Notification {
        val snapshot = playback.state.value
        return buildStateNotification(playbackIntentIsPlaying(snapshot.ended, snapshot.playWhenReady))
    }

    private fun buildStateNotification(playing: Boolean): Notification =
        TeakMediaNotificationProvider.buildPageNotification(
            context = appContext,
            actionReceiver = actionReceiver,
            session = session,
            meta = currentMetadata(),
            playing = playing,
        )

    override fun release() {
        if (released) return
        released = true
        notificationExecutor.shutdownNow()
        scope.cancel()
        registry.detach(this)
        PlaybackNotificationArbiter.releasePageSession(this, appContext)
    }
}

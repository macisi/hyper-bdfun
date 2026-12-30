@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.aritxonly.bdfun.infra.playback

import android.app.Notification
import android.app.PendingIntent
import android.content.Intent
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.toBitmap
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.aritxonly.bdfun.core.application.BackgroundDiscPlayback
import com.aritxonly.bdfun.core.application.PlaybackSnapshot
import com.aritxonly.bdfun.core.domain.AUDIO_QUICK_SEEK_STEP_MS
import com.aritxonly.bdfun.core.domain.computeAudioQuickSeekTarget
import com.aritxonly.bdfun.core.domain.playbackIntentIsPlaying
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 后台播放保活：继承 Media3 [MediaSessionService] 以满足 Android 17 后台音频规范，
 * 只负责前台通知和进程存活，真正的 ExoPlayer 仍由 [playback] 持有。
 */
abstract class PlaybackForegroundService : MediaSessionService() {
    protected abstract val playback: BackgroundDiscPlayback

    companion object {
        const val ACTION_START = "com.aritxonly.bdfun.BG_PLAYBACK_START"
        const val ACTION_TOGGLE = "com.aritxonly.bdfun.BG_PLAYBACK_TOGGLE"
        const val ACTION_REWIND = "com.aritxonly.bdfun.BG_PLAYBACK_REWIND"
        const val ACTION_FORWARD = "com.aritxonly.bdfun.BG_PLAYBACK_FORWARD"
        const val ACTION_PREV = "com.aritxonly.bdfun.BG_PLAYBACK_PREV"
        const val ACTION_NEXT = "com.aritxonly.bdfun.BG_PLAYBACK_NEXT"
        const val ACTION_STOP = "com.aritxonly.bdfun.BG_PLAYBACK_STOP"
    }

    private data class NotificationContent(
        val title: String,
        val artist: String,
        val url: String,
        val playing: Boolean,
        val art: CachedArtwork?,
        val targetKey: String,
        val detached: Boolean,
    )

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var sessionObserver: Job? = null
    private var foreground = false
    private var boundPlayer: SessionPlayerAdapter? = null
    private var lastContent: NotificationContent? = null
    private var artUrl: String? = null
    private var artCache: CachedArtwork? = null

    private val transportHandler = object : SessionTransportHandler {
        override fun onPlay() {
            // 播完后 playWhenReady 仍是 true，只看它会漏掉「点播放重播」。
            val tick = playback.playbackSnapshot
            if (!playbackIntentIsPlaying(tick.ended, tick.playWhenReady)) playback.togglePlayPause()
        }

        override fun onPause() {
            // 播完时并不在播，按暂停键不该触发重播。
            val tick = playback.playbackSnapshot
            if (playbackIntentIsPlaying(tick.ended, tick.playWhenReady)) playback.togglePlayPause()
        }

        override fun onSeekTo(positionMs: Long) = playback.seekTo(positionMs.coerceAtLeast(0L))
        override fun onSeekBy(deltaMs: Long) = seekBy(deltaMs)
        override fun onSkipToNext() = playback.next()
        override fun onSkipToPrevious() = playback.previous()
        override fun onSelectQueueItem(index: Int) = playback.selectQueueItem(index)
        override fun onStop() = playback.exit()
    }

    protected open fun createContentIntent(): PendingIntent? = null

    private fun shouldKeepBackgroundNotification(): Boolean =
        PlaybackNotificationArbiter.pageSession == null &&
            (playback.state.value.detached || playback.state.value.active)

    override fun onCreate() {
        super.onCreate()
        PlaybackNotificationArbiter.setContentIntentProvider(::createContentIntent)
        setMediaNotificationProvider(TeakMediaNotificationProvider(this, javaClass, ::createContentIntent))
        addSession(PlaybackNotificationArbiter.session(this))
        PlaybackNotificationArbiter.refreshSessionActivity()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? =
        PlaybackNotificationArbiter.session(this)

    private fun seekBy(deltaMs: Long) {
        val target = computeAudioQuickSeekTarget(playback.positionMs, playback.durationMs, deltaMs)
        playback.seekTo(target)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        val stopRequested = PlaybackNotificationArbiter.attachService(this)
        val page = PlaybackNotificationArbiter.pageSession
        val keepBackground = shouldKeepBackgroundNotification()
        when (intent?.action) {
            ACTION_TOGGLE -> playback.togglePlayPause()
            ACTION_REWIND -> seekBy(-AUDIO_QUICK_SEEK_STEP_MS)
            ACTION_FORWARD -> seekBy(AUDIO_QUICK_SEEK_STEP_MS)
            ACTION_PREV -> playback.previous()
            ACTION_NEXT -> playback.next()
            ACTION_STOP -> {
                playback.exit()
                ensureForeground(page = null, allowBackground = false)
                stopPlaybackForeground()
                return START_NOT_STICKY
            }
        }
        val shouldStop = (stopRequested && !keepBackground) || (page == null && !keepBackground)
        if (shouldStop) {
            // 每次 startForegroundService() 都必须先调用 startForeground() 再 stopSelf()，避免超时崩溃。
            ensureForeground(page, allowBackground = false)
            stopPlaybackForeground()
            return START_NOT_STICKY
        }
        ensureSessionRegistered()
        if (!foreground) {
            ensureForeground(page, allowBackground = true)
        } else if (page == null) {
            refreshBackgroundNotification()
        }
        if (sessionObserver == null) {
            sessionObserver = scope.launch {
                // 后台播放器已定期发布进度，通知复用快照，避免再次读取解码器和生成状态。
                playback.state.collect { session ->
                    if (session.detached || (PlaybackNotificationArbiter.pageSession == null && session.active)) {
                        refreshBackgroundNotification(session.playback)
                    }
                }
            }
        }
        return START_NOT_STICKY
    }

    private fun ensureForeground(page: MediaPlaybackSession?, allowBackground: Boolean) {
        if (foreground) return
        PlaybackNotificationArbiter.createChannel(this)
        val notification = when {
            page != null -> page.currentNotification()
            allowBackground -> backgroundNotification()
            else -> TeakMediaNotificationProvider.buildPlaceholderNotification(this)
        }
        startForeground(PlaybackNotificationArbiter.NOTIFICATION_ID, notification)
        foreground = true
    }

    override fun onUpdateNotification(session: MediaSession, startInForegroundRequired: Boolean) {
        if (!foreground || !shouldKeepBackgroundNotification()) {
            return
        }
        super.onUpdateNotification(session, startInForegroundRequired)
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        if (!foreground || !playback.state.value.detached || !playback.playing) {
            super.onTaskRemoved(rootIntent)
        }
    }

    internal fun onPageReleased() {
        if (shouldKeepBackgroundNotification()) {
            refreshBackgroundNotification()
        } else {
            PlaybackNotificationArbiter.player(this).setTransportHandler(null)
        }
    }

    private fun refreshBackgroundNotification(published: PlaybackSnapshot? = null) {
        if (!foreground || !shouldKeepBackgroundNotification()) return
        val previous = lastContent
        val player = PlaybackNotificationArbiter.player(this)
        val wasBackground = boundPlayer === player
        val snapshot = published ?: playback.playbackSnapshot
        val content = notificationContent(snapshot)
        ensureSessionRegistered()
        bindBackgroundControls()
        PlaybackNotificationArbiter.refreshSessionActivity()
        updateNotificationSession(content, snapshot)
        if (!wasBackground || content != previous) {
            PlaybackNotificationArbiter.notificationManager(this)
                .notify(PlaybackNotificationArbiter.NOTIFICATION_ID, buildNotification(content))
        }
    }

    internal fun onPageAttached() {
        boundPlayer = null
        lastContent = null
        PlaybackNotificationArbiter.refreshSessionActivity()
    }

    /** 页面还在时保留它的通知，回到视频页不会经历一次撤掉再发。 */
    internal fun stopPlaybackForeground() {
        removeForeground()
        PlaybackNotificationArbiter.detachService(this)
        stopSelf()
    }

    private fun removeForeground() {
        sessionObserver?.cancel()
        sessionObserver = null
        boundPlayer = null
        lastContent = null
        if (!foreground) return
        foreground = false
        val page = PlaybackNotificationArbiter.pageSession
        stopForeground(if (page != null) STOP_FOREGROUND_DETACH else STOP_FOREGROUND_REMOVE)
    }

    private fun ensureSessionRegistered() {
        // 系统 MediaController 绑定期间 stopSelf 不会销毁 Service；重启后台播放时须幂等注册新创建的 MediaSession。
        val currentSession = PlaybackNotificationArbiter.session(this)
        if (currentSession !in sessions) {
            addSession(currentSession)
        }
    }

    override fun onDestroy() {
        removeForeground()
        scope.cancel()
        PlaybackNotificationArbiter.setContentIntentProvider(null)
        PlaybackNotificationArbiter.detachService(this)
        super.onDestroy()
    }

    /** 前后台均提交完整原图，由系统媒体面板决定显示形状。 */
    private fun ensureArtwork(url: String) {
        if (url == artUrl) return
        artUrl = url
        artCache = PlaybackNotificationArbiter.artworkFor(url)
        if (url.isBlank() || artCache != null) return
        scope.launch {
            val cached = runCatching {
                withContext(Dispatchers.IO) {
                    val result = SingletonImageLoader.get(this@PlaybackForegroundService).execute(
                        ImageRequest.Builder(this@PlaybackForegroundService)
                            .data(url)
                            .size(512)
                            .allowHardware(false)
                            .build(),
                    )
                    val bitmap = (result as? SuccessResult)?.image?.toBitmap() ?: return@withContext null
                    CachedArtwork(bitmap, encodeNotificationArtwork(bitmap) ?: ByteArray(0))
                }
            }.getOrNull() ?: return@launch
            if (artUrl != url) return@launch
            artCache = cached
            if (PlaybackNotificationArbiter.pageSession == null && playback.cover == url) {
                PlaybackNotificationArbiter.rememberArtwork(url, cached)
            }
            refreshBackgroundNotification()
        }
    }

    private fun notificationContent(snapshot: PlaybackSnapshot): NotificationContent {
        ensureArtwork(playback.cover)
        val session = playback.state.value
        val targetKey = session.live.roomId?.takeIf { it > 0L }?.let { "live:$it" }
            ?: session.video?.let { "video:${it.bvid}:${it.aid}" }.orEmpty()
        return NotificationContent(
            playback.title.ifBlank { "正在播放" },
            playback.author.ifBlank { "bdFun Neo" },
            playback.shareUrl,
            playbackIntentIsPlaying(snapshot.ended, snapshot.playWhenReady),
            artCache,
            targetKey,
            session.detached,
        )
    }

    private fun backgroundNotification(): Notification {
        val snapshot = playback.playbackSnapshot
        val content = notificationContent(snapshot)
        bindBackgroundControls()
        updateNotificationSession(content, snapshot)
        return buildNotification(content)
    }

    private fun bindBackgroundControls() {
        val player = PlaybackNotificationArbiter.player(this)
        if (boundPlayer === player) return
        player.setTransportHandler(transportHandler)
        player.updateQueue(playback.queueEntries, playback.queueIndex)
        boundPlayer = player
    }

    private fun buildNotification(content: NotificationContent): Notification =
        TeakMediaNotificationProvider.buildBackgroundNotification(
            context = this,
            serviceClass = javaClass,
            session = PlaybackNotificationArbiter.session(this),
            meta = SessionMediaMetadata(
                title = content.title,
                artist = content.artist,
                shareUrl = content.url,
                artwork = content.art?.bitmap,
                artworkData = content.art?.data?.takeIf { it.isNotEmpty() },
                durationMs = playback.durationMs,
            ),
            playing = content.playing,
            contentIntent = createContentIntent(),
        )

    private fun updateNotificationSession(content: NotificationContent, snapshot: PlaybackSnapshot) {
        val player = PlaybackNotificationArbiter.player(this)
        player.updateQueue(playback.queueEntries, playback.queueIndex)
        player.updateMediaMetadata(
            SessionMediaMetadata(
                title = content.title,
                artist = content.artist,
                shareUrl = content.url,
                artwork = content.art?.bitmap,
                artworkData = content.art?.data?.takeIf { it.isNotEmpty() },
                durationMs = snapshot.durationMs,
            ),
        )
        player.updatePlayback(snapshot)
        lastContent = content
    }
}

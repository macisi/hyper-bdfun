@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.aritxonly.bdfun.infra.playback

import android.app.Notification
import android.app.PendingIntent
import android.content.Intent
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.aritxonly.bdfun.core.application.BackgroundDiscPlayback
import com.aritxonly.bdfun.core.application.PlaybackSnapshot
import com.aritxonly.bdfun.core.domain.AUDIO_QUICK_SEEK_STEP_MS
import com.aritxonly.bdfun.core.domain.playbackIntentIsPlaying
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * 后台播放保活：继承 Media3 [MediaSessionService] 以满足 Android 17 后台音频规范，
 * 只负责前台通知和进程存活，真正的 ExoPlayer 仍由 [playback] 持有。
 */
abstract class PlaybackForegroundService : MediaSessionService(), NotificationServiceHost {
    protected abstract val playback: BackgroundDiscPlayback
    protected abstract val notifications: PlaybackMediaNotificationCoordinator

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
    private var artworkJob: Job? = null
    @Volatile
    private var foreground = false
    private var boundPlayer: SessionPlayerAdapter? = null
    private var lastContent: NotificationContent? = null
    private var artUrl: String? = null
    private var artCache: CachedArtwork? = null

    private val transportHandler by lazy { createBackgroundTransportHandler(playback) }

    protected open fun createContentIntent(): PendingIntent? = null

    private fun shouldKeepBackgroundNotification(): Boolean =
        notifications.activePage() == null &&
            (playback.state.value.detached || playback.state.value.active)

    override fun onCreate() {
        super.onCreate()
        notifications.bindContext(this)
        notifications.setContentIntentProvider(this, ::createContentIntent)
        setMediaNotificationProvider(
            TeakMediaNotificationProvider(this, notifications, javaClass, ::createContentIntent),
        )
        addSession(notifications.session(this))
        notifications.refreshSessionActivity()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? =
        notifications.session(this)

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        val stopRequested = notifications.attachService(this)
        when (intent?.action) {
            ACTION_TOGGLE -> playback.togglePlayPause()
            ACTION_REWIND -> transportHandler.onSeekBy(-AUDIO_QUICK_SEEK_STEP_MS)
            ACTION_FORWARD -> transportHandler.onSeekBy(AUDIO_QUICK_SEEK_STEP_MS)
            ACTION_PREV -> transportHandler.onSkipToPrevious()
            ACTION_NEXT -> transportHandler.onSkipToNext()
            ACTION_STOP -> {
                // 先满足 Android 12+ startForeground() 契约，再触发 playback.exit() 与自停。
                ensureForeground(page = null, allowBackground = false)
                playback.exit()
                stopPlaybackForeground()
                return START_NOT_STICKY
            }
        }
        val page = notifications.activePage()
        val keepBackground = shouldKeepBackgroundNotification()
        val shouldStop = (stopRequested && !keepBackground) || (page == null && !keepBackground)
        if (shouldStop) {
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
                    if (session.detached || (notifications.activePage() == null && session.active)) {
                        refreshBackgroundNotification(session.playback)
                    }
                }
            }
        }
        return START_NOT_STICKY
    }

    private fun ensureForeground(page: NotificationPageHost?, allowBackground: Boolean) {
        if (foreground) return
        notifications.ensureChannel(this)
        val generation = notifications.currentNotificationGeneration()
        val pageNotification = page?.currentNotificationOrNull()
        val notification = when {
            pageNotification != null -> pageNotification
            allowBackground -> backgroundNotification()
            else -> TeakMediaNotificationProvider.buildPlaceholderNotification(this)
        }
        startForeground(PlaybackMediaNotificationCoordinator.NOTIFICATION_ID, notification)
        foreground = true
        if (pageNotification == null && allowBackground) {
            notifications.publishNotification(
                context = this,
                expectedGen = generation,
                isCancelled = { !foreground || !shouldKeepBackgroundNotification() },
                notification = notification,
            )
        }
    }

    override fun onUpdateNotification(session: MediaSession, startInForegroundRequired: Boolean) {
        if (!shouldKeepBackgroundNotification()) return
        if (!foreground) {
            if (startInForegroundRequired) ensureForeground(notifications.activePage(), allowBackground = true)
            return
        }
        refreshBackgroundNotification()
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        if (!foreground || !playback.state.value.detached || !playback.playing) {
            super.onTaskRemoved(rootIntent)
        }
    }

    override fun onPageReleased() {
        if (shouldKeepBackgroundNotification()) {
            refreshBackgroundNotification()
        } else {
            notifications.player(this).setTransportHandler(null)
        }
    }

    private fun refreshBackgroundNotification(published: PlaybackSnapshot? = null) {
        if (!foreground || !shouldKeepBackgroundNotification()) return
        val previous = lastContent
        val player = notifications.player(this)
        val wasBackground = boundPlayer === player
        val snapshot = published ?: playback.playbackSnapshot
        val content = notificationContent(snapshot)
        ensureSessionRegistered()
        bindBackgroundControls()
        notifications.refreshSessionActivity()
        updateNotificationSession(content, snapshot)
        if (!wasBackground || content != previous) {
            val generation = notifications.currentNotificationGeneration()
            val notification = buildNotification(content)
            notifications.publishNotification(
                context = this,
                expectedGen = generation,
                isCancelled = { !foreground || !shouldKeepBackgroundNotification() },
                notification = notification,
            )
        }
    }

    override fun onPageAttached() {
        artworkJob?.cancel()
        artworkJob = null
        artUrl = null
        artCache = null
        boundPlayer = null
        lastContent = null
        notifications.refreshSessionActivity()
    }

    /** 页面还在时保留它的通知，回到视频页不会经历一次撤掉再发。 */
    override fun stopPlaybackForeground() {
        removeForeground()
        notifications.detachService(this)
        stopSelf()
    }

    private fun removeForeground() {
        sessionObserver?.cancel()
        sessionObserver = null
        artworkJob?.cancel()
        artworkJob = null
        artUrl = null
        artCache = null
        boundPlayer = null
        lastContent = null
        if (!foreground) return
        foreground = false
        val page = notifications.activePage()
        stopForeground(if (page != null) STOP_FOREGROUND_DETACH else STOP_FOREGROUND_REMOVE)
    }

    private fun ensureSessionRegistered() {
        // 系统 MediaController 绑定期间 stopSelf 不会销毁 Service；重启后台播放时须幂等注册新创建的 MediaSession。
        val currentSession = notifications.session(this)
        if (currentSession !in sessions) {
            addSession(currentSession)
        }
    }

    override fun onDestroy() {
        removeForeground()
        scope.cancel()
        notifications.clearContentIntentProvider(this)
        notifications.detachService(this)
        super.onDestroy()
    }

    /** 前后台均提交完整原图，由系统媒体面板决定显示形状。 */
    private fun ensureArtwork(url: String) {
        if (url == artUrl) return
        artworkJob?.cancel()
        artUrl = url
        artCache = notifications.artworkFor(url)
        if (url.isBlank() || artCache != null) return
        artworkJob = scope.launch {
            val cached = notifications.resolveArtwork(url, this@PlaybackForegroundService) ?: return@launch
            if (artUrl != url) return@launch
            artCache = cached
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
        val player = notifications.player(this)
        if (boundPlayer === player) return
        player.setTransportHandler(transportHandler)
        player.updateQueue(playback.queueEntries, playback.queueIndex)
        boundPlayer = player
    }

    private fun buildNotification(content: NotificationContent): Notification =
        TeakMediaNotificationProvider.buildMediaNotification(
            context = this,
            session = notifications.session(this),
            meta = SessionMediaMetadata(
                title = content.title,
                artist = content.artist,
                shareUrl = content.url,
                artwork = content.art?.bitmap,
                artworkData = content.art?.data?.takeIf { it.isNotEmpty() },
                durationMs = playback.durationMs,
            ),
            playing = content.playing,
            contentIntent = createContentIntent() ?: notifications.resolveContentIntent(this),
            target = MediaNotificationActionTarget.Service(javaClass),
        )

    private fun updateNotificationSession(content: NotificationContent, snapshot: PlaybackSnapshot) {
        val player = notifications.player(this)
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

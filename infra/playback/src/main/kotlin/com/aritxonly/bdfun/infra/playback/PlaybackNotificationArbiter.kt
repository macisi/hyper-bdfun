@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.aritxonly.bdfun.infra.playback

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.graphics.Bitmap
import android.os.Bundle
import android.os.Looper
import androidx.media3.session.CommandButton
import androidx.media3.session.MediaSession
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import com.aritxonly.bdfun.core.domain.AUDIO_QUICK_SEEK_STEP_MS
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import java.lang.ref.WeakReference

/** 主线程上管理通知所有者。页面交给保活服务时，系统继续看到同一条通知和同一个 Media3 会话。 */
internal object PlaybackNotificationArbiter {
    const val CHANNEL_ID = "teak_playback"
    const val NOTIFICATION_ID = 4201

    private val pages = mutableListOf<WeakReference<MediaPlaybackSession>>()
    val pageSession: MediaPlaybackSession? get() = pages.lastOrNull()?.get()
    private var playerAdapter: SessionPlayerAdapter? = null
    private var session: MediaSession? = null
    private var artwork: Pair<String, Bitmap>? = null
    private var startPending = false
    private var service: PlaybackForegroundService? = null
    private var contentIntentProvider: (() -> android.app.PendingIntent?)? = null

    fun setContentIntentProvider(provider: (() -> android.app.PendingIntent?)?) {
        contentIntentProvider = provider
    }

    fun resolveContentIntent(context: Context): android.app.PendingIntent? =
        contentIntentProvider?.invoke() ?: TeakMediaNotificationProvider.launchPendingIntent(context)

    fun refreshSessionActivity() {
        val currentSession = session ?: return
        val intent = contentIntentProvider?.invoke() ?: return
        runCatching { currentSession.setSessionActivity(intent) }
    }

    fun player(context: Context): SessionPlayerAdapter =
        playerAdapter ?: SessionPlayerAdapter(Looper.getMainLooper()).also { playerAdapter = it }

    private const val COMMAND_REWIND_15S = "com.aritxonly.bdfun.MEDIA_COMMAND_REWIND_15S"
    private const val COMMAND_FORWARD_15S = "com.aritxonly.bdfun.MEDIA_COMMAND_FORWARD_15S"

    internal fun acceptControllerConnection(session: MediaSession): MediaSession.ConnectionResult {
        val customCommands = MediaSession.ConnectionResult.DEFAULT_SESSION_COMMANDS.buildUpon()
            .add(SessionCommand(COMMAND_REWIND_15S, Bundle.EMPTY))
            .add(SessionCommand(COMMAND_FORWARD_15S, Bundle.EMPTY))
            .build()
        return MediaSession.ConnectionResult.AcceptedResultBuilder(session)
            .setAvailableSessionCommands(customCommands)
            .setAvailablePlayerCommands(MediaSession.ConnectionResult.DEFAULT_PLAYER_COMMANDS)
            .build()
    }

    private val sessionCallback = object : MediaSession.Callback {
        override fun onConnect(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
        ): MediaSession.ConnectionResult = acceptControllerConnection(session)

        override fun onCustomCommand(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
            customCommand: SessionCommand,
            args: Bundle,
        ): ListenableFuture<SessionResult> {
            when (customCommand.customAction) {
                COMMAND_REWIND_15S -> playerAdapter?.triggerCustomSeek(-AUDIO_QUICK_SEEK_STEP_MS)
                COMMAND_FORWARD_15S -> playerAdapter?.triggerCustomSeek(AUDIO_QUICK_SEEK_STEP_MS)
                else -> return Futures.immediateFuture(SessionResult(SessionResult.RESULT_ERROR_NOT_SUPPORTED))
            }
            return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
        }
    }

    fun session(context: Context): MediaSession =
        session ?: run {
            val app = context.applicationContext
            val builder = MediaSession.Builder(app, player(app))
                .setId("TeakBili")
                .setCallback(sessionCallback)
            resolveContentIntent(app)?.let(builder::setSessionActivity)
            builder.build().also { created ->
                created.setCustomLayout(
                    listOf(
                        CommandButton.Builder(CommandButton.ICON_SKIP_BACK_15)
                            .setDisplayName("后退 15 秒")
                            .setSessionCommand(SessionCommand(COMMAND_REWIND_15S, Bundle.EMPTY))
                            .build(),
                        CommandButton.Builder(CommandButton.ICON_SKIP_FORWARD_15)
                            .setDisplayName("前进 15 秒")
                            .setSessionCommand(SessionCommand(COMMAND_FORWARD_15S, Bundle.EMPTY))
                            .build(),
                    ),
                )
                session = created
            }
        }

    fun currentMetadata(): SessionMediaMetadata = playerAdapter?.currentMetadataSnapshot() ?: SessionMediaMetadata()

    fun artworkFor(url: String?) = artwork?.takeIf { it.first == url }?.second

    fun rememberArtwork(url: String, bitmap: Bitmap) {
        artwork = url to bitmap
    }

    fun notificationManager(context: Context): NotificationManager =
        requireNotNull(context.getSystemService(NotificationManager::class.java))

    fun createChannel(context: Context) {
        val channel = NotificationChannel(CHANNEL_ID, "播放控制", NotificationManager.IMPORTANCE_LOW).apply {
            description = "视频播放的媒体控制"
            setShowBadge(false)
        }
        notificationManager(context).createNotificationChannel(channel)
    }

    fun attachPageSession(page: MediaPlaybackSession) {
        pages.removeAll { it.get() == null || it.get() === page }
        pages += WeakReference(page)
        service?.onPageAttached()
        page.takeControl()
    }

    fun releasePageSession(page: MediaPlaybackSession, context: Context) {
        val wasOwner = pageSession === page
        pages.removeAll { it.get() == null || it.get() === page }
        if (!wasOwner) return
        val next = pageSession
        when {
            next != null -> next.takeControl()
            service != null -> service?.onPageReleased()
            else -> {
                playerAdapter?.setTransportHandler(null)
                releaseIfUnused(context)
            }
        }
    }

    fun reserveServiceStart(): Boolean {
        if (startPending || service != null) return false
        startPending = true
        return true
    }

    fun attachService(owner: PlaybackForegroundService) {
        startPending = false
        service = owner
    }

    /** 返回 true 表示系统仍在排队启动服务，需要撤销这个请求。 */
    fun stopService(context: Context): Boolean {
        val pending = startPending
        startPending = false
        service?.stopPlaybackForeground()
        releaseIfUnused(context)
        return pending
    }

    fun detachService(owner: PlaybackForegroundService) {
        if (service !== owner) return
        service = null
        releaseIfUnused(owner)
    }

    private fun releaseIfUnused(context: Context) {
        if (pageSession != null || service != null || startPending) return
        val currentSession = session
        val currentPlayer = playerAdapter
        session = null
        playerAdapter = null
        artwork = null
        currentPlayer?.setTransportHandler(null)
        currentSession?.release()
        currentPlayer?.release()
        notificationManager(context).cancel(NOTIFICATION_ID)
    }
}

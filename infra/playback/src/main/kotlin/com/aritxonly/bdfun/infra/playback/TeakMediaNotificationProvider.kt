@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.aritxonly.bdfun.infra.playback

import android.app.Notification
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.core.app.NotificationCompat
import androidx.media3.common.Player
import androidx.media3.session.CommandButton
import androidx.media3.session.MediaNotification
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaStyleNotificationHelper
import com.aritxonly.bdfun.core.domain.playbackIntentIsPlaying
import com.google.common.collect.ImmutableList

private const val PENDING_INTENT_FLAGS = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
private const val STOP_REQUEST_CODE = 15

internal enum class MediaNotificationAction(
    val requestCode: Int,
    val pageAction: String,
    val serviceAction: String,
) {
    Previous(10, MediaPlaybackSession.ACTION_PREV, PlaybackForegroundService.ACTION_PREV),
    Rewind(11, MediaPlaybackSession.ACTION_REWIND, PlaybackForegroundService.ACTION_REWIND),
    Toggle(12, MediaPlaybackSession.ACTION_TOGGLE, PlaybackForegroundService.ACTION_TOGGLE),
    Forward(13, MediaPlaybackSession.ACTION_FORWARD, PlaybackForegroundService.ACTION_FORWARD),
    Next(14, MediaPlaybackSession.ACTION_NEXT, PlaybackForegroundService.ACTION_NEXT),
}

internal sealed interface MediaNotificationActionTarget {
    fun actionIntent(context: Context, action: MediaNotificationAction): PendingIntent
    fun deleteIntent(context: Context): PendingIntent? = null

    class PageBroadcast(
        private val receiverClass: Class<out BroadcastReceiver>,
    ) : MediaNotificationActionTarget {
        override fun actionIntent(context: Context, action: MediaNotificationAction): PendingIntent =
            PendingIntent.getBroadcast(
                context,
                action.requestCode,
                Intent(context, receiverClass).setAction(action.pageAction),
                PENDING_INTENT_FLAGS,
            )
    }

    class Service(
        private val serviceClass: Class<out PlaybackForegroundService>,
    ) : MediaNotificationActionTarget {
        override fun actionIntent(context: Context, action: MediaNotificationAction): PendingIntent =
            PendingIntent.getService(
                context,
                action.requestCode,
                Intent(context, serviceClass).setAction(action.serviceAction),
                PENDING_INTENT_FLAGS,
            )

        override fun deleteIntent(context: Context): PendingIntent =
            PendingIntent.getService(
                context,
                STOP_REQUEST_CODE,
                Intent(context, serviceClass).setAction(PlaybackForegroundService.ACTION_STOP),
                PENDING_INTENT_FLAGS,
            )
    }
}

/**
 * 统一 Media3 通知构建器：前后台复用同一套 5 键布局、[MediaStyleNotificationHelper.MediaStyle]
 * 与小米超级岛 `miui.focus.param.media` extra，仅按宿主目标区分广播或服务 PendingIntent。
 */
internal class TeakMediaNotificationProvider(
    private val context: Context,
    private val notifications: PlaybackMediaNotificationCoordinator,
    private val serviceClass: Class<out PlaybackForegroundService>,
    private val contentIntentProvider: () -> PendingIntent? = { null },
) : MediaNotification.Provider {

    override fun createNotification(
        mediaSession: MediaSession,
        customLayout: ImmutableList<CommandButton>,
        actionFactory: MediaNotification.ActionFactory,
        callback: MediaNotification.Provider.Callback,
    ): MediaNotification {
        notifications.ensureChannel(context)
        notifications.activePage()?.currentNotificationOrNull()?.let { pageNotification ->
            return MediaNotification(PlaybackMediaNotificationCoordinator.NOTIFICATION_ID, pageNotification)
        }
        val meta = notifications.currentMetadata()
        val player = mediaSession.player
        val playing = playbackIntentIsPlaying(player.playbackState == Player.STATE_ENDED, player.playWhenReady)
        val notification = buildMediaNotification(
            context = context,
            session = mediaSession,
            meta = meta,
            playing = playing,
            contentIntent = contentIntentProvider() ?: notifications.resolveContentIntent(context),
            target = MediaNotificationActionTarget.Service(serviceClass),
        )
        return MediaNotification(PlaybackMediaNotificationCoordinator.NOTIFICATION_ID, notification)
    }

    override fun handleCustomCommand(session: MediaSession, action: String, extras: Bundle): Boolean = false

    override fun getNotificationChannelInfo(): MediaNotification.Provider.NotificationChannelInfo =
        MediaNotification.Provider.NotificationChannelInfo(PlaybackMediaNotificationCoordinator.CHANNEL_ID, "播放控制")

    companion object {
        internal fun buildMediaNotification(
            context: Context,
            session: MediaSession,
            meta: SessionMediaMetadata,
            playing: Boolean,
            contentIntent: PendingIntent?,
            target: MediaNotificationActionTarget,
        ): Notification {
            val openIntent = contentIntent ?: launchPendingIntent(context)
            val builder = NotificationCompat.Builder(context, PlaybackMediaNotificationCoordinator.CHANNEL_ID)
                .setSmallIcon(android.R.drawable.ic_media_play)
                .setContentTitle(meta.title)
                .setContentText(meta.artist)
                .setLargeIcon(meta.artwork)
                .setContentIntent(openIntent)
                .setOnlyAlertOnce(true)
                .setShowWhen(false)
                .setOngoing(playing)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .addAction(
                    android.R.drawable.ic_media_previous,
                    "上一集",
                    target.actionIntent(context, MediaNotificationAction.Previous),
                )
                .addAction(
                    android.R.drawable.ic_media_rew,
                    "后退 15 秒",
                    target.actionIntent(context, MediaNotificationAction.Rewind),
                )
                .addAction(
                    if (playing) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play,
                    if (playing) "暂停" else "播放",
                    target.actionIntent(context, MediaNotificationAction.Toggle),
                )
                .addAction(
                    android.R.drawable.ic_media_ff,
                    "前进 15 秒",
                    target.actionIntent(context, MediaNotificationAction.Forward),
                )
                .addAction(
                    android.R.drawable.ic_media_next,
                    "下一集",
                    target.actionIntent(context, MediaNotificationAction.Next),
                )
                .setStyle(
                    MediaStyleNotificationHelper.MediaStyle(session)
                        .setShowActionsInCompactView(1, 2, 3),
                )
            target.deleteIntent(context)?.let(builder::setDeleteIntent)
            xiaomiMediaIslandExtras(meta.title, meta.artist, meta.shareUrl)?.let(builder::addExtras)
            return builder.build()
        }

        internal fun buildPlaceholderNotification(context: Context): Notification =
            NotificationCompat.Builder(context, PlaybackMediaNotificationCoordinator.CHANNEL_ID)
                .setSmallIcon(android.R.drawable.ic_media_play)
                .setContentTitle("正在同步播放状态")
                .setOnlyAlertOnce(true)
                .setSilent(true)
                .setShowWhen(false)
                .setPriority(NotificationCompat.PRIORITY_MIN)
                .build()

        internal fun launchPendingIntent(context: Context): PendingIntent? =
            context.packageManager.getLaunchIntentForPackage(context.packageName)?.let {
                PendingIntent.getActivity(
                    context,
                    0,
                    it,
                    PENDING_INTENT_FLAGS,
                )
            }
    }
}

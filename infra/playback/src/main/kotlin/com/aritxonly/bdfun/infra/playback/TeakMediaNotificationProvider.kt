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
import com.google.common.collect.ImmutableList

/**
 * 统一 Media3 通知构建器：前后台均通过 [MediaStyleNotificationHelper.MediaStyle] 绑定同一个
 * [MediaSession]，并保留小米超级岛 `miui.focus.param.media` extra。
 */
internal class TeakMediaNotificationProvider(
    private val context: Context,
    private val serviceClass: Class<out PlaybackForegroundService>,
    private val contentIntentProvider: () -> PendingIntent? = { null },
) : MediaNotification.Provider {

    override fun createNotification(
        mediaSession: MediaSession,
        customLayout: ImmutableList<CommandButton>,
        actionFactory: MediaNotification.ActionFactory,
        callback: MediaNotification.Provider.Callback,
    ): MediaNotification {
        PlaybackNotificationArbiter.createChannel(context)
        val page = PlaybackNotificationArbiter.pageSession
        if (page != null) {
            return MediaNotification(PlaybackNotificationArbiter.NOTIFICATION_ID, page.currentNotification())
        }
        val meta = PlaybackNotificationArbiter.currentMetadata()
        val player = mediaSession.player
        val playing = player.playWhenReady && player.playbackState != Player.STATE_ENDED
        val notification = buildBackgroundNotification(
            context, serviceClass, mediaSession, meta, playing, contentIntent = contentIntentProvider(),
        )
        return MediaNotification(PlaybackNotificationArbiter.NOTIFICATION_ID, notification)
    }

    override fun handleCustomCommand(session: MediaSession, action: String, extras: Bundle): Boolean = false

    override fun getNotificationChannelInfo(): MediaNotification.Provider.NotificationChannelInfo =
        MediaNotification.Provider.NotificationChannelInfo(PlaybackNotificationArbiter.CHANNEL_ID, "播放控制")

    companion object {
        internal fun buildBackgroundNotification(
            context: Context,
            serviceClass: Class<out PlaybackForegroundService>,
            session: MediaSession,
            meta: SessionMediaMetadata,
            playing: Boolean,
            contentIntent: PendingIntent? = null,
        ): Notification {
            val openIntent = contentIntent ?: launchPendingIntent(context)
            val action = { name: String, code: Int ->
                PendingIntent.getService(
                    context,
                    code,
                    Intent(context, serviceClass).setAction(name),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                )
            }
            val builder = NotificationCompat.Builder(context, PlaybackNotificationArbiter.CHANNEL_ID)
                .setSmallIcon(android.R.drawable.ic_media_play)
                .setContentTitle(meta.title)
                .setContentText(meta.artist)
                .setLargeIcon(meta.artwork)
                .setContentIntent(openIntent)
                .setDeleteIntent(action(PlaybackForegroundService.ACTION_STOP, 15))
                .setOnlyAlertOnce(true)
                .setShowWhen(false)
                .setOngoing(playing)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .addAction(android.R.drawable.ic_media_previous, "上一集", action(PlaybackForegroundService.ACTION_PREV, 10))
                .addAction(android.R.drawable.ic_media_rew, "后退 15 秒", action(PlaybackForegroundService.ACTION_REWIND, 11))
                .addAction(
                    if (playing) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play,
                    if (playing) "暂停" else "播放",
                    action(PlaybackForegroundService.ACTION_TOGGLE, 12),
                )
                .addAction(android.R.drawable.ic_media_ff, "前进 15 秒", action(PlaybackForegroundService.ACTION_FORWARD, 13))
                .addAction(android.R.drawable.ic_media_next, "下一集", action(PlaybackForegroundService.ACTION_NEXT, 14))
                .setStyle(
                    MediaStyleNotificationHelper.MediaStyle(session)
                        .setShowActionsInCompactView(1, 2, 3),
                )
            xiaomiMediaIslandExtras(meta.title, meta.artist, meta.shareUrl)?.let(builder::addExtras)
            return builder.build()
        }

        internal fun buildPageNotification(
            context: Context,
            actionReceiver: Class<out BroadcastReceiver>,
            session: MediaSession,
            meta: SessionMediaMetadata,
            playing: Boolean,
        ): Notification {
            val contentIntent = PlaybackNotificationArbiter.resolveContentIntent(context)
            val actionIntent = { action: String, code: Int ->
                PendingIntent.getBroadcast(
                    context,
                    code,
                    Intent(context, actionReceiver).setAction(action),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                )
            }
            val builder = NotificationCompat.Builder(context, PlaybackNotificationArbiter.CHANNEL_ID)
                .setSmallIcon(android.R.drawable.ic_media_play)
                .setContentTitle(meta.title)
                .setContentText(meta.artist)
                .setContentIntent(contentIntent)
                .setOnlyAlertOnce(true)
                .setShowWhen(false)
                .setOngoing(playing)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setLargeIcon(meta.artwork)
                .addAction(android.R.drawable.ic_media_previous, "上一集", actionIntent(MediaPlaybackSession.ACTION_PREV, 10))
                .addAction(android.R.drawable.ic_media_rew, "后退 15 秒", actionIntent(MediaPlaybackSession.ACTION_REWIND, 11))
                .addAction(
                    if (playing) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play,
                    if (playing) "暂停" else "播放",
                    actionIntent(MediaPlaybackSession.ACTION_TOGGLE, 12),
                )
                .addAction(android.R.drawable.ic_media_ff, "前进 15 秒", actionIntent(MediaPlaybackSession.ACTION_FORWARD, 13))
                .addAction(android.R.drawable.ic_media_next, "下一集", actionIntent(MediaPlaybackSession.ACTION_NEXT, 14))
                .setStyle(
                    MediaStyleNotificationHelper.MediaStyle(session)
                        .setShowActionsInCompactView(1, 2, 3),
                )
            xiaomiMediaIslandExtras(meta.title, meta.artist, meta.shareUrl)?.let(builder::addExtras)
            return builder.build()
        }

        internal fun buildPlaceholderNotification(context: Context): Notification =
            NotificationCompat.Builder(context, PlaybackNotificationArbiter.CHANNEL_ID)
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
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                )
            }
    }
}

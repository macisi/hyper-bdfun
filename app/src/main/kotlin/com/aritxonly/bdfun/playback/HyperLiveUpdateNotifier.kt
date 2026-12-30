package com.aritxonly.bdfun.playback

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import com.aritxonly.bdfun.LiveRoomActivity
import com.aritxonly.bdfun.core.application.PlaybackSessionState
import com.aritxonly.bdfun.core.model.video.VideoDetail
import com.aritxonly.bdfun.infra.playback.HyperLiveUpdates
import java.util.concurrent.ConcurrentHashMap

internal data class LiveFollowAlert(
    val roomId: Long,
    val name: String,
    val title: String,
)

/**
 * 关注 UP 开播提醒管理器（Live Updates + HyperOS 4 超级岛）。
 *
 * 与 PlaybackMediaNotificationCoordinator / BackgroundPlaybackService 保持独立通知 ID 与频道，
 * 不再重复发送后台播放/听视频胶囊（由 Media3 MediaSession 统一承载唯一超级岛），
 * 仅在直播与视频回落期间清理历史遗留胶囊通知，并推送关注 UP 开播实时提醒。
 */
internal class HyperLiveUpdateNotifier(
    private val context: Context,
) {
    private val appContext = context.applicationContext
    internal val syncContext: Context get() = appContext
    private val manager get() = appContext.getSystemService(NotificationManager::class.java)
    private val seenLiveRooms = ConcurrentHashMap<Long, String>()

    @Volatile private var channelsReady: Boolean = false

    fun onLiveFollowedUps(alerts: List<LiveFollowAlert>) {
        if (!canNotify()) return
        ensureChannels()
        val mgr = manager ?: return
        if (alerts.isEmpty()) {
            if (seenLiveRooms.isNotEmpty()) {
                seenLiveRooms.clear()
                runCatching { mgr.cancel(LIVE_ALERT_NOTIFICATION_ID) }
            }
            return
        }
        val activeIds = alerts.map { it.roomId }.toSet()
        seenLiveRooms.keys.retainAll(activeIds)
        val fresh = alerts.firstOrNull { alert ->
            alert.roomId > 0L && seenLiveRooms[alert.roomId] != alert.title
        } ?: return
        for (alert in alerts) {
            if (alert.roomId > 0L) seenLiveRooms[alert.roomId] = alert.title
        }
        val intent = com.aritxonly.bdfun.navigation.createRouteIntent(
            appContext,
            com.aritxonly.bdfun.core.navigation.Route.LiveRoom(roomId = fresh.roomId),
        )
        val pending = PendingIntent.getActivity(
            appContext,
            fresh.roomId.toInt(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val spec = HyperLiveUpdates.buildFollowedUpLiveSpec(
            channelId = LIVE_CHANNEL_ID,
            notificationId = LIVE_ALERT_NOTIFICATION_ID,
            streamerName = fresh.name,
            roomTitle = fresh.title,
            liveCount = alerts.size,
            smallIconRes = android.R.drawable.stat_notify_more,
            contentIntent = pending,
        )
        val notification = HyperLiveUpdates.buildNotification(appContext, spec)
        runCatching { mgr.notify(LIVE_ALERT_NOTIFICATION_ID, notification) }
    }

    fun onEpisodeMetadata(detail: VideoDetail?, cid: Long) {
        clearLegacyPlaybackCapsule()
    }

    fun onAudioOnlyChanged(enabled: Boolean) {
        clearLegacyPlaybackCapsule()
    }

    fun onPlaybackSessionChanged(session: PlaybackSessionState) {
        clearLegacyPlaybackCapsule()
    }

    private fun clearLegacyPlaybackCapsule() {
        val mgr = manager ?: return
        val hasStale = runCatching {
            mgr.activeNotifications.any { it.id == PLAYBACK_CAPSULE_NOTIFICATION_ID }
        }.getOrDefault(false)
        if (hasStale) {
            runCatching { mgr.cancel(PLAYBACK_CAPSULE_NOTIFICATION_ID) }
        }
    }

    private fun canNotify(): Boolean {
        val granted = runCatching {
            ContextCompat.checkSelfPermission(appContext, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED
        }.getOrDefault(false)
        return granted
    }

    private fun ensureChannels() {
        if (channelsReady) return
        val mgr = manager ?: return
        val liveChannel = NotificationChannel(
            LIVE_CHANNEL_ID,
            "关注主播开播提醒",
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
            description = "关注的 UP 主开播实时胶囊提醒"
            setShowBadge(false)
        }
        runCatching {
            mgr.createNotificationChannel(liveChannel)
            channelsReady = true
        }
    }

    companion object {
        const val LIVE_CHANNEL_ID = "live_follow_reminder"
        const val LIVE_ALERT_NOTIFICATION_ID = 4302
        const val PLAYBACK_CAPSULE_NOTIFICATION_ID = 4303
    }
}

internal fun HyperLiveUpdateNotifier?.publishLiveFollowers(
    followers: List<com.aritxonly.bdfun.core.model.live.LiveFollower>,
) {
    this?.syncContext?.let { com.aritxonly.bdfun.widget.WidgetSnapshotSync.onLiveFollowersUpdated(it, followers) }
    this?.onLiveFollowedUps(followers.map { LiveFollowAlert(it.roomId, it.name, it.title) })
}

internal fun HyperLiveUpdateNotifier?.publishFeedLiveUsers(
    users: List<com.aritxonly.bdfun.core.model.feed.FeedLiveUser>,
) {
    this?.syncContext?.let { com.aritxonly.bdfun.widget.WidgetSnapshotSync.onFeedLiveUsersUpdated(it, users) }
    this?.onLiveFollowedUps(users.map { LiveFollowAlert(it.roomId, it.name, it.title) })
}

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
import com.aritxonly.bdfun.core.navigation.Route
import com.aritxonly.bdfun.infra.playback.HyperLiveUpdates
import com.aritxonly.bdfun.navigation.createRouteIntent
import java.util.concurrent.ConcurrentHashMap

internal data class LiveFollowAlert(
    val roomId: Long,
    val name: String,
    val title: String,
)

/**
 * 关注 UP 开播提醒与后台听视频胶囊管理器（Live Updates + HyperOS 4 超级岛）。
 *
 * 与 PlaybackNotificationArbiter / BackgroundPlaybackService 保持独立通知 ID 与频道，
 * 不干预媒体前台服务交接，同时将后台听视频与开播状态推送至 Live Updates / 超级岛。
 */
internal class HyperLiveUpdateNotifier(
    private val context: Context,
) {
    private val appContext = context.applicationContext
    internal val syncContext: Context get() = appContext
    private val manager get() = appContext.getSystemService(NotificationManager::class.java)
    private val seenLiveRooms = ConcurrentHashMap<Long, String>()

    @Volatile private var audioOnly: Boolean = false
    @Volatile private var lastSession: PlaybackSessionState = PlaybackSessionState()
    @Volatile private var lastCapsuleKey: String? = null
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
        val intent = Intent(appContext, LiveRoomActivity::class.java)
            .putExtra(LiveRoomActivity.EXTRA_ROOM_ID, fresh.roomId)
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
        // 分 P 胶囊已移除，不再因分 P 元数据触发超级岛或分 P 进度通知。
        refreshCapsule()
    }

    fun onAudioOnlyChanged(enabled: Boolean) {
        if (audioOnly == enabled) return
        audioOnly = enabled
        refreshCapsule()
    }

    fun onPlaybackSessionChanged(session: PlaybackSessionState) {
        lastSession = session
        refreshCapsule()
    }

    private fun refreshCapsule() {
        val mgr = manager ?: return
        val session = lastSession
        val shouldShow = session.active && (session.detached || audioOnly)
        if (!shouldShow) {
            if (lastCapsuleKey != null) {
                lastCapsuleKey = null
                runCatching { mgr.cancel(PLAYBACK_CAPSULE_NOTIFICATION_ID) }
            }
            return
        }
        if (!canNotify()) return
        ensureChannels()
        val playback = session.playback
        val progressPercent = if (playback.durationMs > 0L) {
            ((playback.positionMs * 100L) / playback.durationMs).toInt().coerceIn(0, 100)
        } else {
            0
        }
        val liveRoomId = session.liveRoomId?.takeIf { it > 0L }
        val bvid = session.video?.bvid.orEmpty()
        val dedupKey = "${liveRoomId ?: bvid}|$audioOnly|${session.detached}|${playback.playing}|${progressPercent / 2}"
        if (dedupKey == lastCapsuleKey) return
        lastCapsuleKey = dedupKey
        val contentIntent = if (liveRoomId != null) {
            val intent = Intent(appContext, LiveRoomActivity::class.java)
                .putExtra(LiveRoomActivity.EXTRA_ROOM_ID, liveRoomId)
            PendingIntent.getActivity(
                appContext,
                liveRoomId.toInt(),
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        } else {
            bvid.takeIf { it.isNotBlank() }?.let { safeBvid ->
                val intent = createRouteIntent(appContext, Route.Video(bvid = safeBvid))
                PendingIntent.getActivity(
                    appContext,
                    PLAYBACK_CAPSULE_NOTIFICATION_ID,
                    intent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                )
            }
        }
        val spec = HyperLiveUpdates.buildEpisodeAudioLiveSpec(
            channelId = CAPSULE_CHANNEL_ID,
            notificationId = PLAYBACK_CAPSULE_NOTIFICATION_ID,
            videoTitle = session.title.ifBlank { session.video?.title.orEmpty() },
            audioOnly = audioOnly || session.detached,
            playing = playback.playing,
            progressPercent = progressPercent,
            smallIconRes = android.R.drawable.ic_media_play,
            contentIntent = contentIntent,
        )
        val notification = HyperLiveUpdates.buildNotification(appContext, spec)
        runCatching { mgr.notify(PLAYBACK_CAPSULE_NOTIFICATION_ID, notification) }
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
        val capsuleChannel = NotificationChannel(
            CAPSULE_CHANNEL_ID,
            "连播与后台听视频状态",
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = "分 P 连播与后台听视频超级岛状态胶囊"
            setShowBadge(false)
        }
        runCatching {
            mgr.createNotificationChannel(liveChannel)
            mgr.createNotificationChannel(capsuleChannel)
            channelsReady = true
        }
    }

    companion object {
        const val LIVE_CHANNEL_ID = "live_follow_reminder"
        const val CAPSULE_CHANNEL_ID = "playback_live_capsule"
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

package com.aritxonly.bdfun.ui

import android.app.PendingIntent
import android.content.Intent
import com.aritxonly.bdfun.AppGraph
import com.aritxonly.bdfun.PortraitFeedActivity
import com.aritxonly.bdfun.core.application.BackgroundDiscPlayback
import com.aritxonly.bdfun.core.navigation.Route
import com.aritxonly.bdfun.infra.playback.PlaybackForegroundService
import com.aritxonly.bdfun.infra.playback.PlaybackMediaNotificationCoordinator
import com.aritxonly.bdfun.navigation.createRouteIntent
import com.aritxonly.bdfun.navigation.videoRoute

/** 系统组件只装配进程依赖，通知与媒体会话实现在 infra:playback。 */
class BackgroundPlaybackService : PlaybackForegroundService() {
    override val playback: BackgroundDiscPlayback get() = AppGraph.backgroundPlayback
    override val notifications: PlaybackMediaNotificationCoordinator get() = AppGraph.playbackNotifications
    override fun onCreate() { AppGraph.ensure(applicationContext); super.onCreate() }
    override fun createContentIntent(): PendingIntent? {
        val snapshot = playback.state.value
        val roomId = snapshot.live.roomId?.takeIf { it > 0L }
        if (roomId != null) {
            val intent = createRouteIntent(this, Route.LiveRoom(roomId = roomId))
                .putExtra(EXTRA_FROM_PLAYBACK_CAPSULE, true)
                .apply {
                    flags = if (snapshot.detached) {
                        Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                    } else {
                        Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or Intent.FLAG_ACTIVITY_SINGLE_TOP
                    }
                }
            return PendingIntent.getActivity(
                this,
                PLAYBACK_CONTENT_REQUEST_CODE,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        }
        val video = snapshot.video ?: return null
        if (video.bvid.isBlank() && video.aid <= 0L) return null
        val intent = createRouteIntent(this, videoRoute(video)).apply {
            putExtra(EXTRA_FROM_PLAYBACK_CAPSULE, true)
            if (!snapshot.detached &&
                AppGraph.backgroundPlayback.foregroundHostClassName == PortraitFeedActivity::class.java.name
            ) {
                setClass(this@BackgroundPlaybackService, PortraitFeedActivity::class.java)
            }
            flags = if (snapshot.detached) {
                Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            } else {
                Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or Intent.FLAG_ACTIVITY_SINGLE_TOP
            }
        }
        return PendingIntent.getActivity(
            this,
            PLAYBACK_CONTENT_REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }
    companion object {
        const val ACTION_START = PlaybackForegroundService.ACTION_START
        const val ACTION_TOGGLE = PlaybackForegroundService.ACTION_TOGGLE
        const val ACTION_PREV = PlaybackForegroundService.ACTION_PREV
        const val ACTION_NEXT = PlaybackForegroundService.ACTION_NEXT
        const val ACTION_STOP = PlaybackForegroundService.ACTION_STOP
        const val EXTRA_FROM_PLAYBACK_CAPSULE = "com.aritxonly.bdfun.FROM_PLAYBACK_CAPSULE"
        private const val PLAYBACK_CONTENT_REQUEST_CODE = 4201

        /** 超级岛点击时刻可能已自动切歌/切换直播间，优先解析后台播放器当前真实目标，避免用旧快照误停播放器。 */
        internal fun resolveLiveCapsuleRoute(
            intent: Intent,
            fallbackRoute: Route.Video?,
        ): LiveCapsuleTarget {
            if (!intent.getBooleanExtra(EXTRA_FROM_PLAYBACK_CAPSULE, false)) {
                return LiveCapsuleTarget.Video(fallbackRoute)
            }
            val state = AppGraph.backgroundPlayback.state.value
            val liveRoomId = state.live.roomId?.takeIf { it > 0L }
            if (liveRoomId != null) return LiveCapsuleTarget.Live(liveRoomId)
            val liveVideo = state.video?.takeIf { state.active || state.detached }
            if (liveVideo != null && (liveVideo.bvid.isNotBlank() || liveVideo.aid > 0L)) {
                return LiveCapsuleTarget.Video(videoRoute(liveVideo))
            }
            return LiveCapsuleTarget.Video(fallbackRoute)
        }
    }
}

internal sealed interface LiveCapsuleTarget {
    data class Live(val roomId: Long) : LiveCapsuleTarget
    data class Video(val route: Route.Video?) : LiveCapsuleTarget
}

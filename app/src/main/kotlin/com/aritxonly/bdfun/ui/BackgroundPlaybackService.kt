package com.aritxonly.bdfun.ui

import android.app.PendingIntent
import android.content.Intent
import com.aritxonly.bdfun.AppGraph
import com.aritxonly.bdfun.LiveRoomActivity
import com.aritxonly.bdfun.PortraitFeedActivity
import com.aritxonly.bdfun.core.application.BackgroundDiscPlayback
import com.aritxonly.bdfun.core.navigation.Route
import com.aritxonly.bdfun.infra.playback.PlaybackForegroundService
import com.aritxonly.bdfun.navigation.createRouteIntent

/** 系统组件只装配进程依赖，通知与媒体会话实现在 infra:playback。 */
class BackgroundPlaybackService : PlaybackForegroundService() {
    override val playback: BackgroundDiscPlayback get() = AppGraph.backgroundPlayback
    override fun onCreate() { AppGraph.ensure(applicationContext); super.onCreate() }
    override fun createContentIntent(): PendingIntent? {
        val snapshot = playback.state.value
        val roomId = snapshot.liveRoomId?.takeIf { it > 0L }
        if (roomId != null) {
            val intent = Intent(this, LiveRoomActivity::class.java)
                .putExtra(LiveRoomActivity.EXTRA_ROOM_ID, roomId)
            return PendingIntent.getActivity(
                this,
                roomId.toInt(),
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        }
        val video = snapshot.video ?: return null
        if (video.bvid.isBlank() && video.aid <= 0L) return null
        val intent = createRouteIntent(this, Route.Video(video.bvid, video.aid, video)).apply {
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
        val requestCode = video.bvid.hashCode().takeIf { it != 0 } ?: video.aid.toInt()
        return PendingIntent.getActivity(
            this,
            requestCode,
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
    }
}

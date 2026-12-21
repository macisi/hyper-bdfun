package com.aritxonly.bdfun.ui

import android.app.PendingIntent
import android.content.Intent
import com.aritxonly.bdfun.AppGraph
import com.aritxonly.bdfun.LiveRoomActivity
import com.aritxonly.bdfun.core.application.BackgroundDiscPlayback
import com.aritxonly.bdfun.infra.playback.PlaybackForegroundService

/** 系统组件只装配进程依赖，通知与媒体会话实现在 infra:playback。 */
class BackgroundPlaybackService : PlaybackForegroundService() {
    override val playback: BackgroundDiscPlayback get() = AppGraph.backgroundPlayback
    override fun onCreate() { AppGraph.ensure(applicationContext); super.onCreate() }
    override fun createContentIntent(): PendingIntent? {
        val roomId = playback.state.value.liveRoomId?.takeIf { it > 0L } ?: return null
        val intent = Intent(this, LiveRoomActivity::class.java)
            .putExtra(LiveRoomActivity.EXTRA_ROOM_ID, roomId)
        return PendingIntent.getActivity(
            this,
            roomId.toInt(),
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

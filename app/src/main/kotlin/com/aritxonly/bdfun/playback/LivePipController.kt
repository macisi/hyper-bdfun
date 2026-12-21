package com.aritxonly.bdfun.playback

import android.app.PendingIntent
import android.app.PictureInPictureParams
import android.app.RemoteAction
import android.content.Context
import android.content.Intent
import android.graphics.Rect
import android.graphics.drawable.Icon
import android.util.Rational
import com.aritxonly.bdfun.LiveRoomActivity
import com.aritxonly.bdfun.R

internal const val ACTION_LIVE_PIP_TOGGLE_PLAY = "com.aritxonly.bdfun.action.LIVE_PIP_TOGGLE_PLAY"
internal const val ACTION_LIVE_PIP_AUDIO_ONLY = "com.aritxonly.bdfun.action.LIVE_PIP_AUDIO_ONLY"

internal fun buildLivePipParams(
    context: Context,
    playing: Boolean,
    autoEnter: Boolean,
    sourceRect: Rect?,
): PictureInPictureParams {
    val togglePlayIntent = PendingIntent.getBroadcast(
        context,
        4101,
        Intent(ACTION_LIVE_PIP_TOGGLE_PLAY).setPackage(context.packageName),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
    val playAction = RemoteAction(
        Icon.createWithResource(context, if (playing) R.drawable.ic_pip_pause else R.drawable.ic_pip_play),
        if (playing) "暂停" else "播放",
        if (playing) "暂停直播" else "继续直播",
        togglePlayIntent,
    )
    val audioOnlyIntent = PendingIntent.getBroadcast(
        context,
        4102,
        Intent(ACTION_LIVE_PIP_AUDIO_ONLY).setPackage(context.packageName),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
    val audioAction = RemoteAction(
        Icon.createWithResource(context, R.drawable.ic_pip_audio),
        "仅播声音",
        "切换仅播声音省流",
        audioOnlyIntent,
    )
    return PictureInPictureParams.Builder()
        .setAspectRatio(Rational(16, 9))
        .setAutoEnterEnabled(autoEnter)
        .setSeamlessResizeEnabled(true)
        .setActions(listOf(playAction, audioAction))
        .apply {
            if (sourceRect != null && !sourceRect.isEmpty) {
                setSourceRectHint(sourceRect)
            }
        }
        .build()
}

internal fun LiveRoomActivity.tryEnterLivePip(params: PictureInPictureParams): Boolean =
    runCatching { enterPictureInPictureMode(params) }.getOrDefault(false)

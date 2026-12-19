package com.aritxonly.bdfun.infra.playback

import androidx.media3.common.Player
import com.aritxonly.bdfun.core.application.PlaybackPhase
import com.aritxonly.bdfun.core.application.PlaybackSnapshot

internal data class Media3SessionPlaybackState(
    val playbackState: Int,
    val playWhenReady: Boolean,
    val isPlaying: Boolean,
    val errorCode: String? = null,
)

/** 缓冲与用户暂停是不同状态，系统会话必须保留这个区别。 */
internal fun mediaSessionPlaybackState(snapshot: PlaybackSnapshot): Media3SessionPlaybackState = when {
    snapshot.error != null -> Media3SessionPlaybackState(
        playbackState = Player.STATE_IDLE,
        playWhenReady = false,
        isPlaying = false,
        errorCode = snapshot.error?.code,
    )
    snapshot.phase == PlaybackPhase.Ended -> Media3SessionPlaybackState(
        playbackState = Player.STATE_ENDED,
        playWhenReady = snapshot.playWhenReady,
        isPlaying = false,
    )
    snapshot.phase == PlaybackPhase.Buffering -> Media3SessionPlaybackState(
        playbackState = Player.STATE_BUFFERING,
        playWhenReady = snapshot.playWhenReady,
        isPlaying = false,
    )
    snapshot.playing || snapshot.phase == PlaybackPhase.Ready -> Media3SessionPlaybackState(
        playbackState = Player.STATE_READY,
        playWhenReady = snapshot.playWhenReady,
        isPlaying = snapshot.playing && snapshot.playWhenReady,
    )
    else -> Media3SessionPlaybackState(
        playbackState = Player.STATE_IDLE,
        playWhenReady = snapshot.playWhenReady,
        isPlaying = false,
    )
}

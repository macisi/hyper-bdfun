@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.aritxonly.bdfun.infra.playback

import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.exoplayer.ExoPlayer
import com.aritxonly.bdfun.core.application.PlaybackPhase
import com.aritxonly.bdfun.core.application.PlaybackSnapshot
import com.aritxonly.bdfun.core.application.reducePlaybackSnapshot

internal fun Player.playbackPhase(): PlaybackPhase = when (playbackState) {
    Player.STATE_BUFFERING -> PlaybackPhase.Buffering
    Player.STATE_READY -> PlaybackPhase.Ready
    Player.STATE_ENDED -> PlaybackPhase.Ended
    else -> PlaybackPhase.Idle
}

internal fun Player.capturePlaybackSnapshot(
    previous: PlaybackSnapshot,
    phase: PlaybackPhase,
    renderedSize: VideoSize,
): PlaybackSnapshot = reducePlaybackSnapshot(
    previous, phase, isPlaying, playWhenReady, currentPosition, bufferedPosition, duration, playbackParameters.speed,
).copy(
    videoFrame = renderedSize.toPlaybackVideoFrame(
        resolveSelectedVideoFormat((this as? ExoPlayer)?.videoFormat, currentTracks),
    ),
)

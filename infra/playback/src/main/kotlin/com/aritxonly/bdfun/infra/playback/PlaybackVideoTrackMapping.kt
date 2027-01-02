@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.aritxonly.bdfun.infra.playback

import androidx.media3.common.Format
import androidx.media3.common.VideoSize
import com.aritxonly.bdfun.core.application.PlaybackVideoFrame
import com.aritxonly.bdfun.core.application.PlaybackVideoTrack

internal fun VideoSize.toPlaybackVideoFrame(format: Format?) = PlaybackVideoFrame(
    width.coerceAtLeast(0),
    height.coerceAtLeast(0),
    format?.toPlaybackVideoTrack(),
)

internal fun Format.toPlaybackVideoTrack() = PlaybackVideoTrack(
    id = id,
    width = width.coerceAtLeast(0),
    height = height.coerceAtLeast(0),
    bitrate = bitrate.coerceAtLeast(0),
    codecs = codecs,
)

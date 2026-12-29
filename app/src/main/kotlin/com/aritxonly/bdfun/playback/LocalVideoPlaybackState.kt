package com.aritxonly.bdfun.playback

import com.aritxonly.bdfun.core.application.PlaybackVideoOutputMode
import com.aritxonly.bdfun.core.domain.LocalVideoResizeMode

internal data class LocalTrackOption(
    val groupIndex: Int,
    val trackIndex: Int,
    val label: String,
    val selected: Boolean,
)

internal data class LocalVideoMediaInfo(
    val hasMedia: Boolean = false,
    val mediaKey: String = "",
    val title: String = "本地视频",
    val videoWidth: Int = 0,
    val videoHeight: Int = 0,
    val videoFrameRate: Float = 0f,
    val outputMode: PlaybackVideoOutputMode = PlaybackVideoOutputMode.Standard,
)

internal data class LocalVideoDisplayOptions(
    val speed: Float = 1.0f,
    val boostActive: Boolean = false,
    val resizeMode: LocalVideoResizeMode = LocalVideoResizeMode.Fit,
    val loopSingle: Boolean = false,
    val mirrored: Boolean = false,
    val resumedFromMs: Long? = null,
)

internal data class LocalVideoTracksState(
    val audioTracks: List<LocalTrackOption> = emptyList(),
    val subtitleTracks: List<LocalTrackOption> = emptyList(),
    val subtitlesDisabled: Boolean = false,
    val externalSubtitleName: String? = null,
)

internal data class LocalVideoPlaybackState(
    val media: LocalVideoMediaInfo = LocalVideoMediaInfo(),
    val options: LocalVideoDisplayOptions = LocalVideoDisplayOptions(),
    val tracks: LocalVideoTracksState = LocalVideoTracksState(),
    val playing: Boolean = false,
    val buffering: Boolean = false,
    val ended: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val error: String? = null,
) {
    val hasMedia get() = media.hasMedia
    val mediaKey get() = media.mediaKey
    val title get() = media.title
    val videoWidth get() = media.videoWidth
    val videoHeight get() = media.videoHeight
    val videoFrameRate get() = media.videoFrameRate
    val outputMode get() = media.outputMode
    val speed get() = options.speed
    val boostActive get() = options.boostActive
    val resizeMode get() = options.resizeMode
    val loopSingle get() = options.loopSingle
    val mirrored get() = options.mirrored
    val resumedFromMs get() = options.resumedFromMs
    val audioTracks get() = tracks.audioTracks
    val subtitleTracks get() = tracks.subtitleTracks
    val subtitlesDisabled get() = tracks.subtitlesDisabled
    val externalSubtitleName get() = tracks.externalSubtitleName
}

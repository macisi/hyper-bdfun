@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.aritxonly.bdfun.infra.playback

import androidx.media3.common.PlaybackException
import androidx.media3.decoder.flac.LibflacAudioRenderer
import androidx.media3.exoplayer.ExoPlaybackException

internal fun isFlacDecoderError(error: PlaybackException): Boolean =
    error is ExoPlaybackException && error.rendererName == LibflacAudioRenderer.NAME &&
        (error.errorCode == PlaybackException.ERROR_CODE_DECODER_INIT_FAILED ||
            error.errorCode == PlaybackException.ERROR_CODE_DECODING_FAILED)

internal fun shouldFallbackDashAudio(
    manifest: String?,
    fallbackDone: Boolean,
    errorCodeName: String,
    flacDecoderError: Boolean,
): Boolean =
    !fallbackDone && manifest != null && manifest.contains("<Representation id=\"audio\"") &&
        (manifest.contains("<Representation id=\"flac-") || manifest.contains("<Representation id=\"dolby-")) &&
        (flacDecoderError || errorCodeName in dashAudioRuntimeErrors)

private val EXTRA_AUDIO_ADAPTATION_SET_REGEX = Regex(
    """\s*<AdaptationSet\b[^>]*>\s*<Representation\s+id="(?:flac|dolby)-[^"]*"[\s\S]*?</AdaptationSet>"""
)

/** 在回退标准 AAC 前移除 MPD 中扩展音轨（FLAC/Dolby），避免 TrackSelector 在首帧前再次选中故障轨。 */
internal fun stripNonStandardDashAudio(manifest: String): String =
    EXTRA_AUDIO_ADAPTATION_SET_REGEX.replace(manifest, "")

private val dashAudioRuntimeErrors = setOf(
    "ERROR_CODE_FAILED_RUNTIME_CHECK",
    "ERROR_CODE_AUDIO_TRACK_INIT_FAILED",
    "ERROR_CODE_AUDIO_TRACK_WRITE_FAILED",
    "ERROR_CODE_DECODER_INIT_FAILED",
    "ERROR_CODE_DECODING_FAILED",
    "ERROR_CODE_TIMEOUT",
)

@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.aritxonly.bdfun.infra.playback

import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.Tracks
import com.aritxonly.bdfun.core.application.PlaybackAudioBadge
import com.aritxonly.bdfun.core.application.PlaybackAudioTrackInfo

internal fun resolveMedia3AudioTrackInfo(
    audioFormat: Format?,
    tracks: Tracks,
    spatialActive: Boolean,
): PlaybackAudioTrackInfo {
    var selectedFormat: Format? = null
    for (group in tracks.groups) {
        if (group.type != C.TRACK_TYPE_AUDIO || !group.isSelected) continue
        for (i in 0 until group.length) {
            if (!group.isTrackSelected(i)) continue
            selectedFormat = group.getTrackFormat(i)
            break
        }
        if (selectedFormat != null) break
    }
    val format = selectedFormat ?: audioFormat ?: return PlaybackAudioTrackInfo()
    val mime = format.sampleMimeType.orEmpty().lowercase()
    val codec = format.codecs.orEmpty().ifBlank { mime }.trim()
    val badge = resolveAudioBadge(mime, codec)
    val bitrate = format.bitrate.takeIf { it > 0 } ?: format.averageBitrate.takeIf { it > 0 } ?: 0
    return PlaybackAudioTrackInfo(
        badge = badge,
        codec = displayAudioCodec(mime, codec),
        sampleRateHz = format.sampleRate.takeIf { it > 0 } ?: 0,
        channelCount = format.channelCount.takeIf { it > 0 } ?: 0,
        bitrateBps = bitrate,
        spatialActive = spatialActive,
    )
}

private fun resolveAudioBadge(mime: String, codec: String): PlaybackAudioBadge {
    val lowerCodec = codec.lowercase()
    return when {
        mime == "audio/eac3-joc" ||
            mime == "audio/eac3" ||
            mime == "audio/ac4" ||
            mime == "audio/ac3" ||
            lowerCodec.startsWith("ec-3") ||
            lowerCodec.startsWith("ac-4") ||
            lowerCodec.startsWith("ac-3") ||
            lowerCodec.startsWith("dtsx") -> PlaybackAudioBadge.DolbyAtmos
        mime == "audio/flac" || lowerCodec.contains("flac") -> PlaybackAudioBadge.HiResFlac
        else -> PlaybackAudioBadge.Standard
    }
}

private fun displayAudioCodec(mime: String, codec: String): String {
    val lowerCodec = codec.lowercase()
    return when {
        mime == "audio/eac3-joc" -> "E-AC-3 JOC"
        mime == "audio/eac3" || lowerCodec.startsWith("ec-3") -> "E-AC-3"
        mime == "audio/ac4" || lowerCodec.startsWith("ac-4") -> "AC-4"
        mime == "audio/flac" || lowerCodec.contains("flac") -> "FLAC"
        mime == "audio/mp4a-latm" || lowerCodec.startsWith("mp4a") -> "AAC"
        else -> codec.removePrefix("audio/").uppercase()
    }
}

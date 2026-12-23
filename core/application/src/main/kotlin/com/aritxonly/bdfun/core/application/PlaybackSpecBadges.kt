package com.aritxonly.bdfun.core.application

import com.aritxonly.bdfun.core.model.video.PlayInfo
import com.aritxonly.bdfun.core.model.video.Quality
import kotlin.math.max
import kotlin.math.min

enum class VideoSpecBadgeTone {
    Gold,
    Accent,
    Neutral,
}

data class VideoSpecBadge(
    val label: String,
    val tone: VideoSpecBadgeTone,
)

/**
 * Infuse 风格音视频规格徽章推导：优先使用播放器实时上报的 [telemetry]，
 * 在尚未就绪时结合 [quality] 与 [playInfo] 补全分辨率、帧率、HDR、编码与音轨标签。
 */
fun buildInfuseSpecBadges(
    telemetry: PlaybackTelemetry,
    quality: Quality?,
    playInfo: PlayInfo?,
): List<VideoSpecBadge> {
    val badges = mutableListOf<VideoSpecBadge>()

    resolveResolutionBadge(telemetry, quality)?.let { badges += it }
    resolveFpsBadge(telemetry, quality)?.let { badges += it }
    resolveDynamicRangeBadge(telemetry, quality)?.let { badges += it }
    resolveVideoCodecBadge(telemetry, quality)?.let { badges += it }
    badges += resolveAudioSpecBadges(telemetry, playInfo)

    if (telemetry.hardwareAccelerated == true) {
        badges += VideoSpecBadge("硬件直通", VideoSpecBadgeTone.Neutral)
    }

    return badges.distinctBy { it.label }
}

private fun resolveResolutionBadge(
    telemetry: PlaybackTelemetry,
    quality: Quality?,
): VideoSpecBadge? {
    val width = telemetry.videoWidth.takeIf { it > 0 } ?: (quality?.width ?: 0)
    val height = telemetry.videoHeight.takeIf { it > 0 } ?: (quality?.height ?: 0)
    if (width > 0 && height > 0) {
        val longSide = max(width, height)
        val shortSide = min(width, height)
        return when {
            longSide >= 7600 || shortSide >= 4320 -> VideoSpecBadge("8K", VideoSpecBadgeTone.Gold)
            longSide >= 3800 || shortSide >= 2160 -> VideoSpecBadge("4K", VideoSpecBadgeTone.Gold)
            longSide >= 2500 || shortSide >= 1440 -> VideoSpecBadge("2K", VideoSpecBadgeTone.Accent)
            longSide >= 1900 || shortSide >= 1080 -> VideoSpecBadge("1080P", VideoSpecBadgeTone.Accent)
            longSide >= 1200 || shortSide >= 720 -> VideoSpecBadge("720P", VideoSpecBadgeTone.Neutral)
            else -> null
        }
    }
    return when (quality?.id) {
        127 -> VideoSpecBadge("8K", VideoSpecBadgeTone.Gold)
        120, 125, 126 -> VideoSpecBadge("4K", VideoSpecBadgeTone.Gold)
        80, 112, 116 -> VideoSpecBadge("1080P", VideoSpecBadgeTone.Accent)
        64, 74 -> VideoSpecBadge("720P", VideoSpecBadgeTone.Neutral)
        else -> null
    }
}

private fun resolveFpsBadge(
    telemetry: PlaybackTelemetry,
    quality: Quality?,
): VideoSpecBadge? {
    val fps = telemetry.videoFps.takeIf { it > 0f } ?: parseQualityFps(quality?.frameRate)
    return when {
        fps >= 110f -> VideoSpecBadge("120fps", VideoSpecBadgeTone.Gold)
        fps >= 50f -> VideoSpecBadge("60fps", VideoSpecBadgeTone.Accent)
        else -> null
    }
}

private fun resolveDynamicRangeBadge(
    telemetry: PlaybackTelemetry,
    quality: Quality?,
): VideoSpecBadge? {
    val range = when {
        telemetry.dynamicRange != PlaybackDynamicRange.Sdr -> telemetry.dynamicRange
        quality == null -> PlaybackDynamicRange.Sdr
        quality.id == 126 ||
            quality.codec.contains("dvh", ignoreCase = true) ||
            quality.codec.contains("dolby", ignoreCase = true) -> PlaybackDynamicRange.DolbyVision
        quality.id == 125 -> PlaybackDynamicRange.Hdr10
        else -> PlaybackDynamicRange.Sdr
    }
    return when (range) {
        PlaybackDynamicRange.DolbyVision -> VideoSpecBadge("Dolby Vision", VideoSpecBadgeTone.Gold)
        PlaybackDynamicRange.Hdr10 -> VideoSpecBadge("HDR10", VideoSpecBadgeTone.Gold)
        PlaybackDynamicRange.Hlg -> VideoSpecBadge("HLG", VideoSpecBadgeTone.Gold)
        PlaybackDynamicRange.Sdr -> null
    }
}

private fun resolveVideoCodecBadge(
    telemetry: PlaybackTelemetry,
    quality: Quality?,
): VideoSpecBadge? {
    val raw = telemetry.videoCodec.ifBlank { quality?.codec.orEmpty() }.lowercase()
    val label = when {
        raw.contains("av1") || raw.contains("av01") -> "AV1"
        raw.contains("hevc") || raw.contains("hev") || raw.contains("hvc") || raw.contains("h265") -> "HEVC"
        raw.contains("avc") || raw.contains("h264") -> "AVC"
        else -> return null
    }
    return VideoSpecBadge(label, VideoSpecBadgeTone.Neutral)
}

private fun resolveAudioSpecBadges(
    telemetry: PlaybackTelemetry,
    playInfo: PlayInfo?,
): List<VideoSpecBadge> {
    val audio = telemetry.audio
    val badges = mutableListOf<VideoSpecBadge>()
    when (audio.badge) {
        PlaybackAudioBadge.DolbyAtmos -> badges += VideoSpecBadge("Dolby Atmos", VideoSpecBadgeTone.Gold)
        PlaybackAudioBadge.HiResFlac -> badges += VideoSpecBadge("Hi-Res", VideoSpecBadgeTone.Gold)
        PlaybackAudioBadge.Standard -> if (audio.codec.isBlank()) {
            when {
                playInfo?.dolbyAudio != null -> badges += VideoSpecBadge("Dolby Atmos", VideoSpecBadgeTone.Gold)
                playInfo?.flacAudio != null -> badges += VideoSpecBadge("Hi-Res", VideoSpecBadgeTone.Gold)
            }
        }
    }
    when (audio.channelCount) {
        8 -> badges += VideoSpecBadge("7.1", VideoSpecBadgeTone.Accent)
        6 -> badges += VideoSpecBadge("5.1", VideoSpecBadgeTone.Accent)
    }
    if (audio.spatialActive) {
        badges += VideoSpecBadge("空间音频", VideoSpecBadgeTone.Accent)
    }
    return badges
}

private fun parseQualityFps(raw: String?): Float {
    val text = raw?.trim().orEmpty()
    if (text.isEmpty()) return 0f
    if ('/' in text) {
        val parts = text.split('/')
        if (parts.size == 2) {
            val num = parts[0].toFloatOrNull() ?: return 0f
            val den = parts[1].toFloatOrNull() ?: return 0f
            if (den > 0f) return num / den
        }
    }
    return text.toFloatOrNull() ?: 0f
}

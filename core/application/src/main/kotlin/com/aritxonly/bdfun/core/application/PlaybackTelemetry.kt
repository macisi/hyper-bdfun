package com.aritxonly.bdfun.core.application

import java.util.Locale

enum class PlaybackDynamicRange {
    Sdr,
    Hdr10,
    Hlg,
    DolbyVision,
}

data class PlaybackVideoTrackInfo(
    val codec: String = "",
    val codecRaw: String = "",
    val width: Int = 0,
    val height: Int = 0,
    val fps: Float = 0f,
    val bitrateBps: Long = 0L,
    val decoderName: String = "",
    val hardwareAccelerated: Boolean? = null,
    val dynamicRange: PlaybackDynamicRange = PlaybackDynamicRange.Sdr,
    val colorTransferName: String = "",
    val droppedFrames: Long = 0L,
)

data class PlaybackTransportTelemetry(
    val audioDecoderName: String = "",
    val bandwidthEstimateBps: Long = 0L,
    val transferredBytes: Long = 0L,
    val bufferedMs: Long = 0L,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val playbackSpeed: Float = 1f,
    val activeUrlHost: String = "",
)

data class PlaybackVideoQuality(val mediaKey: String, val qualityId: Int)

data class PlaybackTelemetry(
    val video: PlaybackVideoTrackInfo = PlaybackVideoTrackInfo(),
    val audio: PlaybackAudioTrackInfo = PlaybackAudioTrackInfo(),
    val transport: PlaybackTransportTelemetry = PlaybackTransportTelemetry(),
    val videoQuality: PlaybackVideoQuality? = null,
) {
    val videoCodec: String get() = video.codec
    val videoCodecRaw: String get() = video.codecRaw
    val videoWidth: Int get() = video.width
    val videoHeight: Int get() = video.height
    val videoFps: Float get() = video.fps
    val videoBitrateBps: Long get() = video.bitrateBps
    val videoDecoderName: String get() = video.decoderName
    val hardwareAccelerated: Boolean? get() = video.hardwareAccelerated
    val dynamicRange: PlaybackDynamicRange get() = video.dynamicRange
    val colorTransferName: String get() = video.colorTransferName
    val droppedFrames: Long get() = video.droppedFrames
    val audioDecoderName: String get() = transport.audioDecoderName
    val bandwidthEstimateBps: Long get() = transport.bandwidthEstimateBps
    val transferredBytes: Long get() = transport.transferredBytes
    val bufferedMs: Long get() = transport.bufferedMs
    val positionMs: Long get() = transport.positionMs
    val durationMs: Long get() = transport.durationMs
    val playbackSpeed: Float get() = transport.playbackSpeed
    val activeUrlHost: String get() = transport.activeUrlHost
}

/**
 * 合并片源预判的 [targetMode] 与解码器实时上报的 [dynamicRange]，
 * 确保在自动画质或 1080P/4K 档位下实际解码出 HDR10/HLG/杜比视界流时仍能正确触发 HDR 窗口与直通策略。
 */
fun resolveEffectiveVideoOutputMode(
    targetMode: PlaybackVideoOutputMode?,
    dynamicRange: PlaybackDynamicRange,
): PlaybackVideoOutputMode = when (dynamicRange) {
    PlaybackDynamicRange.DolbyVision -> PlaybackVideoOutputMode.DolbyVision
    PlaybackDynamicRange.Hdr10, PlaybackDynamicRange.Hlg ->
        if (targetMode == PlaybackVideoOutputMode.DolbyVision) {
            PlaybackVideoOutputMode.DolbyVision
        } else {
            PlaybackVideoOutputMode.Hdr
        }
    PlaybackDynamicRange.Sdr -> targetMode ?: PlaybackVideoOutputMode.Standard
}

fun formatStatsForNerdsClipboard(
    bvid: String,
    cid: Long,
    qualityLabel: String,
    telemetry: PlaybackTelemetry,
): String = buildString {
    val res = if (telemetry.videoWidth > 0 && telemetry.videoHeight > 0) {
        "${telemetry.videoWidth}x${telemetry.videoHeight}"
    } else {
        "-"
    }
    val fps = if (telemetry.videoFps > 0f) {
        String.format(Locale.US, "%.2f fps", telemetry.videoFps)
    } else {
        "-"
    }
    val dynamicRange = when (telemetry.dynamicRange) {
        PlaybackDynamicRange.DolbyVision -> "Dolby Vision"
        PlaybackDynamicRange.Hdr10 -> "HDR10 (PQ)"
        PlaybackDynamicRange.Hlg -> "HLG"
        PlaybackDynamicRange.Sdr -> "SDR"
    }
    val videoDecoderMode = when (telemetry.hardwareAccelerated) {
        true -> "HW"
        false -> "SW"
        null -> "-"
    }
    val videoCodecText = telemetry.videoCodecRaw.ifBlank { telemetry.videoCodec }.ifBlank { "-" }
    val audioSummary = telemetry.audio.summaryText().ifBlank { "-" }
    val bandwidthMbps = if (telemetry.bandwidthEstimateBps > 0L) {
        String.format(Locale.US, "%.2f Mbps", telemetry.bandwidthEstimateBps / 1_000_000.0)
    } else {
        "-"
    }
    val videoBitrate = if (telemetry.videoBitrateBps > 0L) {
        String.format(Locale.US, "%.2f Mbps", telemetry.videoBitrateBps / 1_000_000.0)
    } else {
        "-"
    }
    val bufferAheadSec = ((telemetry.bufferedMs - telemetry.positionMs).coerceAtLeast(0L)) / 1000.0
    val transferredMb = telemetry.transferredBytes / (1024.0 * 1024.0)

    appendLine("Video ID: $bvid / cid=$cid ($qualityLabel)")
    appendLine("Viewport/Res: $res @ $fps")
    appendLine("Video Codec: $videoCodecText | $dynamicRange | $videoBitrate")
    appendLine("Video Decoder: ${telemetry.videoDecoderName.ifBlank { "-" }} ($videoDecoderMode) | Dropped: ${telemetry.droppedFrames}")
    appendLine("Audio: $audioSummary")
    appendLine("Audio Decoder: ${telemetry.audioDecoderName.ifBlank { "-" }}")
    appendLine(
        String.format(
            Locale.US,
            "Network/Buffer: %s | Read Ahead: %.1fs | Transferred: %.2f MB | Speed: %.2fx",
            bandwidthMbps,
            bufferAheadSec,
            transferredMb,
            telemetry.playbackSpeed,
        ),
    )
    if (telemetry.activeUrlHost.isNotBlank()) {
        appendLine("Host: ${telemetry.activeUrlHost}")
    }
}.trimEnd()

@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.aritxonly.bdfun.infra.playback

import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.common.Tracks
import androidx.media3.exoplayer.DecoderReuseEvaluation
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.analytics.AnalyticsListener
import com.aritxonly.bdfun.core.application.PlaybackAudioTrackInfo
import com.aritxonly.bdfun.core.application.PlaybackDynamicRange
import com.aritxonly.bdfun.core.application.PlaybackTelemetry
import com.aritxonly.bdfun.core.application.PlaybackSource
import com.aritxonly.bdfun.core.application.PlaybackVideoQuality
import com.aritxonly.bdfun.core.application.PlaybackTransportTelemetry
import com.aritxonly.bdfun.core.application.PlaybackVideoTrackInfo
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.net.URI

internal class Media3TelemetryCollector(
    private val onImportantChange: () -> Unit,
) : AnalyticsListener {
    @Volatile private var videoDecoderName: String = ""
    @Volatile private var hardwareAccelerated: Boolean? = null
    @Volatile private var audioDecoderName: String = ""
    private var videoInput: VideoInput? = null
    @Volatile private var droppedFramesCount: Long = 0L
    @Volatile private var bandwidthEstimateBps: Long = 0L

    private val mutableTelemetry = MutableStateFlow(PlaybackTelemetry())
    val telemetry: StateFlow<PlaybackTelemetry> = mutableTelemetry.asStateFlow()

    override fun onVideoDecoderInitialized(
        eventTime: AnalyticsListener.EventTime,
        decoderName: String,
        initializedTimestampMs: Long,
        initializationDurationMs: Long,
    ) {
        videoDecoderName = decoderName
        hardwareAccelerated = inferHardwareAccelerated(decoderName)
        onImportantChange()
    }

    override fun onAudioDecoderInitialized(
        eventTime: AnalyticsListener.EventTime,
        decoderName: String,
        initializedTimestampMs: Long,
        initializationDurationMs: Long,
    ) {
        audioDecoderName = decoderName
        onImportantChange()
    }

    override fun onVideoInputFormatChanged(
        eventTime: AnalyticsListener.EventTime,
        format: Format,
        decoderReuseEvaluation: DecoderReuseEvaluation?,
    ) {
        videoInput = VideoInput(format, eventTime.mediaPeriodId?.periodUid)
        onImportantChange()
    }

    override fun onAudioInputFormatChanged(
        eventTime: AnalyticsListener.EventTime,
        format: Format,
        decoderReuseEvaluation: DecoderReuseEvaluation?,
    ) {
        onImportantChange()
    }

    override fun onDroppedVideoFrames(
        eventTime: AnalyticsListener.EventTime,
        droppedFrames: Int,
        elapsedMs: Long,
    ) {
        if (droppedFrames > 0) droppedFramesCount += droppedFrames
    }

    override fun onBandwidthEstimate(
        eventTime: AnalyticsListener.EventTime,
        totalLoadTimeMs: Int,
        totalBytesLoaded: Long,
        bitrateEstimate: Long,
    ) {
        if (bitrateEstimate > 0L) bandwidthEstimateBps = bitrateEstimate
    }

    fun reset() {
        videoDecoderName = ""
        hardwareAccelerated = null
        audioDecoderName = ""
        videoInput = null
        droppedFramesCount = 0L
        bandwidthEstimateBps = 0L
        mutableTelemetry.value = PlaybackTelemetry()
    }

    fun sample(
        player: ExoPlayer,
        audioInfo: PlaybackAudioTrackInfo,
        source: PlaybackSource?,
        transferredBytes: Long,
    ): PlaybackTelemetry {
        val format = resolveSelectedVideoFormat(player.videoFormat ?: videoInput?.format, player.currentTracks)
        val snapshot = buildMedia3TelemetrySnapshot(
            format = format,
            audio = audioInfo,
            decoder = Media3DecoderTelemetry(
                videoDecoderName = videoDecoderName,
                hardwareAccelerated = hardwareAccelerated,
                droppedFrames = droppedFramesCount,
            ),
            transport = PlaybackTransportTelemetry(
                audioDecoderName = audioDecoderName,
                bandwidthEstimateBps = bandwidthEstimateBps,
                transferredBytes = transferredBytes,
                bufferedMs = player.bufferedPosition.coerceAtLeast(0L),
                positionMs = player.currentPosition.coerceAtLeast(0L),
                durationMs = player.duration.takeIf { it != C.TIME_UNSET && it > 0L } ?: 0L,
                playbackSpeed = player.playbackParameters.speed,
                activeUrlHost = extractUrlHost(source?.videoUrl),
            ),
        ).copy(videoQuality = confirmedVideoQuality(player, source))
        mutableTelemetry.value = snapshot
        return snapshot
    }

    /** videoOutputTarget 和已选 TrackGroup 都可能领先于解码器输入。 */
    private fun confirmedVideoQuality(player: ExoPlayer, source: PlaybackSource?): PlaybackVideoQuality? {
        val key = source?.mediaKey ?: return null
        val tracks = source.dash?.videoTracks ?: return null
        val input = videoInput ?: return null
        if (player.currentMediaItem?.mediaId != key || !player.currentTracks.isTypeSelected(C.TRACK_TYPE_VIDEO)) return null
        val timeline = player.currentTimeline
        val periodIndex = player.currentPeriodIndex
        if (periodIndex !in 0 until timeline.periodCount || input.periodUid != timeline.getUidOfPeriod(periodIndex)) return null
        val id = input.format.id?.toIntOrNull() ?: return null
        return PlaybackVideoQuality(key, id).takeIf { tracks.any { it.id == id } }
    }

    private data class VideoInput(val format: Format, val periodUid: Any?)

}

internal fun resolveSelectedVideoFormat(videoFormat: Format?, tracks: Tracks): Format? {
    if (videoFormat != null) return videoFormat
    for (group in tracks.groups) {
        if (group.type != C.TRACK_TYPE_VIDEO || !group.isSelected) continue
        for (i in 0 until group.length) {
            if (group.isTrackSelected(i)) return group.getTrackFormat(i)
        }
    }
    return null
}

internal data class Media3DecoderTelemetry(
    val videoDecoderName: String = "",
    val hardwareAccelerated: Boolean? = null,
    val droppedFrames: Long = 0L,
)

internal fun buildMedia3TelemetrySnapshot(
    format: Format?,
    audio: PlaybackAudioTrackInfo,
    decoder: Media3DecoderTelemetry,
    transport: PlaybackTransportTelemetry,
): PlaybackTelemetry {
    val codec = displayVideoCodec(format?.sampleMimeType, format?.codecs)
    val rawCodec = format?.codecs.orEmpty().ifBlank { format?.sampleMimeType.orEmpty() }
    val bitrate = (format?.bitrate?.takeIf { it > 0 } ?: format?.averageBitrate?.takeIf { it > 0 } ?: 0).toLong()
    val fps = format?.frameRate?.takeIf { it.isFinite() && it > 0f } ?: 0f
    return PlaybackTelemetry(
        video = PlaybackVideoTrackInfo(
            codec = codec,
            codecRaw = rawCodec,
            width = format?.width?.takeIf { it > 0 } ?: 0,
            height = format?.height?.takeIf { it > 0 } ?: 0,
            fps = fps,
            bitrateBps = bitrate,
            decoderName = decoder.videoDecoderName,
            hardwareAccelerated = decoder.hardwareAccelerated,
            dynamicRange = resolveMedia3DynamicRange(format),
            colorTransferName = describeColorTransfer(format?.colorInfo?.colorTransfer ?: Format.NO_VALUE),
            droppedFrames = decoder.droppedFrames,
        ),
        audio = audio,
        transport = transport,
    )
}

internal fun resolveMedia3DynamicRange(format: Format?): PlaybackDynamicRange {
    if (format == null) return PlaybackDynamicRange.Sdr
    val mime = format.sampleMimeType.orEmpty().lowercase()
    val codecs = format.codecs.orEmpty().lowercase()
    if (mime == MimeTypes.VIDEO_DOLBY_VISION || codecs.startsWith("dvh") || codecs.startsWith("dvhe") || codecs.contains("dolby")) {
        return PlaybackDynamicRange.DolbyVision
    }
    return when (format.colorInfo?.colorTransfer) {
        C.COLOR_TRANSFER_ST2084 -> PlaybackDynamicRange.Hdr10
        C.COLOR_TRANSFER_HLG -> PlaybackDynamicRange.Hlg
        else -> PlaybackDynamicRange.Sdr
    }
}

internal fun displayVideoCodec(mimeType: String?, codecs: String?): String {
    val mime = mimeType.orEmpty().lowercase()
    val raw = codecs.orEmpty().lowercase()
    return when {
        mime == MimeTypes.VIDEO_DOLBY_VISION || raw.startsWith("dvh") || raw.startsWith("dvhe") -> {
            if (raw.startsWith("dav1")) "DV (AV1)" else "DV (HEVC)"
        }
        mime == MimeTypes.VIDEO_AV1 || raw.startsWith("av01") -> "AV1"
        mime == MimeTypes.VIDEO_H265 || raw.startsWith("hev") || raw.startsWith("hvc") -> "HEVC"
        mime == MimeTypes.VIDEO_H264 || raw.startsWith("avc") -> "AVC"
        else -> raw.ifBlank { mime.removePrefix("video/") }.uppercase()
    }
}

internal fun inferHardwareAccelerated(decoderName: String): Boolean? {
    val lower = decoderName.trim().lowercase()
    if (lower.isEmpty()) return null
    if (lower.startsWith("c2.android.") || lower.startsWith("omx.google.") ||
        lower.contains("ffmpeg") || lower.contains("libdav1d") || lower.contains("sw")
    ) {
        return false
    }
    if (lower.startsWith("c2.") || lower.startsWith("omx.")) return true
    return null
}

private fun describeColorTransfer(colorTransfer: Int): String = when (colorTransfer) {
    C.COLOR_TRANSFER_ST2084 -> "PQ (ST2084)"
    C.COLOR_TRANSFER_HLG -> "HLG"
    C.COLOR_TRANSFER_SDR -> "SDR (709)"
    C.COLOR_TRANSFER_SRGB -> "sRGB"
    else -> ""
}

internal fun extractUrlHost(url: String?): String {
    val raw = url?.trim().orEmpty()
    if (raw.isEmpty()) return ""
    return runCatching { URI(raw).host.orEmpty() }.getOrDefault("")
}

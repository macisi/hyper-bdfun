@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.aritxonly.bdfun.infra.playback

import androidx.media3.common.C
import androidx.media3.common.ColorInfo
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import com.aritxonly.bdfun.core.application.PlaybackAudioTrackInfo
import com.aritxonly.bdfun.core.application.PlaybackDynamicRange
import com.aritxonly.bdfun.core.application.PlaybackTransportTelemetry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HyperVideoTelemetryTest {
    @Test
    fun detectsHdr10HlgDolbyVisionAndSdrFromFormat() {
        val hdr10 = Format.Builder()
            .setSampleMimeType(MimeTypes.VIDEO_H265)
            .setCodecs("hev1.2.4.L153.B0")
            .setColorInfo(ColorInfo.Builder().setColorTransfer(C.COLOR_TRANSFER_ST2084).build())
            .build()
        val hlg = Format.Builder()
            .setSampleMimeType(MimeTypes.VIDEO_AV1)
            .setCodecs("av01.0.09M.10")
            .setColorInfo(ColorInfo.Builder().setColorTransfer(C.COLOR_TRANSFER_HLG).build())
            .build()
        val dv = Format.Builder()
            .setSampleMimeType(MimeTypes.VIDEO_DOLBY_VISION)
            .setCodecs("dvh1.05.06")
            .build()
        val sdr = Format.Builder()
            .setSampleMimeType(MimeTypes.VIDEO_H264)
            .setCodecs("avc1.640028")
            .build()

        assertEquals(PlaybackDynamicRange.Hdr10, resolveMedia3DynamicRange(hdr10))
        assertEquals(PlaybackDynamicRange.Hlg, resolveMedia3DynamicRange(hlg))
        assertEquals(PlaybackDynamicRange.DolbyVision, resolveMedia3DynamicRange(dv))
        assertEquals(PlaybackDynamicRange.Sdr, resolveMedia3DynamicRange(sdr))
    }

    @Test
    fun mapsCodecsDecoderTypeAndHostCleanly() {
        assertEquals("AV1", displayVideoCodec(MimeTypes.VIDEO_AV1, "av01.0.08M.08"))
        assertEquals("HEVC", displayVideoCodec(MimeTypes.VIDEO_H265, "hvc1.1.6.L150.90"))
        assertEquals("AVC", displayVideoCodec(MimeTypes.VIDEO_H264, "avc1.640028"))
        assertEquals("DV (HEVC)", displayVideoCodec(MimeTypes.VIDEO_DOLBY_VISION, "dvh1.05.06"))

        assertTrue(inferHardwareAccelerated("c2.qti.hevc.decoder") == true)
        assertTrue(inferHardwareAccelerated("OMX.qcom.video.decoder.avc") == true)
        assertFalse(inferHardwareAccelerated("c2.android.av1.decoder") == true)
        assertFalse(inferHardwareAccelerated("OMX.google.h264.decoder") == true)
        assertNull(inferHardwareAccelerated(""))

        assertEquals("upos-sz-mirrorcos.bilivideo.com", extractUrlHost("https://upos-sz-mirrorcos.bilivideo.com/upgcxcode/123.m4s?a=1"))
        assertEquals("", extractUrlHost(null))
    }

    @Test
    fun buildsSnapshotWithVideoAndAudioMetrics() {
        val format = Format.Builder()
            .setSampleMimeType(MimeTypes.VIDEO_AV1)
            .setCodecs("av01.0.09M.10")
            .setWidth(3840)
            .setHeight(2160)
            .setFrameRate(60f)
            .setAverageBitrate(12_500_000)
            .setColorInfo(ColorInfo.Builder().setColorTransfer(C.COLOR_TRANSFER_ST2084).build())
            .build()

        val telemetry = buildMedia3TelemetrySnapshot(
            format = format,
            audio = PlaybackAudioTrackInfo(codec = "AAC", channelCount = 2, sampleRateHz = 48_000),
            decoder = Media3DecoderTelemetry(
                videoDecoderName = "c2.qti.av1.decoder",
                hardwareAccelerated = true,
                droppedFrames = 3L,
            ),
            transport = PlaybackTransportTelemetry(
                audioDecoderName = "c2.android.aac.decoder",
                bandwidthEstimateBps = 45_000_000L,
                transferredBytes = 8_388_608L,
                bufferedMs = 45_000L,
                positionMs = 15_000L,
                durationMs = 180_000L,
                playbackSpeed = 1.25f,
                activeUrlHost = "cdn.example.com",
            ),
        )

        assertEquals("AV1", telemetry.videoCodec)
        assertEquals(3840, telemetry.videoWidth)
        assertEquals(2160, telemetry.videoHeight)
        assertEquals(60f, telemetry.videoFps, 0.01f)
        assertEquals(12_500_000L, telemetry.videoBitrateBps)
        assertEquals(PlaybackDynamicRange.Hdr10, telemetry.dynamicRange)
        assertEquals("PQ (ST2084)", telemetry.colorTransferName)
        assertEquals(3L, telemetry.droppedFrames)
        assertEquals(45_000_000L, telemetry.bandwidthEstimateBps)
        assertEquals(1.25f, telemetry.playbackSpeed, 0.01f)
    }
}

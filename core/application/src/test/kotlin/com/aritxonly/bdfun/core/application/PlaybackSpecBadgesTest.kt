package com.aritxonly.bdfun.core.application

import com.aritxonly.bdfun.core.model.video.AudioStream
import com.aritxonly.bdfun.core.model.video.PlayInfo
import com.aritxonly.bdfun.core.model.video.PlayInfoAudioSpec
import com.aritxonly.bdfun.core.model.video.Quality
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaybackSpecBadgesTest {
    @Test
    fun buildsFullInfuseBadgeStripFromLiveTelemetry() {
        val telemetry = PlaybackTelemetry(
            video = PlaybackVideoTrackInfo(
                codec = "HEVC",
                codecRaw = "hev1.1.6.L153.B0",
                width = 3840,
                height = 2160,
                fps = 59.94f,
                dynamicRange = PlaybackDynamicRange.DolbyVision,
                hardwareAccelerated = true,
            ),
            audio = PlaybackAudioTrackInfo(
                badge = PlaybackAudioBadge.DolbyAtmos,
                codec = "E-AC-3 JOC",
                channelCount = 6,
                spatialActive = true,
            ),
        )

        val badges = buildInfuseSpecBadges(telemetry, quality = null, playInfo = null)
        assertEquals(
            listOf(
                VideoSpecBadge("4K", VideoSpecBadgeTone.Gold),
                VideoSpecBadge("60fps", VideoSpecBadgeTone.Accent),
                VideoSpecBadge("Dolby Vision", VideoSpecBadgeTone.Gold),
                VideoSpecBadge("HEVC", VideoSpecBadgeTone.Neutral),
                VideoSpecBadge("Dolby Atmos", VideoSpecBadgeTone.Gold),
                VideoSpecBadge("5.1", VideoSpecBadgeTone.Accent),
                VideoSpecBadge("空间音频", VideoSpecBadgeTone.Accent),
                VideoSpecBadge("硬件直通", VideoSpecBadgeTone.Neutral),
            ),
            badges,
        )
    }

    @Test
    fun fallsBackToStaticQualityAndPlayInfoBeforeTelemetryArrives() {
        val quality = Quality(
            id = 125,
            label = "HDR 真彩",
            width = 3840,
            height = 2160,
            frameRate = "60000/1001",
            codec = "av01.0.09M.10",
            videoUrl = "https://example.com/v.m4s",
        )
        val playInfo = PlayInfo(
            qualities = listOf(quality),
            audioUrl = "https://example.com/a.m4s",
            fallbackUrl = null,
            durationMs = 120_000L,
            acceptQuality = listOf(125),
            audioSpec = PlayInfoAudioSpec(
                flacAudio = AudioStream(id = 30251, url = "https://example.com/flac.m4s"),
            ),
        )

        val badges = buildInfuseSpecBadges(PlaybackTelemetry(), quality, playInfo)
        assertEquals(
            listOf(
                VideoSpecBadge("4K", VideoSpecBadgeTone.Gold),
                VideoSpecBadge("60fps", VideoSpecBadgeTone.Accent),
                VideoSpecBadge("HDR10", VideoSpecBadgeTone.Gold),
                VideoSpecBadge("AV1", VideoSpecBadgeTone.Neutral),
                VideoSpecBadge("Hi-Res", VideoSpecBadgeTone.Gold),
            ),
            badges,
        )
    }

    @Test
    fun clipboardFormatterIncludesIdentifiersAndTelemetry() {
        val text = formatStatsForNerdsClipboard(
            bvid = "BV1xx411c7mD",
            cid = 123456L,
            qualityLabel = "4K 超清",
            telemetry = PlaybackTelemetry(
                video = PlaybackVideoTrackInfo(
                    codec = "AV1",
                    width = 3840,
                    height = 2160,
                    fps = 60f,
                    decoderName = "c2.qti.av1.decoder",
                    hardwareAccelerated = true,
                    droppedFrames = 2L,
                ),
                transport = PlaybackTransportTelemetry(
                    bandwidthEstimateBps = 25_000_000L,
                    activeUrlHost = "upos-sz-mirrorcos.bilivideo.com",
                ),
            ),
        )
        assertTrue(text.contains("BV1xx411c7mD / cid=123456 (4K 超清)"))
        assertTrue(text.contains("3840x2160 @ 60.00 fps"))
        assertTrue(text.contains("c2.qti.av1.decoder (HW) | Dropped: 2"))
        assertTrue(text.contains("upos-sz-mirrorcos.bilivideo.com"))
    }
}

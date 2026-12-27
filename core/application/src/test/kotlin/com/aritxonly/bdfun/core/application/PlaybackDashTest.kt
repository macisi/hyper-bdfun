package com.aritxonly.bdfun.core.application

import com.aritxonly.bdfun.core.model.video.AudioStream
import com.aritxonly.bdfun.core.model.video.PlayInfo
import com.aritxonly.bdfun.core.model.video.Quality
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaybackDashTest {
    private fun quality(id: Int, height: Int = 720, bandwidth: Long = 1_000_000L, url: String = "https://cdn/$id.m4s") =
        Quality(
            id = id, label = "$id", width = height * 16 / 9, height = height,
            frameRate = "30", codec = "avc1.640028", videoUrl = url,
            bandwidth = bandwidth, initRange = "0-999", indexRange = "1000-1999",
        )

    private fun playInfo(
        qualities: List<Quality> = listOf(quality(80, 1080), quality(64, 720)),
        audioInit: String? = "0-836",
    ) = PlayInfo(
        qualities = qualities,
        audioUrl = "https://cdn/audio.m4s?x=1&y=2",
        fallbackUrl = null,
        durationMs = 120_500L,
        acceptQuality = listOf(80, 64),
        audioSpec = com.aritxonly.bdfun.core.model.video.PlayInfoAudioSpec(
            bandwidth = 118_299L,
            codec = "mp4a.40.2",
            initRange = audioInit,
            indexRange = "837-1116",
        ),
    )

    @Test fun adaptiveRequiresCompleteByteRangesOnVideoAndAudio() {
        assertTrue(dashAdaptiveAvailable(playInfo()))
        assertFalse(dashAdaptiveAvailable(playInfo(audioInit = null)))
        assertFalse(dashAdaptiveAvailable(playInfo(qualities = listOf(quality(80), quality(64).copy(indexRange = null)))))
        assertFalse(dashAdaptiveAvailable(playInfo(qualities = listOf(quality(80)))))
        assertFalse(dashAdaptiveAvailable(playInfo().copy(durationMs = 0L)))
    }

    @Test fun manifestCarriesEveryQualityAndEscapesUrls() {
        val dash = buildPlaybackDashSource(playInfo(), qualityId = 64)
        assertNotNull(dash)
        val manifest = dash!!.manifest
        assertTrue(manifest.contains("<Representation id=\"80\" bandwidth=\"1000000\""))
        assertTrue(manifest.contains("<Representation id=\"64\" bandwidth=\"1000000\""))
        assertTrue(manifest.contains("<Initialization range=\"0-999\"/>"))
        assertTrue(manifest.contains("indexRange=\"1000-1999\""))
        assertTrue(manifest.contains("mediaPresentationDuration=\"PT120.500S\""))
        assertTrue(manifest.contains("<AdaptationSet contentType=\"audio\""))
        // URL 里的 & 必须转义，否则 MPD 解析失败。
        assertTrue(manifest.contains("https://cdn/audio.m4s?x=1&amp;y=2"))
        assertEquals(64, dash.videoQualityId)
        assertEquals(listOf(80, 64), dash.videoTracks.map { it.id })
        assertFalse(manifest.contains("segmentAlignment="))
        assertFalse(manifest.contains("startWithSAP="))
        assertEquals(
            PlaybackDashTrackResource("https://cdn/64.m4s", 1_000, 1_999, 2_000),
            dash.videoTracks.last().resource,
        )
    }

    @Test fun rejectsOverlappingAndOverflowingRangesForVerification() {
        val overlapping = quality(80).copy(indexRange = "800-1999")
        val overflow = quality(64).copy(indexRange = "1000-${Long.MAX_VALUE}")
        val dash = buildPlaybackDashSource(playInfo(qualities = listOf(overlapping, overflow)), qualityId = 64)!!
        assertTrue(dash.videoTracks.all { it.resource == null })
        assertTrue(dash.manifest.contains("<Representation id=\"64\""))
    }

    @Test fun preloadManifestUsesOnlyStartupVideoAndPreservesAudioRanges() {
        val info = playInfo()
        val preload = buildPlaybackPreloadDashSource(info, info.qualities.last(), audioOnly = false)!!

        assertEquals(64, preload.videoQualityId)
        assertEquals(listOf(64), preload.videoTracks.map { it.id })
        assertFalse(preload.manifest.contains("<Representation id=\"80\""))
        assertTrue(preload.manifest.contains("<BaseURL>https://cdn/64.m4s</BaseURL>"))
        assertTrue(preload.manifest.contains("indexRange=\"1000-1999\""))
        val foreground = buildPlaybackDashSource(info, qualityId = 64)!!
        assertEquals(
            foreground.manifest.substringAfter("<AdaptationSet contentType=\"audio\""),
            preload.manifest.substringAfter("<AdaptationSet contentType=\"audio\""),
        )
    }

    @Test fun preloadDashAcceptsValidStartupTrackAndExcludesVideoForListenMode() {
        val startup = quality(64)
        val incomplete = playInfo(qualities = listOf(quality(80).copy(indexRange = null), startup))
        assertNull(buildPlaybackDashSource(incomplete, qualityId = 64))
        assertNotNull(buildPlaybackPreloadDashSource(incomplete, startup, audioOnly = false))
        assertNull(buildPlaybackPreloadDashSource(incomplete, incomplete.qualities.first(), audioOnly = false))
        val audio = buildPlaybackPreloadDashSource(incomplete, startup, audioOnly = true)!!
        assertTrue(audio.audioOnly)
        assertFalse(audio.manifest.contains("contentType=\"video\""))
    }

    @Test fun unknownQualityOrDecimalFrameRateIsHandledWithoutBreakingTheManifest() {
        assertNull(buildPlaybackDashSource(playInfo(), qualityId = 32))
        // 小数帧率不能原样写成非法浮点数，应转为 DASH 规范支持的 num/den 有理数供 Media3 读取。
        val dash = buildPlaybackDashSource(
            playInfo(qualities = listOf(quality(80).copy(frameRate = "23.986"), quality(64))),
            qualityId = 80,
        )!!
        assertFalse(dash.manifest.contains("frameRate=\"23.986\""))
        assertTrue(dash.manifest.contains("frameRate=\"23986/1000\""))
        assertTrue(dash.manifest.contains("<Representation id=\"64\""))
    }

    @Test fun manifestAppendsSeparateDolbyAndFlacAudioAdaptationSets() {
        val base = playInfo()
        val info = base.copy(
            audioSpec = base.audioSpec.copy(
                dolbyAudio = AudioStream(
                    id = 30250,
                    url = "https://cdn/dolby.m4s?a=1&b=2",
                    bandwidth = 448_000L,
                    codec = "ec-3",
                    initRange = "0-500",
                    indexRange = "501-900",
                ),
                flacAudio = AudioStream(
                    id = 30251,
                    url = "https://cdn/flac.m4s",
                    bandwidth = 1_500_000L,
                    codec = "fLaC",
                    initRange = "0-600",
                    indexRange = "601-1000",
                ),
            ),
        )
        val manifest = buildPlaybackDashSource(info, qualityId = 80)!!.manifest
        assertTrue(manifest.contains("<Representation id=\"dolby-30250\" bandwidth=\"448000\" codecs=\"ec-3\">"))
        assertTrue(manifest.contains("tag:dolby.com,2018:dash:EC3_ExtensionType:2018"))
        assertTrue(manifest.contains("https://cdn/dolby.m4s?a=1&amp;b=2"))
        assertTrue(manifest.contains("<Representation id=\"flac-30251\" bandwidth=\"1500000\" codecs=\"fLaC\">"))
        val flacRepresentation = manifest.substringAfter("id=\"flac-30251\"").substringBefore("</Representation>")
        assertTrue(flacRepresentation.contains("<BaseURL>https://cdn/flac.m4s</BaseURL>"))
        assertTrue(flacRepresentation.contains("<SegmentBase indexRange=\"601-1000\">"))
        assertTrue(flacRepresentation.contains("<Initialization range=\"0-600\"/>"))
    }

    @Test fun audioOnlyManifestOmitsAllVideoAdaptationSetsEvenWithSingleQuality() {
        val singleQuality = playInfo(qualities = listOf(quality(64, 720)))
        assertFalse(dashAdaptiveAvailable(singleQuality))
        assertTrue(dashAudioOnlyAvailable(singleQuality))
        val dash = buildPlaybackDashSource(singleQuality, qualityId = 0, audioOnly = true)
        assertNotNull(dash)
        assertTrue(dash!!.audioOnly)
        assertTrue(dash.videoTracks.isEmpty())
        assertFalse(dash.manifest.contains("contentType=\"video\""))
        assertTrue(dash.manifest.contains("<AdaptationSet contentType=\"audio\""))
        assertTrue(dash.manifest.contains("https://cdn/audio.m4s?x=1&amp;y=2"))
    }
}

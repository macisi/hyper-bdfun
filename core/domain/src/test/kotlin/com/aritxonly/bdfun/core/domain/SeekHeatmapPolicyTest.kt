package com.aritxonly.bdfun.core.domain

import com.aritxonly.bdfun.core.model.video.AudioStream
import com.aritxonly.bdfun.core.model.video.DanmakuItem
import com.aritxonly.bdfun.core.model.video.PlayInfo
import com.aritxonly.bdfun.core.model.video.PlayInfoAudioSpec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SeekHeatmapPolicyTest {
    private fun dm(id: Long, timeMs: Long, likeCount: Long = 0L) = DanmakuItem(
        timeMs = timeMs,
        mode = 1,
        color = 0xFFFFFF,
        size = 25f,
        text = "danmaku-$id",
        id = id,
        likeCount = likeCount,
    )

    @Test
    fun buildDanmakuHeatmapReturnsEmptyOnInvalidOrSparseInputs() {
        assertEquals(emptyList<Float>(), buildDanmakuHeatmap(emptyList(), durationMs = 60_000L))
        assertEquals(emptyList<Float>(), buildDanmakuHeatmap(List(20) { dm(it.toLong(), it * 1000L) }, durationMs = 0L))

        val sparse = List(11) { dm(it.toLong(), it * 2000L) }
        assertEquals(emptyList<Float>(), buildDanmakuHeatmap(sparse, durationMs = 60_000L))

        val outOfRange = List(10) { dm(it.toLong(), it * 2000L) } +
            listOf(dm(99L, -500L), dm(100L, 65_000L))
        assertEquals(emptyList<Float>(), buildDanmakuHeatmap(outOfRange, durationMs = 60_000L))
    }

    @Test
    fun buildDanmakuHeatmapNormalizesAndUsesUnweightedDensity() {
        // 桶 2（20%..30%）与桶 7（70%..80%）拥有完全相同的弹幕数量，但桶 2 点赞极高；验证不加权重。
        val items = buildList {
            repeat(8) { idx -> add(dm(idx.toLong(), 25_000L, likeCount = 5_000L)) }
            repeat(8) { idx -> add(dm(100L + idx, 75_000L, likeCount = 0L)) }
        }
        val heatmap = buildDanmakuHeatmap(items, durationMs = 100_000L, bucketCount = 10, minDanmakuCount = 12)
        assertEquals(10, heatmap.size)
        assertTrue(heatmap.all { it in 0f..1f })
        assertEquals(1f, heatmap[2], 0.001f)
        assertEquals(1f, heatmap[7], 0.001f)
        assertEquals(heatmap[2], heatmap[7], 0.0001f)
        assertTrue(heatmap[1] > 0f && heatmap[1] < heatmap[2])
        assertEquals(0f, heatmap[5], 0.0001f)
    }

    @Test
    fun snapPlaybackSpeedClampsAndSnapsWithoutFloatDrift() {
        assertEquals(0.25f, snapPlaybackSpeed(0.1f), 0.0001f)
        assertEquals(3.0f, snapPlaybackSpeed(5.0f), 0.0001f)
        assertEquals(1.15f, snapPlaybackSpeed(1.13f), 0.0001f)
        assertEquals(1.10f, snapPlaybackSpeed(1.12f), 0.0001f)
        assertEquals(1.0f, snapPlaybackSpeed(Float.NaN), 0.0001f)
    }

    @Test
    fun choosePreferredAudioStreamAndAvailablePreferencesRespectSelection() {
        val standard = AudioStream(id = 30280, url = "https://example.test/aac.m4s", codec = "mp4a.40.2")
        val dolby = AudioStream(id = 30250, url = "https://example.test/dolby.m4s", codec = "ec-3")
        val flac = AudioStream(id = 30251, url = "https://example.test/flac.m4s", codec = "fLaC")

        assertEquals(dolby, choosePreferredAudioStream(standard, dolby, flac, supportsDolbyDecoder = true, PlaybackAudioPreference.Auto))
        assertEquals(flac, choosePreferredAudioStream(standard, dolby, flac, supportsDolbyDecoder = false, PlaybackAudioPreference.Auto))
        assertEquals(standard, choosePreferredAudioStream(standard, dolby, flac, supportsDolbyDecoder = true, PlaybackAudioPreference.Standard))
        assertEquals(flac, choosePreferredAudioStream(standard, dolby, flac, supportsDolbyDecoder = true, PlaybackAudioPreference.HiRes))
        assertEquals(standard, choosePreferredAudioStream(standard, dolby, flac, supportsDolbyDecoder = false, PlaybackAudioPreference.Dolby))

        val multiTrackInfo = PlayInfo(
            qualities = emptyList(),
            audioUrl = standard.url,
            fallbackUrl = null,
            durationMs = 60_000L,
            acceptQuality = emptyList(),
            audioSpec = PlayInfoAudioSpec(dolbyAudio = dolby, flacAudio = flac),
        )
        assertEquals(
            listOf(
                PlaybackAudioPreference.Auto,
                PlaybackAudioPreference.Dolby,
                PlaybackAudioPreference.HiRes,
                PlaybackAudioPreference.Standard,
            ),
            availableAudioPreferences(multiTrackInfo, supportsDolbyDecoder = true),
        )
        assertEquals(
            listOf(PlaybackAudioPreference.Auto, PlaybackAudioPreference.HiRes, PlaybackAudioPreference.Standard),
            availableAudioPreferences(multiTrackInfo, supportsDolbyDecoder = false),
        )
        val singleTrack = PlayInfo(
            qualities = emptyList(),
            audioUrl = standard.url,
            fallbackUrl = null,
            durationMs = 60_000L,
            acceptQuality = emptyList(),
        )
        assertEquals(emptyList<PlaybackAudioPreference>(), availableAudioPreferences(singleTrack, supportsDolbyDecoder = true))
    }
}

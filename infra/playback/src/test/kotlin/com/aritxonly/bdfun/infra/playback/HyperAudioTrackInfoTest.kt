@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.aritxonly.bdfun.infra.playback

import androidx.media3.common.Format
import androidx.media3.common.Tracks
import com.aritxonly.bdfun.core.application.PlaybackAudioBadge
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HyperAudioTrackInfoTest {
    @Test fun recognizesDolbyAtmosAndFormatsSummary() {
        val format = Format.Builder()
            .setSampleMimeType("audio/eac3-joc")
            .setCodecs("ec-3")
            .setSampleRate(48_000)
            .setChannelCount(6)
            .setAverageBitrate(448_000)
            .build()
        val info = resolveMedia3AudioTrackInfo(format, Tracks.EMPTY, spatialActive = true)
        assertEquals(PlaybackAudioBadge.DolbyAtmos, info.badge)
        assertEquals("Dolby Atmos", info.shortBadgeText)
        assertEquals("E-AC-3 JOC", info.codec)
        val summary = info.summaryText()
        assertTrue(summary.contains("杜比全景声"))
        assertTrue(summary.contains("48kHz"))
        assertTrue(summary.contains("5.1"))
        assertTrue(summary.contains("448kbps"))
        assertTrue(summary.contains("空间音频"))
    }

    @Test fun recognizesHiResFlacAndFormatsHighSampleRate() {
        val format = Format.Builder()
            .setSampleMimeType("audio/flac")
            .setCodecs("fLaC")
            .setSampleRate(96_000)
            .setChannelCount(2)
            .setAverageBitrate(1_536_000)
            .build()
        val info = resolveMedia3AudioTrackInfo(format, Tracks.EMPTY, spatialActive = false)
        assertEquals(PlaybackAudioBadge.HiResFlac, info.badge)
        assertEquals("Hi-Res", info.shortBadgeText)
        assertEquals("FLAC", info.codec)
        val summary = info.summaryText()
        assertTrue(summary.contains("Hi-Res 无损"))
        assertTrue(summary.contains("96kHz"))
        assertTrue(summary.contains("2.0"))
        assertTrue(summary.contains("1536kbps"))
    }

    @Test fun standardAacReturnsNullShortBadge() {
        val format = Format.Builder()
            .setSampleMimeType("audio/mp4a-latm")
            .setCodecs("mp4a.40.2")
            .setSampleRate(44_100)
            .setChannelCount(2)
            .setAverageBitrate(128_000)
            .build()
        val info = resolveMedia3AudioTrackInfo(format, Tracks.EMPTY, spatialActive = false)
        assertEquals(PlaybackAudioBadge.Standard, info.badge)
        assertNull(info.shortBadgeText)
        assertEquals("AAC · 44.1kHz · 2.0 · 128kbps", info.summaryText())
    }
}

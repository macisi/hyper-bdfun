package com.aritxonly.bdfun.core.domain

import com.aritxonly.bdfun.core.model.video.SubtitleTrack
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RewindSubtitlePolicyTest {
    @Test
    fun ignoresForwardSeekAndTinyOrLargeRewinds() {
        assertNull(computeRewindSubtitleWindow(fromPositionMs = 20_000L, toPositionMs = 25_000L))
        assertNull(computeRewindSubtitleWindow(fromPositionMs = 20_000L, toPositionMs = 18_500L))
        assertNull(computeRewindSubtitleWindow(fromPositionMs = 60_000L, toPositionMs = 25_000L))
    }

    @Test
    fun shortRewindEnforcesMinimumTenSecondHoldFromTarget() {
        val window = computeRewindSubtitleWindow(fromPositionMs = 20_000L, toPositionMs = 15_000L)
        requireNotNull(window)
        assertEquals(15_000L, window.startPositionMs)
        assertEquals(25_000L, window.endPositionMs)
        assertTrue(window.isActiveAt(15_000L))
        assertTrue(window.isActiveAt(25_000L))
        assertFalse(window.isActiveAt(14_999L))
        assertFalse(window.isActiveAt(25_001L))
    }

    @Test
    fun mediumRewindCoversOriginalPositionUpToThirtySeconds() {
        val window = computeRewindSubtitleWindow(fromPositionMs = 42_000L, toPositionMs = 20_000L)
        requireNotNull(window)
        assertEquals(20_000L, window.startPositionMs)
        assertEquals(42_000L, window.endPositionMs)

        val boundary = computeRewindSubtitleWindow(fromPositionMs = 40_000L, toPositionMs = 10_000L)
        requireNotNull(boundary)
        assertEquals(10_000L, boundary.startPositionMs)
        assertEquals(40_000L, boundary.endPositionMs)
    }

    @Test
    fun clampsNegativeTargetToZero() {
        val window = computeRewindSubtitleWindow(fromPositionMs = 4_000L, toPositionMs = -500L)
        requireNotNull(window)
        assertEquals(0L, window.startPositionMs)
        assertEquals(10_000L, window.endPositionMs)
    }

    @Test
    fun prefersNonAiChineseSubtitleBeforeAiAndForeignTracks() {
        val aiZh = SubtitleTrack(id = "ai-zh", label = "中文（自动生成）", url = "u1", isAi = true)
        val en = SubtitleTrack(id = "en-US", label = "English", url = "u2", isAi = false)
        val zh = SubtitleTrack(id = "zh-CN", label = "中文（中国）", url = "u3", isAi = false)

        assertEquals(zh, pickPreferredRewindSubtitleTrack(listOf(aiZh, en, zh)))
        assertEquals(en, pickPreferredRewindSubtitleTrack(listOf(aiZh, en)))
        assertEquals(aiZh, pickPreferredRewindSubtitleTrack(listOf(aiZh)))
        assertNull(pickPreferredRewindSubtitleTrack(emptyList()))
    }
}

package com.aritxonly.bdfun.core.domain

import com.aritxonly.bdfun.core.model.video.SponsorSegment
import com.aritxonly.bdfun.core.model.video.VideoChapter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HapticWaveformPolicyTest {
    @Test fun lightTapsUseShortLowTick() {
        for (cue in listOf(HapticCue.TAP_LIGHT, HapticCue.TAB_SWITCH, HapticCue.SEARCH_INPUT)) {
            val steps = HapticWaveformPolicy.stepsFor(cue)
            assertEquals(1, steps.size)
            assertEquals(HapticPrimitive.LOW_TICK, steps.single().primitive)
            assertTrue(steps.single().scale in 0.2f..0.45f)
        }
    }

    @Test fun socialAndRefreshCuesHaveDistinctWaveforms() {
        val like = HapticWaveformPolicy.stepsFor(HapticCue.LIKE)
        val coin = HapticWaveformPolicy.stepsFor(HapticCue.COIN)
        val fav = HapticWaveformPolicy.stepsFor(HapticCue.FAVORITE)
        val refresh = HapticWaveformPolicy.stepsFor(HapticCue.PULL_REFRESH_THRESHOLD)
        assertEquals(listOf(HapticPrimitive.CLICK, HapticPrimitive.LOW_TICK), like.map { it.primitive })
        assertEquals(listOf(HapticPrimitive.QUICK_RISE, HapticPrimitive.CLICK), coin.map { it.primitive })
        assertEquals(listOf(HapticPrimitive.TICK, HapticPrimitive.THUD), fav.map { it.primitive })
        assertEquals(listOf(HapticPrimitive.LOW_TICK, HapticPrimitive.CLICK), refresh.map { it.primitive })
    }

    @Test fun tripleActionChargeAcceleratesAndCompletesWithCombo() {
        val i0 = HapticWaveformPolicy.tripleChargeIntervalMs(50f)
        val i1 = HapticWaveformPolicy.tripleChargeIntervalMs(350f)
        val i2 = HapticWaveformPolicy.tripleChargeIntervalMs(700f)
        val i3 = HapticWaveformPolicy.tripleChargeIntervalMs(1100f)
        assertTrue(i0 > i1 && i1 > i2 && i2 > i3)

        val complete = HapticWaveformPolicy.stepsFor(HapticCue.TRIPLE_COMPLETE)
        assertEquals(
            listOf(HapticPrimitive.QUICK_RISE, HapticPrimitive.CLICK, HapticPrimitive.THUD),
            complete.map { it.primitive },
        )
        assertEquals(1.0f, complete.last().scale, 0.001f)
    }

    @Test fun seekBoundaryTickDetectsChapterAndSponsorWithDebounce() {
        val tracker = SeekBoundaryTickTracker(debounceMs = 65L)
        val chapters = listOf(VideoChapter("Intro", 0L, 15_000L, null), VideoChapter("Main", 15_000L, 60_000L, null))
        val sponsors = listOf(SponsorSegment(30_000L, 42_000L, "sponsor", "skip", "u1"))

        assertFalse(tracker.onScrub(5_000L, 8_000L, chapters, sponsors, nowMs = 100L))
        // 跨越 15_000ms 章节节点
        assertTrue(tracker.onScrub(14_200L, 15_300L, chapters, sponsors, nowMs = 200L))
        // 防抖窗口内（< 65ms）即使快速扫过另一边界也不重复触发
        assertFalse(tracker.onScrub(29_500L, 30_400L, chapters, sponsors, nowMs = 230L))
        // 防抖窗口外（>= 65ms）反向划过 SponsorBlock 结束边界再次触发
        assertTrue(tracker.onScrub(42_500L, 41_800L, chapters, sponsors, nowMs = 310L))
        // reset 后可重新触发
        tracker.reset()
        assertTrue(tracker.onScrub(29_000L, 30_000L, chapters, sponsors, nowMs = 320L))
    }
}

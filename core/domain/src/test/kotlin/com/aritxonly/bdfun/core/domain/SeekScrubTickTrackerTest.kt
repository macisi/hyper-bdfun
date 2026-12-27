package com.aritxonly.bdfun.core.domain

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SeekScrubTickTrackerTest {
    @Test fun ticksEveryProgressStep() {
        val tracker = SeekScrubTickTracker(stepRatio = 0.01f, minIntervalMs = 45L)
        tracker.start(0L)
        assertFalse(tracker.onScrub(500L, 100_000L, nowMs = 100L))
        assertTrue(tracker.onScrub(1_000L, 100_000L, nowMs = 200L))
        assertFalse(tracker.onScrub(1_900L, 100_000L, nowMs = 250L))
        assertTrue(tracker.onScrub(2_000L, 100_000L, nowMs = 300L))
        assertTrue(tracker.onScrub(3_000L, 100_000L, nowMs = 350L))
    }

    @Test fun debounceKeepsAccumulatedTravel() {
        val tracker = SeekScrubTickTracker(stepRatio = 0.01f, minIntervalMs = 45L)
        tracker.start(0L)
        assertTrue(tracker.onScrub(1_000L, 100_000L, nowMs = 100L))
        assertFalse(tracker.onScrub(2_000L, 100_000L, nowMs = 120L))
        assertFalse(tracker.onScrub(3_000L, 100_000L, nowMs = 140L))
        assertTrue(tracker.onScrub(3_000L, 100_000L, nowMs = 150L))
        assertFalse(tracker.onScrub(3_500L, 100_000L, nowMs = 200L))
        assertTrue(tracker.onScrub(4_000L, 100_000L, nowMs = 200L))
    }

    @Test fun reverseDirectionTicksAfterFullStep() {
        val tracker = SeekScrubTickTracker(stepRatio = 0.01f, minIntervalMs = 45L)
        tracker.start(10_000L)
        assertTrue(tracker.onScrub(9_000L, 100_000L, nowMs = 200L))
        assertFalse(tracker.onScrub(9_500L, 100_000L, nowMs = 250L))
        assertTrue(tracker.onScrub(8_000L, 100_000L, nowMs = 300L))
    }

    @Test fun jitterAroundStepDoesNotRetrigger() {
        val tracker = SeekScrubTickTracker(stepRatio = 0.01f, minIntervalMs = 45L)
        tracker.start(5_000L)
        assertFalse(tracker.onScrub(5_900L, 100_000L, nowMs = 100L))
        assertFalse(tracker.onScrub(5_000L, 100_000L, nowMs = 150L))
        assertFalse(tracker.onScrub(5_999L, 100_000L, nowMs = 200L))
        assertTrue(tracker.onScrub(6_000L, 100_000L, nowMs = 250L))
    }

    @Test fun resetAndInvalidDurationNeverTick() {
        val tracker = SeekScrubTickTracker(stepRatio = 0.01f, minIntervalMs = 45L)
        assertFalse(tracker.onScrub(1_000L, 0L, nowMs = 100L))
        assertFalse(tracker.onScrub(1_000L, 100_000L, nowMs = 100L))
        assertFalse(tracker.onScrub(1_500L, 100_000L, nowMs = 150L))
        tracker.start(1_000L)
        tracker.reset()
        assertFalse(tracker.onScrub(2_000L, 100_000L, nowMs = 200L))
        assertFalse(tracker.onScrub(2_999L, 100_000L, nowMs = 250L))
        assertTrue(tracker.onScrub(3_000L, 100_000L, nowMs = 300L))
    }

    @Test fun suppressHoldsRegularTicksAfterBoundaryConfirmation() {
        val tracker = SeekScrubTickTracker(stepRatio = 0.01f, minIntervalMs = 45L)
        tracker.start(0L)
        tracker.suppress(1_000L, nowMs = 100L, holdMs = 80L)
        assertFalse(tracker.onScrub(2_500L, 100_000L, nowMs = 179L))
        assertTrue(tracker.onScrub(2_500L, 100_000L, nowMs = 180L))
    }
}

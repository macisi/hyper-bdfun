package com.aritxonly.bdfun.core.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SurfaceJankTrackerTest {
    @Test
    fun startsEmptyAndAccumulatesJankBatchesSafely() {
        val tracker = SurfaceJankTracker()
        val initial = tracker.snapshot()
        assertFalse(initial.hasSamples)
        assertEquals(0L, initial.totalJankFrames)

        tracker.recordBatch(totalFrames = 60, appJankFrames = 1, composerJankFrames = 2, otherJankFrames = 0)
        tracker.recordBatch(totalFrames = 60, appJankFrames = 0, composerJankFrames = 1, otherJankFrames = 3)
        tracker.recordBatch(totalFrames = -5, appJankFrames = -1, composerJankFrames = -2, otherJankFrames = -3)

        val snap = tracker.snapshot()
        assertTrue(snap.hasSamples)
        assertEquals(120L, snap.totalFrames)
        assertEquals(1L, snap.appJankFrames)
        assertEquals(3L, snap.composerJankFrames)
        assertEquals(3L, snap.otherJankFrames)
        assertEquals(7L, snap.totalJankFrames)

        tracker.reset()
        val cleared = tracker.snapshot()
        assertFalse(cleared.hasSamples)
        assertEquals(0L, cleared.totalFrames)
        assertEquals(0L, cleared.totalJankFrames)
    }
}

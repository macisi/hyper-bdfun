package com.aritxonly.bdfun.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CommentExpansionMotionTest {
    @Test fun orderedAndBoundedAcrossBothDirections() {
        for (distance in 1..8) {
            for (frame in 0..100) {
                val t = frame / 100f
                val opening = commentGapDelta(t, distance, true)
                assertTrue(opening in -1f..0f)
                assertEquals(-opening, commentGapDelta(t, distance, false), 0.0001f)
            }
            assertEquals(0f, commentGapDelta(0f, distance, true), 0f)
            assertEquals(0f, commentGapDelta(1f, distance, false), 0f)
        }
        assertTrue(commentGapDelta(.14f, 1, true) < commentGapDelta(.14f, 2, true))
        assertEquals(0f, commentGapDelta(.14f, 4, true), 0f)
        assertEquals(0f, commentGapDelta(.7f, 9, true), 0f)
    }

    @Test fun reversalKeepsCurrentSpacingAndSettles() {
        val wave = CommentWave()
        wave.update(true, .4f)
        val offsets = (1..8).map(wave::offset)
        wave.update(false, .4f)
        assertEquals(offsets, (1..8).map(wave::offset))
        wave.update(false, 0f)
        for (distance in 1..8) assertEquals(0f, wave.offset(distance), 0f)
    }
}

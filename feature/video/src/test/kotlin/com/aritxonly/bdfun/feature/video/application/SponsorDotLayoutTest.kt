package com.aritxonly.bdfun.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SponsorDotLayoutTest {
    @Test fun edgesAndInteriorHaveEqualClearance() {
        for (span in listOf(0.2f, 3f, 10f, 24.3f, 101f, 1275.5f)) {
            val dots = SponsorDotLayout(span, 3.5f)
            val gap = dots.center(0) - dots.radius
            assertTrue(gap > 0 && dots.radius in 0f..1.75f)
            for (index in 1 until dots.count) {
                assertEquals(gap, dots.center(index) - dots.center(index - 1) - 2 * dots.radius, 0.001f)
            }
            assertEquals(gap, span - dots.center(dots.count - 1) - dots.radius, 0.001f)
        }
    }
}

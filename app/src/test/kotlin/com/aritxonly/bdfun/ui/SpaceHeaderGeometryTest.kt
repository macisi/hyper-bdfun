package com.aritxonly.bdfun.ui

import org.junit.Assert.*
import org.junit.Test

class SpaceHeaderGeometryTest {
    @Test fun freshCompactLayoutDoesNotReuseWideTabPosition() {
        assertFalse(spaceTabOffset(0, null, 80f).isFinite())
        assertEquals(600f, spaceTabOffset(0, 600, 80f), 0f)
    }
    @Test fun markerStopsAtHeaderAndRemainsPinnedWhenScrolledOffscreen() {
        assertEquals(80f, spaceTabOffset(0, 75, 80f), 0f)
        assertEquals(80f, spaceTabOffset(2, null, 80f), 0f)
        // Recomputed density/status-bar inset is authoritative after rotation.
        assertEquals(112f, spaceTabOffset(2, null, 112f), 0f)
    }

    @Test fun compactMaxCollapseRetainsTopChromeAndTabs() {
        assertEquals(800f, spaceCompactMaxCollapsePx(1200, 260f, 140), 0f)
        assertEquals(0f, spaceCompactMaxCollapsePx(0, 260f, 140), 0f)
        assertEquals(1200f, spaceCompactMaxCollapsePx(1200, 260f, 0), 0f)
        assertEquals(0f, spaceCompactMaxCollapsePx(300, 260f, 140), 0f)
    }
}

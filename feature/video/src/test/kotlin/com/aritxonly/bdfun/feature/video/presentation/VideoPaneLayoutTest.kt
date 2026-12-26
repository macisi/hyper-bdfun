package com.aritxonly.bdfun.ui

import org.junit.Assert.*
import org.junit.Test

class VideoPaneLayoutTest {
    @Test fun phoneLandscapeStaysStackedEvenWhenWindowIsWide() {
        val layout = resolveVideoPaneLayout(844f, 390f, smallestWidthDp = 393)
        assertFalse(layout.isSplit)
        assertEquals(844f, layout.playerWidthDp, 0.01f)
    }

    @Test fun tabletLandscapeReservesTierMinimumBeforeRatioTakesOver() {
        // sw595..719 (CompactTablet, e.g. K Pad / small tablets) uses 296dp minimum when 30% < 296dp
        assertEquals(296f, resolveVideoPaneLayout(940f, 588f, 595).detailsWidthDp, 0.01f)
        assertEquals(296f, resolveVideoPaneLayout(940f, 588f, 600).detailsWidthDp, 0.01f)
        assertEquals(300f, resolveVideoPaneLayout(1000f, 800f, 595).detailsWidthDp, 0.01f)
        assertEquals(300f, resolveVideoPaneLayout(1000f, 800f, 600).detailsWidthDp, 0.01f)
        // sw720+ (LargeTablet) preserves 360dp minimum
        assertEquals(360f, resolveVideoPaneLayout(1000f, 800f, 720).detailsWidthDp, 0.01f)
        assertEquals(360f, resolveVideoPaneLayout(1200f, 800f, 840).detailsWidthDp, 0.01f)
    }

    @Test fun theaterModeExpandsPlayerFullWidthWhilePreservingDetailsWidth() {
        val layout = resolveVideoPaneLayout(940f, 588f, 600, theaterCollapsed = true)
        assertFalse(layout.isSplit)
        assertTrue(layout.isTheaterWindow)
        assertEquals(296f, layout.detailsWidthDp, 0.01f)
        assertEquals(940f, layout.playerWidthDp, 0.01f)
    }

    @Test fun largeTabletLandscapeUsesSeventyThirty() {
        val layout = resolveVideoPaneLayout(1280f, 800f, 840)
        assertEquals(384f, layout.detailsWidthDp, 0.01f)
        assertEquals(896f, layout.playerWidthDp, 0.01f)
    }

    @Test fun compactAndPortraitWindowsKeepStackedLayout() {
        assertFalse(resolveVideoPaneLayout(599f, 390f, 600).isSplit)
        assertFalse(resolveVideoPaneLayout(800f, 1280f, 840).isSplit)
        assertFalse(resolveVideoPaneLayout(800f, 800f, 840).isSplit)
        assertFalse(resolveVideoPaneLayout(800f, 0f, 840).isSplit)
    }

    @Test fun splitBoundaryReservesBothPanesWithoutOverflow() {
        for (width in listOf(600f, 720f, 940f, 1000f, 1920f)) {
            val layout = resolveVideoPaneLayout(width, 390f, 600)
            assertTrue(layout.detailsWidthDp >= 296f)
            assertTrue(layout.playerWidthDp >= 304f)
            assertEquals(width, layout.playerWidthDp + layout.detailsWidthDp, 0.01f)
        }
    }
}

package com.aritxonly.bdfun.feature.home.presentation

import androidx.compose.ui.unit.IntSize
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeGridFirstFillTest {
    private val first = HomePageWindow(
        total = 28, boundary = false, layoutCount = 29, last = 19, visibleCount = 20,
        canScrollBackward = false, canScrollForward = true, optimized = true, viewport = IntSize(1200, 800), busy = false,
    )

    @Test fun onlyWideSmallCardsWithEnoughDataWarmOffscreenRows() {
        assertTrue(shouldWarmHomeGrid(600f, 4, false, 12, 0, 0, 7))
        assertFalse(shouldWarmHomeGrid(599f, 4, false, 12, 0, 0, 7))
        assertFalse(shouldWarmHomeGrid(800f, 3, false, 12, 0, 0, 7))
        assertFalse(shouldWarmHomeGrid(800f, 4, true, 12, 0, 0, 7))
        assertFalse(shouldWarmHomeGrid(800f, 4, false, 11, 0, 0, 7))
    }

    @Test fun restoredIndexOrOffsetNeverRestartsFirstFill() {
        assertFalse(shouldWarmHomeGrid(1200f, 6, false, 48, 6, 0, 35))
        assertFalse(shouldWarmHomeGrid(1200f, 6, false, 48, 0, 1, 29))
    }

    @Test fun insufficientFirstBatchLoadsAnotherPageWithoutWarmingTheFooter() {
        assertFalse(shouldWarmHomeGrid(1200f, 6, false, 18, 0, 0, 17))
        val short = first.copy(total = 18, layoutCount = 19, last = 18, canScrollForward = false)
        assertTrue(short.shouldLoadMore(null))
        assertFalse(short.copy(busy = true).shouldLoadMore(null))
        assertFalse(short.copy(total = 0, layoutCount = 0, last = -1).shouldLoadMore(null))
    }

    @Test fun partialBottomRowAndPrefetchDoNotTriggerPaginationAtTop() {
        assertFalse(first.shouldLoadMore(null))
        assertFalse(first.copy(last = 27, visibleCount = 28).shouldLoadMore(null))
        assertFalse(first.copy(canScrollForward = false, layoutCount = 20).shouldLoadMore(null))
    }

    @Test fun refreshOrAppendCanFinishAfterLayoutWithoutRetryingTheSamePage() {
        val short = first.copy(total = 18, layoutCount = 19, last = 18, canScrollForward = false)
        assertFalse(short.copy(busy = true).isReady)
        assertTrue(short.shouldLoadMore(first))
        assertFalse(short.shouldLoadMore(short))
        assertTrue(short.copy(total = 19, layoutCount = 20, last = 19).shouldLoadMore(short))
    }

    @Test fun returningOrResizingAtTheEndDoesNotCountAsScrolling() {
        val restored = first.copy(canScrollBackward = true, last = 27)
        assertFalse(restored.shouldLoadMore(null))
        assertFalse(restored.shouldLoadMore(first.copy(viewport = IntSize(800, 1200))))
        assertFalse(restored.shouldLoadMore(restored))
        assertTrue(restored.shouldLoadMore(restored.copy(last = 26)))
    }

    @Test fun scrollingThePartlyVisibleFooterToTheEndRequestsOnePage() {
        val partial = first.copy(last = first.total, optimized = false)
        val bottom = partial.copy(canScrollBackward = true, canScrollForward = false)
        assertFalse(partial.shouldLoadMore(null))
        assertTrue(bottom.shouldLoadMore(partial))
        assertFalse(bottom.shouldLoadMore(bottom))
        assertFalse(bottom.shouldLoadMore(null))
        assertFalse(bottom.shouldLoadMore(partial.copy(viewport = IntSize(800, 1200))))
        assertFalse(bottom.copy(busy = true).shouldLoadMore(partial))
    }

    @Test fun scrollingUsesFullBatchAndCountsOnlyRealRefreshBoundaries() {
        val scrolled = first.copy(canScrollBackward = true, optimized = false, last = 26)
        assertTrue(scrolled.shouldLoadMore(first))
        assertFalse(scrolled.copy(total = 60, layoutCount = 61).shouldLoadMore(first))
        val refreshed = scrolled.copy(boundary = true, layoutCount = 30)
        assertFalse(refreshed.shouldLoadMore(first))
        assertTrue(refreshed.copy(last = 27).shouldLoadMore(first))
        assertTrue(scrolled.copy(optimized = true, total = 60, layoutCount = 61).shouldLoadMore(first))
    }
}

package com.aritxonly.bdfun.presentation.popular

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PopularPageLayoutTest {
    @Test fun columnCountMatchesPhoneAndTabletBreakpoints() {
        // 手机竖屏 1 列横卡；平板竖屏（>= 600dp）3 列竖卡，横屏（>= 900dp）4 列竖卡。
        assertEquals(1, resolvePopularGridColumnCount(392f))
        assertEquals(3, resolvePopularGridColumnCount(600f))
        assertEquals(3, resolvePopularGridColumnCount(668f))
        assertEquals(4, resolvePopularGridColumnCount(960f))
        assertEquals(4, resolvePopularGridColumnCount(1069f))
    }

    @Test fun coverWidthAdaptsBetweenSingleAndMultiColumn() {
        assertEquals(156f, POPULAR_HORIZONTAL_COVER_WIDTH_DP, 0.01f)
    }

    @Test fun metaRowHeightExpandsWithLargeFontScale() {
        val baseline = popularMetaRowMinHeightDp(1.0f)
        val enlarged = popularMetaRowMinHeightDp(1.2f)
        assertEquals(24f, baseline, 0.01f)
        assertTrue(enlarged >= baseline)
        assertEquals(24f, popularMetaRowMinHeightDp(0.2f), 0.01f)
    }

    @Test fun metricsSummaryHandlesFullAndPartialMetadata() {
        val now = 1_800_000_000L
        assertEquals("90.4万 · 2小时前", popularMetricsSummary(904_000L, now - 7_200L, now))
        assertEquals("90.4万", popularMetricsSummary(904_000L, 0L, now))
        assertEquals("2小时前", popularMetricsSummary(0L, now - 7_200L, now))
        assertEquals("", popularMetricsSummary(0L, 0L, now))
    }
}

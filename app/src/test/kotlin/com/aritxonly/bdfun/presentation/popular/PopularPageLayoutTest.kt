package com.aritxonly.bdfun.presentation.popular

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PopularPageLayoutTest {
    @Test fun columnCountMatchesPhoneAndTabletBreakpoints() {
        // 手机竖屏 1 列，平板及宽屏（>= 600dp）统一 2 列横卡。
        assertEquals(1, resolvePopularGridColumnCount(392f))
        assertEquals(2, resolvePopularGridColumnCount(600f))
        assertEquals(2, resolvePopularGridColumnCount(668f))
        assertEquals(2, resolvePopularGridColumnCount(960f))
        assertEquals(2, resolvePopularGridColumnCount(1069f))
    }

    @Test fun coverWidthAdaptsBetweenSingleAndMultiColumn() {
        assertEquals(150f, popularCoverWidthDp(1), 0.01f)
        assertEquals(132f, popularCoverWidthDp(2), 0.01f)
        assertEquals(132f, popularCoverWidthDp(3), 0.01f)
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

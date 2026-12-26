package com.aritxonly.bdfun.core.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class ChapterLabelPolicyTest {
    @Test fun hidesBlankOrZeroWidthSegments() {
        assertEquals(ChapterLabelDisplayMode.Hidden, resolveChapterLabelDisplay("", 100f, 40f, 24f))
        assertEquals(ChapterLabelDisplayMode.Hidden, resolveChapterLabelDisplay("   ", 100f, 40f, 24f))
        assertEquals(ChapterLabelDisplayMode.Hidden, resolveChapterLabelDisplay("引言", 0f, 40f, 24f))
        assertEquals(ChapterLabelDisplayMode.Hidden, resolveChapterLabelDisplay("引言", -5f, 40f, 24f))
    }

    @Test fun showsFullWhenSegmentFitsMeasuredTitle() {
        assertEquals(ChapterLabelDisplayMode.Full, resolveChapterLabelDisplay("屏幕问题", 80f, 72f, 44f))
        assertEquals(ChapterLabelDisplayMode.Full, resolveChapterLabelDisplay("A", 18f, 16f, 44f))
    }

    @Test fun usesClippedFadeForMediumSegmentsAndHidesTooNarrow() {
        assertEquals(ChapterLabelDisplayMode.ClippedFade, resolveChapterLabelDisplay("拍照录像对比iPhone", 60f, 140f, 44f))
        assertEquals(ChapterLabelDisplayMode.ClippedFade, resolveChapterLabelDisplay("拍照录像对比iPhone", 44f, 140f, 44f))
        assertEquals(ChapterLabelDisplayMode.Hidden, resolveChapterLabelDisplay("拍照录像对比iPhone", 43.9f, 140f, 44f))
    }
}

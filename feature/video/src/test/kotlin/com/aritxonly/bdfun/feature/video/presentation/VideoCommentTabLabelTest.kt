package com.aritxonly.bdfun.feature.video.presentation

import androidx.compose.ui.unit.dp
import com.aritxonly.bdfun.ui.videoCommentTabLabel
import com.aritxonly.bdfun.ui.videoDetailTabItemWidth
import org.junit.Assert.assertEquals
import org.junit.Test

class VideoCommentTabLabelTest {
    @Test fun zeroOrNegativeCountFallsBackToPlainLabel() {
        assertEquals("评论", videoCommentTabLabel(0L))
        assertEquals("评论", videoCommentTabLabel(-1L))
    }

    @Test fun smallCountsStayVerbatim() {
        assertEquals("评论 1", videoCommentTabLabel(1L))
        assertEquals("评论 406", videoCommentTabLabel(406L))
        assertEquals("评论 9999", videoCommentTabLabel(9999L))
    }

    @Test fun largeCountsUseCompactUnitsWithoutInnerSpace() {
        assertEquals("评论 1.2万", videoCommentTabLabel(12_345L))
        assertEquals("评论 10万", videoCommentTabLabel(100_000L))
        assertEquals("评论 1.3亿", videoCommentTabLabel(130_000_000L))
    }

    @Test fun compactUnitBoundaryMatchesFormatCount() {
        // formatCount 在 10000 处进位，「评论 1万」不能出现空格或 .0。
        assertEquals("评论 1万", videoCommentTabLabel(10_000L))
        assertEquals("评论 9999", videoCommentTabLabel(9_999L))
    }

    @Test fun tabItemWidthScalesGentlyForLargerFontScaleInPortrait() {
        assertEquals(80.dp, videoDetailTabItemWidth(splitPanes = false, detailsWidthDp = 392f, fontScale = 1.0f))
        assertEquals(80.dp, videoDetailTabItemWidth(splitPanes = false, detailsWidthDp = 392f, fontScale = 0.85f))
        assertEquals(86.4f, videoDetailTabItemWidth(splitPanes = false, detailsWidthDp = 392f, fontScale = 1.2f).value, 0.01f)
        assertEquals(64.dp, videoDetailTabItemWidth(splitPanes = true, detailsWidthDp = 310f, fontScale = 1.2f))
        assertEquals(70.dp, videoDetailTabItemWidth(splitPanes = true, detailsWidthDp = 360f, fontScale = 1.2f))
    }
}

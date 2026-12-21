package com.aritxonly.bdfun.core.domain

import com.aritxonly.bdfun.core.model.video.VideoChapter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SeekPreviewPolicyTest {
    @Test fun adaptiveHorizontalSeekDeltaScalesForShortAndLongVideos() {
        assertEquals(0L, computeHorizontalSeekDeltaMs(0.5f, 0L))
        // 30s 短视频：span = 18s -> 0.5 屏约 +9s
        assertEquals(9_000L, computeHorizontalSeekDeltaMs(0.5f, 30_000L))
        // 10 分钟视频：span = 120s（cap）-> 1.0 屏 +120s
        assertEquals(120_000L, computeHorizontalSeekDeltaMs(1.0f, 600_000L))
        // 2 小时超长视频：封顶 150s -> 0.2 屏微调仅 +30s
        assertEquals(30_000L, computeHorizontalSeekDeltaMs(0.2f, 7_200_000L))
        assertEquals(-30_000L, computeHorizontalSeekDeltaMs(-0.2f, 7_200_000L))
    }

    @Test fun seekCancelUsesHysteresisBand() {
        val threshold = 100f
        assertFalse(isSeekCancelArmed(-80f, threshold, currentlyArmed = false))
        assertTrue(isSeekCancelArmed(-100f, threshold, currentlyArmed = false))
        // 已进入取消区后，稍微往下回弹仍在回滞带 (-70f..-100f) 内保持锁定
        assertTrue(isSeekCancelArmed(-80f, threshold, currentlyArmed = true))
        // 明显拉回原位后解除取消
        assertFalse(isSeekCancelArmed(-65f, threshold, currentlyArmed = true))
    }

    @Test fun formatSeekDeltaFormatsSignAndHours() {
        assertEquals("+00:00", formatSeekDelta(0L))
        assertEquals("+00:15", formatSeekDelta(15_400L))
        assertEquals("-00:10", formatSeekDelta(-10_900L))
        assertEquals("+1:02:05", formatSeekDelta(3_725_000L))
    }

    @Test fun findChapterTitleAtMatchesRangesAndHandlesBlanks() {
        val chapters = listOf(
            VideoChapter("  开场介绍 ", 0L, 60_000L, null),
            VideoChapter("核心演示", 60_000L, 180_000L, null),
            VideoChapter("   ", 180_000L, 240_000L, null),
        )
        assertEquals("开场介绍", findChapterTitleAt(chapters, 15_000L))
        assertEquals("核心演示", findChapterTitleAt(chapters, 60_000L))
        assertNull(findChapterTitleAt(chapters, 200_000L))
        assertNull(findChapterTitleAt(emptyList(), 10_000L))
    }

    @Test fun snapSeekRatioToChapterSnapsOnlyInsideRadiusAndSkipsZeroStart() {
        val chapters = listOf(
            VideoChapter("片头", 0L, 60_000L, null),
            VideoChapter("正片", 60_000L, 180_000L, null),
            VideoChapter("尾声", 180_000L, 200_000L, null),
        )
        // 60s / 200s = 0.30; 0.306 在 0.01 半径内吸附到 0.30
        assertEquals(0.30f, snapSeekRatioToChapter(0.306f, 200_000L, chapters, 0.01f), 0.0001f)
        // 超过半径则不吸附，保持手指原始位置
        assertEquals(0.35f, snapSeekRatioToChapter(0.35f, 200_000L, chapters, 0.01f), 0.0001f)
        // 片头 startMs=0 不做额外磁吸，交由首尾边界处理
        assertEquals(0.005f, snapSeekRatioToChapter(0.005f, 200_000L, chapters, 0.01f), 0.0001f)
        assertEquals(0.4f, snapSeekRatioToChapter(0.4f, 0L, chapters, 0.01f), 0.0001f)
        assertEquals(0.4f, snapSeekRatioToChapter(0.4f, 200_000L, emptyList(), 0.01f), 0.0001f)
    }
}

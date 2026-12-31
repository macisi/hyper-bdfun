package com.aritxonly.bdfun.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ScrollTopVisibilityTest {
    @Test
    fun staysHiddenNearTopEvenWhenScrollingUp() {
        val tracker = ScrollTopVisibilityTracker()
        assertFalse(tracker.update(index = 0, offset = 0))
        assertFalse(tracker.update(index = 2, offset = 0))
        assertFalse(tracker.update(index = 1, offset = 50))
    }

    @Test
    fun revealsOnUpwardScrollPastThresholdAndHidesOnDownwardScroll() {
        val tracker = ScrollTopVisibilityTracker(showUpDeltaPx = 12, hideDownDeltaPx = 24)
        assertFalse(tracker.update(index = 0, offset = 0))
        // 向下滚动超过离顶阈值时仍保持隐藏，避免浏览过程中常驻遮挡封面角标。
        assertFalse(tracker.update(index = 4, offset = 200))
        assertFalse(tracker.update(index = 5, offset = 100))
        // 微小抖动不应触发显示。
        assertFalse(tracker.update(index = 5, offset = 92))
        // 明确向上滚动后浮现回顶按钮。
        assertTrue(tracker.update(index = 5, offset = 70))
        // 轻微回落不立即收起，防止边界闪烁。
        assertTrue(tracker.update(index = 5, offset = 85))
        // 再次明确向下浏览后自动隐藏。
        assertFalse(tracker.update(index = 5, offset = 120))
    }

    @Test
    fun revealsWhenItemIndexDecreasesAndHidesNearTopAgain() {
        val tracker = ScrollTopVisibilityTracker()
        assertFalse(tracker.update(index = 6, offset = 0))
        assertTrue(tracker.update(index = 4, offset = 300))
        // 回到顶部附近时自动隐藏。
        assertFalse(tracker.update(index = 1, offset = 0))
    }
}

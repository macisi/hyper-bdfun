package com.aritxonly.bdfun.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TopEdgeDanmakuTapTest {
    @Test fun shortUnconsumedTapIsEligible() {
        assertTrue(isTopEdgeDanmakuTapEligible(1, false, 2f, 10f, 100))
        assertTrue(isTopEdgeDanmakuTapEligible(0, false, 2f, 10f, 100))
    }

    @Test fun systemGestureDragLongPressAndMultitouchCancel() {
        assertFalse(isTopEdgeDanmakuTapEligible(1, true, 0f, 10f, 100))
        assertFalse(isTopEdgeDanmakuTapEligible(1, false, 11f, 10f, 100))
        assertFalse(isTopEdgeDanmakuTapEligible(1, false, 0f, 10f, 300))
        assertFalse(isTopEdgeDanmakuTapEligible(2, false, 0f, 10f, 100))
    }
}

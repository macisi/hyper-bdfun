package com.aritxonly.bdfun.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class InlineVideoHeightTest {
    @Test
    fun landscapeOrUnknownAspectKeepsSixteenByNine() {
        assertEquals(360f * 9f / 16f, resolveInlineVideoHeightDp(360f, 800f, 16f / 9f), 0.001f)
        assertEquals(360f * 9f / 16f, resolveInlineVideoHeightDp(360f, 800f, null), 0.001f)
        assertEquals(360f * 9f / 16f, resolveInlineVideoHeightDp(360f, 800f, 1f), 0.001f)
    }

    @Test
    fun portraitVideoUsesTallerThreeByFourBlock() {
        // 窄屏：3:4 = 480，低于 50% 屏高（500），取 480。
        assertEquals(480f, resolveInlineVideoHeightDp(360f, 1000f, 9f / 16f), 0.001f)
    }

    @Test
    fun portraitVideoIsCappedByWindowHeight() {
        // 小屏：3:4 = 360，但屏高 50% 只有 250，取 250，留出底部 UP 信息空间。
        assertEquals(250f, resolveInlineVideoHeightDp(270f, 500f, 0.5625f), 0.001f)
    }

    @Test
    fun zeroWindowHeightFallsBackToTheTallBlock() {
        assertEquals(480f, resolveInlineVideoHeightDp(360f, 0f, 0.5625f), 0.001f)
    }
}

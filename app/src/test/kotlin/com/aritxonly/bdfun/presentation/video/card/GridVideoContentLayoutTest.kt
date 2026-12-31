package com.aritxonly.bdfun.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GridVideoContentLayoutTest {
    @Test
    fun ownerRowMinHeightCoversMoreButtonAtDefaultScale() {
        assertEquals(28f, gridVideoOwnerRowMinHeightDp(textScale = 1f, fontScale = 1f), 0.01f)
    }

    @Test
    fun ownerRowMinHeightGrowsWith120PercentFontScaleAndPadding() {
        val heightAt120 = gridVideoOwnerRowMinHeightDp(textScale = 1f, fontScale = 1.2f)
        // 15sp * 1.2 + 6dp = 24dp，低于 28dp 热区底线时按 28dp 保底以容纳更多按钮。
        assertEquals(28f, heightAt120, 0.01f)
        assertTrue(heightAt120 >= 15f * 1.2f + 6f)
    }

    @Test
    fun ownerRowMinHeightScalesWithGridTextScaleAndLargerFontScales() {
        assertEquals(28.5f, gridVideoOwnerRowMinHeightDp(textScale = 1f, fontScale = 1.5f), 0.01f)
        assertEquals(28f, gridVideoOwnerRowMinHeightDp(textScale = 1.1f, fontScale = 1.2f), 0.01f)
        assertEquals(33f, gridVideoOwnerRowMinHeightDp(textScale = 1.2f, fontScale = 1.5f), 0.01f)
    }
}

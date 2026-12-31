package com.aritxonly.bdfun.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GridVideoContentLayoutTest {
    @Test
    fun ownerRowMinHeightCoversMoreButtonAtDefaultScale() {
        assertEquals(20f, gridVideoOwnerRowMinHeightDp(textScale = 1f, fontScale = 1f), 0.01f)
    }

    @Test
    fun ownerRowMinHeightGrowsWith120PercentFontScaleAndPadding() {
        val heightAt120 = gridVideoOwnerRowMinHeightDp(textScale = 1f, fontScale = 1.2f)
        // 15.sp * 1.2 + 4.dp vertical padding = 22.dp (> 18.dp text + 4.dp padding)
        assertEquals(22f, heightAt120, 0.01f)
        assertTrue(heightAt120 >= 15f * 1.2f + 4f)
    }

    @Test
    fun ownerRowMinHeightScalesWithGridTextScaleAndLargerFontScales() {
        assertEquals(26.5f, gridVideoOwnerRowMinHeightDp(textScale = 1f, fontScale = 1.5f), 0.01f)
        assertEquals(23.8f, gridVideoOwnerRowMinHeightDp(textScale = 1.1f, fontScale = 1.2f), 0.01f)
        assertEquals(25.6f, gridVideoOwnerRowMinHeightDp(textScale = 1.2f, fontScale = 1.2f), 0.01f)
    }
}

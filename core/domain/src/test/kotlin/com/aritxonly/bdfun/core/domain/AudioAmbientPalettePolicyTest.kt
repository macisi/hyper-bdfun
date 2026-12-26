package com.aritxonly.bdfun.core.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AudioAmbientPalettePolicyTest {

    @Test
    fun emptyPixelsFallsBackToDefaultAndMaintainsWcagContrast() {
        val palette = extractAudioAmbientPalette(IntArray(0))
        assertEquals(DefaultAudioAmbientPalette, palette)
        assertTrue(contrastRatioWithWhite(palette.primaryArgb) >= 4.5)
        assertTrue(contrastRatioWithWhite(palette.secondaryArgb) >= 4.5)
    }

    @Test
    fun vibrantAndExtremeCoversAlwaysPreserveWhiteTextContrast() {
        val samples = listOf(
            IntArray(64) { 0xFFFF2D55.toInt() }, // 亮品红封面
            IntArray(64) { 0xFF007AFF.toInt() }, // 亮蓝封面
            IntArray(64) { 0xFFFFF8E1.toInt() }, // 极浅白底封面
            IntArray(64) { 0xFF050505.toInt() }, // 极暗黑底封面
            IntArray(64) { idx -> if (idx % 2 == 0) 0xFFFF9500.toInt() else 0xFF34C759.toInt() },
        )
        for (pixels in samples) {
            val palette = extractAudioAmbientPalette(pixels)
            assertTrue(contrastRatioWithWhite(palette.primaryArgb) >= 4.5)
            assertTrue(contrastRatioWithWhite(palette.secondaryArgb) >= 4.5)
        }
    }
}

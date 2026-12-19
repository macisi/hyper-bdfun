package com.aritxonly.bdfun.design

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.aritxonly.teakui.modal.SheetHeight
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HyperWindowBlurTest {
    @Test
    fun resolveRadiiZeroesWhenDisabledOrUnsupported() {
        assertEquals(HyperBlurRadii(0, 0), resolveHyperBlurRadii(enabled = false, crossWindowBlurEnabled = true, 80, 72))
        assertEquals(HyperBlurRadii(0, 0), resolveHyperBlurRadii(enabled = true, crossWindowBlurEnabled = false, 80, 72))
        assertEquals(HyperBlurRadii(80, 72), resolveHyperBlurRadii(enabled = true, crossWindowBlurEnabled = true, 80, 72))
        assertEquals(HyperBlurRadii(0, 0), resolveHyperBlurRadii(enabled = true, crossWindowBlurEnabled = true, -10, -5))
    }

    @Test
    fun modalContainerColorPreservesOpaqueFallbackWhenBlurDisabled() {
        val base = Color(0xFF242424)
        assertEquals(base, resolveHyperModalContainerColor(base, blurActive = false, isDark = true))
        val darkTranslucent = resolveHyperModalContainerColor(base, blurActive = true, isDark = true)
        val lightTranslucent = resolveHyperModalContainerColor(Color.White, blurActive = true, isDark = false)
        assertTrue(darkTranslucent.alpha in 0.70f..0.78f)
        assertTrue(lightTranslucent.alpha in 0.78f..0.84f)
    }

    @Test
    fun anchoredMenuFlipsAboveWhenInsufficientSpaceBelowAndClampsHorizontal() {
        val below = computeAnchoredMenuPositionPx(
            anchorLeftPx = 40,
            anchorTopPx = 120,
            anchorRightPx = 160,
            anchorBottomPx = 180,
            menuWidthPx = 400,
            menuHeightPx = 300,
            containerWidthPx = 1080,
            containerHeightPx = 2400,
            marginPx = 24,
            topSafePx = 80,
            bottomSafePx = 60,
            gapPx = 16,
        )
        assertEquals(40, below.x)
        assertEquals(196, below.y)

        val aboveRight = computeAnchoredMenuPositionPx(
            anchorLeftPx = 920,
            anchorTopPx = 2100,
            anchorRightPx = 1050,
            anchorBottomPx = 2160,
            menuWidthPx = 420,
            menuHeightPx = 320,
            containerWidthPx = 1080,
            containerHeightPx = 2400,
            marginPx = 24,
            topSafePx = 80,
            bottomSafePx = 60,
            gapPx = 16,
        )
        assertEquals(630, aboveRight.x)
        assertEquals(1764, aboveRight.y)
    }

    @Test
    fun sheetBodyHeightRespectsPlayerMaxBoundAndFullHeight() {
        val medium = resolveHyperSheetBodyHeight(SheetHeight.MEDIUM, windowHeight = 900.dp, systemTop = 32.dp, maxBodyHeight = null)
        assertEquals(600.dp, medium)

        val capped = resolveHyperSheetBodyHeight(SheetHeight.MEDIUM, windowHeight = 900.dp, systemTop = 32.dp, maxBodyHeight = 460.dp)
        assertEquals(460.dp, capped)

        val full = resolveHyperSheetBodyHeight(SheetHeight.FULL, windowHeight = 900.dp, systemTop = 32.dp, maxBodyHeight = null)
        assertEquals(852.dp, full)
    }
}

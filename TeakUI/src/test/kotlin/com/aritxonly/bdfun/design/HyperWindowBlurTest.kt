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

    @Test
    fun sheetSurfaceStyleSeparatesNonDimmedAndDarkSheetsCleanly() {
        val darkBase = Color(0xFF242424)
        val lightBase = Color(0xFFF3F3F3)

        val darkNoDimBlur = resolveHyperSheetSurfaceStyle(darkBase, blurActive = true, isDark = true, dimBehind = false)
        assertEquals(0.92f, darkNoDimBlur.containerColor.alpha, 0.005f)
        assertEquals(darkBase.red, darkNoDimBlur.containerColor.red, 0.002f)
        assertEquals(0.16f, darkNoDimBlur.edgeBorderColor.alpha, 0.005f)
        assertEquals(0.42f, darkNoDimBlur.topShadowColor.alpha, 0.005f)
        assertEquals(18.dp, darkNoDimBlur.blurBehindRadiusDp)

        val darkNoDimOpaque = resolveHyperSheetSurfaceStyle(darkBase, blurActive = false, isDark = true, dimBehind = false)
        assertEquals(darkBase, darkNoDimOpaque.containerColor)

        val lightNoDimBlur = resolveHyperSheetSurfaceStyle(lightBase, blurActive = true, isDark = false, dimBehind = false)
        assertEquals(0.94f, lightNoDimBlur.containerColor.alpha, 0.005f)
        assertEquals(lightBase.red, lightNoDimBlur.containerColor.red, 0.002f)
        assertEquals(0.08f, lightNoDimBlur.edgeBorderColor.alpha, 0.005f)
        assertEquals(0.14f, lightNoDimBlur.topShadowColor.alpha, 0.005f)
        assertEquals(18.dp, lightNoDimBlur.blurBehindRadiusDp)

        val darkDimOpaque = resolveHyperSheetSurfaceStyle(darkBase, blurActive = false, isDark = true, dimBehind = true)
        assertEquals(darkBase, darkDimOpaque.containerColor)
        assertEquals(26.dp, darkDimOpaque.blurBehindRadiusDp)

        val lightDimBlur = resolveHyperSheetSurfaceStyle(lightBase, blurActive = true, isDark = false, dimBehind = true)
        assertEquals(0.90f, lightDimBlur.containerColor.alpha, 0.005f)
        assertEquals(lightBase.red, lightDimBlur.containerColor.red, 0.002f)
        assertEquals(26.dp, lightDimBlur.blurBehindRadiusDp)
    }

    @Test
    fun sheetCardColorFollowsHyperFourTierInversion() {
        val light = hyperLightColors(BdFunPalette.MediaAccent)
        val dark = hyperDarkColors(BdFunPalette.MediaAccent, BdFunPalette.MediaAccentDeep)
        assertEquals(Color.White, resolveHyperSheetCardColor(light.surfaceContainer, light.surfaceContainerHigh, isDark = false))
        assertEquals(Color(0xFF363636), resolveHyperSheetCardColor(dark.surfaceContainer, dark.surfaceContainerHigh, isDark = true))
    }

    @Test
    fun sheetContentBottomClearsGestureBarAndZeroesAboveBottomBar() {
        assertEquals(0.dp, resolveHyperSheetContentBottom(hasBottomBar = true, contentFadeHeight = 24.dp, navBottom = 16.dp))
        assertEquals(36.dp, resolveHyperSheetContentBottom(hasBottomBar = false, contentFadeHeight = 24.dp, navBottom = 16.dp))
        assertEquals(28.dp, resolveHyperSheetContentBottom(hasBottomBar = false, contentFadeHeight = 24.dp, navBottom = 0.dp))
        assertEquals(16.dp, resolveHyperSheetContentBottom(hasBottomBar = false, contentFadeHeight = 0.dp, navBottom = 16.dp))
    }

    @Test
    fun sheetBlurBehindRadiusZeroesWhenOptedOutOrHidden() {
        assertEquals(26.dp, resolveHyperSheetBlurBehindDp(visible = true, blurEnabled = true, blurBehindRadiusDp = 26.dp))
        assertEquals(0.dp, resolveHyperSheetBlurBehindDp(visible = true, blurEnabled = false, blurBehindRadiusDp = 26.dp))
        assertEquals(0.dp, resolveHyperSheetBlurBehindDp(visible = false, blurEnabled = true, blurBehindRadiusDp = 26.dp))
        assertEquals(0.dp, resolveHyperSheetBlurBehindDp(visible = false, blurEnabled = false, blurBehindRadiusDp = 26.dp))
    }

    @Test
    fun dialogButtonPaletteCoversPrimaryDestructiveAndSecondaryRoles() {
        val error = Color(0xFFB3261E)
        listOf(
            hyperLightColors(BdFunPalette.MediaAccent),
            hyperDarkColors(BdFunPalette.MediaAccent, BdFunPalette.MediaAccentDeep),
        ).forEach { scheme ->
            val primary = resolveHyperDialogButtonPalette(scheme, error, primary = true, destructive = false)
            assertEquals(scheme.primary, primary.container)
            assertEquals(scheme.onPrimary, primary.content)
            assertEquals(scheme.primary.copy(alpha = 0.38f), primary.disabledContainer)
            assertEquals(scheme.onPrimary.copy(alpha = 0.7f), primary.disabledContent)

            val destructive = resolveHyperDialogButtonPalette(scheme, error, primary = true, destructive = true)
            assertEquals(scheme.secondaryVariant, destructive.container)
            assertEquals(error, destructive.content)
            assertEquals(scheme.secondaryVariant.copy(alpha = 0.5f), destructive.disabledContainer)
            assertEquals(scheme.disabledOnSurface, destructive.disabledContent)

            val secondary = resolveHyperDialogButtonPalette(scheme, error, primary = false, destructive = false)
            assertEquals(scheme.secondaryVariant, secondary.container)
            assertEquals(scheme.onSecondaryVariant, secondary.content)
            assertEquals(scheme.secondaryVariant.copy(alpha = 0.5f), secondary.disabledContainer)
            assertEquals(scheme.disabledOnSurface, secondary.disabledContent)
        }
    }
}

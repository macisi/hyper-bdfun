package com.aritxonly.bdfun.design

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class BdFunPaletteTest {
    @Test fun hyperBlueThemeUsesHyperOsNativeBlueAccentAndNeutralSurfaces() {
        assertEquals(Color(0xFF4A80F7), BdFunPalette.brand(BdFunPalette.StyleHyperBlue, dark = false))
        assertEquals(Color(0xFF346CE6), BdFunPalette.brandDeep(BdFunPalette.StyleHyperBlue, dark = false))
        assertEquals(Color(0xFF5786F7), BdFunPalette.brand(BdFunPalette.StyleHyperBlue, dark = true))
        assertEquals(Color(0xFF4072E8), BdFunPalette.brandDeep(BdFunPalette.StyleHyperBlue, dark = true))
        assertEquals(BdFunPalette.brand(0), BdFunPalette.brand(9))

        val light = hyperLightColors(BdFunPalette.StyleHyperBlue)
        val dark = hyperDarkColors(BdFunPalette.StyleHyperBlue)
        assertEquals(Color(0xFF4A80F7), light.primary)
        assertEquals(Color.White, light.onPrimary)
        assertEquals(Color(0xFFC7DAFD), light.disabledPrimaryButton)
        assertEquals(Color(0xFFF5F8FF), light.disabledOnPrimaryButton)
        assertEquals(Color(0xFFEAF1FE), light.primaryContainer)
        assertEquals(Color(0xFF2B63DC), light.onPrimaryContainer)
        assertEquals(Color(0xFFE8E8E8), light.secondaryVariant)
        assertEquals(Color(0xFF141414), light.onSecondaryVariant)
        assertEquals(Color(0xFFF3F3F3), light.background)
        assertEquals(Color(0xFFFFFFFF), light.surfaceContainer)

        assertEquals(Color(0xFF000000), dark.background)
        assertEquals(Color(0xFF5786F7), dark.primary)
        assertEquals(Color.White, dark.onPrimary)
        assertEquals(Color(0xFF263759), dark.disabledPrimaryButton)
        assertEquals(Color(0xFF7C94C4), dark.disabledOnPrimaryButton)
        assertEquals(Color(0xFF1F2D4A), dark.primaryContainer)
        assertEquals(Color(0xFF9EBCFC), dark.onPrimaryContainer)
        assertEquals(Color(0xFF363636), dark.secondaryVariant)
        assertEquals(Color(0xFFF5F5F5), dark.onSecondaryVariant)
        assertEquals(Color(0xFF242424), dark.surfaceContainer)
        assertEquals(Color(0xFF363636), dark.surfaceContainerHigh)
        assertEquals(Color(0xFF434343), dark.surfaceContainerHighest)
        assertEquals(light.surfaceContainer, appMaterialColors(false, BdFunPalette.StyleHyperBlue).surfaceContainer)
        assertEquals(Color.White, appMaterialColors(true, BdFunPalette.StyleHyperBlue).onPrimary)
    }

    @Test fun bilibiliPinkThemeKeepsNeutralSurfacesAndOfficialPinkAccentWithoutBlueLeak() {
        assertEquals(Color(0xFFFB7299), BdFunPalette.brand(BdFunPalette.StyleBiliPink, dark = false))
        assertEquals(Color(0xFFF06D93), BdFunPalette.brand(BdFunPalette.StyleBiliPink, dark = true))
        assertEquals(Color(0xFF141414), contrastOnAccent(Color(0xFFF5F5F5)))
        assertEquals(Color.White, contrastOnAccent(Color(0xFFFB7299)))

        val light = hyperLightColors(BdFunPalette.StyleBiliPink)
        val dark = hyperDarkColors(BdFunPalette.StyleBiliPink)
        assertEquals(Color(0xFFFB7299), light.primary)
        assertEquals(Color.White, light.onPrimary)
        assertEquals(Color(0xFFE9C9D3), light.disabledPrimaryButton)
        assertEquals(Color(0xFF9C5D70), light.disabledOnPrimaryButton)
        assertEquals(Color(0xFFFCE8EE), light.primaryContainer)
        assertEquals(Color(0xFFF3F3F3), light.background)
        assertEquals(Color(0xFFFFFFFF), light.surfaceContainer)

        assertEquals(Color(0xFFF06D93), dark.primary)
        assertEquals(Color.White, dark.onPrimary)
        assertEquals(Color(0xFF3E2930), dark.disabledPrimaryButton)
        assertEquals(Color(0xFFB38B97), dark.disabledOnPrimaryButton)
        assertEquals(Color(0xFF3B232B), dark.primaryContainer)
        assertEquals(Color(0xFF000000), dark.background)
        assertEquals(Color(0xFF242424), dark.surfaceContainer)

        val blueTokens = setOf(
            Color(0xFF3482FF),
            Color(0xFFC2D9FF),
            Color(0xFF284171),
            Color(0xFF5D9BFF),
            Color(0xFF4A80F7),
            Color(0xFF5786F7),
            Color(0xFFC7DAFD),
            Color(0xFF263759),
            Color(0xFFEAF1FE),
            Color(0xFF1F2D4A),
        )
        listOf(
            light,
            dark,
        ).forEach { scheme ->
            listOf(
                scheme.primary,
                scheme.disabledPrimary,
                scheme.disabledPrimaryButton,
                scheme.disabledPrimarySlider,
                scheme.primaryContainer,
                scheme.sliderKeyPointForeground,
            ).forEach { token ->
                assertNotEquals(true, token in blueTokens)
            }
        }
    }
}

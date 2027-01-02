package com.aritxonly.bdfun.design

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BdFunPaletteTest {
    @Test
    fun hyperBlueThemeUsesSchemeATintedNeutralsAndWcagAaContainers() {
        val lightTokens = BrandPaletteRegistry.resolveTokens(AppearanceMode.Light, BrandPaletteId.HyperBlue, MaterialTier.Advanced)
        val darkTokens = BrandPaletteRegistry.resolveTokens(AppearanceMode.Dark, BrandPaletteId.HyperBlue, MaterialTier.Advanced)

        assertEquals(Color(0xFF4A80F7), BdFunPalette.brand(BdFunPalette.StyleHyperBlue, dark = false))
        assertEquals(BdFunPalette.brand(BdFunPalette.StyleHyperBlue), BdFunPalette.brand(9))
        assertEquals(Color(0xFFF1F4F9), BdFunPalette.pageBackground(dark = false, style = BdFunPalette.StyleHyperBlue))
        assertEquals(Color(0xFF0D1015), BdFunPalette.pageBackground(dark = true, style = BdFunPalette.StyleHyperBlue))
        assertEquals(BdFunPalette.pageBackground(dark = false, style = 0), BdFunPalette.pageBackground(dark = false, style = 9))

        val light = hyperLightColors(BdFunPalette.StyleHyperBlue)
        val dark = hyperDarkColors(BdFunPalette.StyleHyperBlue)
        assertMiuixColorsEqual(light, hyperLightColors(BrandPaletteId.HyperBlue))
        assertMiuixColorsEqual(dark, hyperDarkColors(BrandPaletteId.HyperBlue))

        assertEquals(Color(0xFF4A80F7), light.primary)
        assertEquals(Color.White, light.onPrimary)
        assertEquals(Color(0xFFC7DAFD), light.disabledPrimaryButton)
        assertEquals(Color(0xFFF5F8FF), light.disabledOnPrimaryButton)
        assertEquals(Color(0xFFEAF1FE), light.primaryContainer)
        assertEquals(Color(0xFF2454C4), light.onPrimaryContainer)
        assertEquals(Color(0xFFF1F4F9), light.background)
        assertEquals(Color(0xFFFFFFFF), light.surfaceContainer)
        assertEquals(Color(0xFFE8EDF6), light.surfaceContainerHigh)
        assertEquals(Color(0xFFDCE3F0), light.surfaceContainerHighest)
        assertEquals(Color(0xFF13161D), light.onBackground)
        assertEquals(lightTokens.neutrals.background, light.background)
        assertTrue(wcagContrastRatio(light.onPrimaryContainer, light.primaryContainer) >= 4.5)

        assertEquals(Color(0xFF0D1015), dark.background)
        assertEquals(Color(0xFF6492FA), dark.primary)
        assertEquals(Color.White, dark.onPrimary)
        assertEquals(Color(0xFF263759), dark.disabledPrimaryButton)
        assertEquals(Color(0xFF7C94C4), dark.disabledOnPrimaryButton)
        assertEquals(Color(0xFF1F2B42), dark.primaryContainer)
        assertEquals(Color(0xFFA4C2FF), dark.onPrimaryContainer)
        assertEquals(Color(0xFF1B1E24), dark.surfaceContainer)
        assertEquals(Color(0xFF272C36), dark.surfaceContainerHigh)
        assertEquals(Color(0xFF343A46), dark.surfaceContainerHighest)
        assertEquals(Color(0xFFF0F3F8), dark.onBackground)
        assertEquals(darkTokens.neutrals.background, dark.background)
        assertTrue(wcagContrastRatio(dark.onPrimaryContainer, dark.primaryContainer) >= 4.5)

        assertEquals(light.surfaceContainer, appMaterialColors(false, BdFunPalette.StyleHyperBlue).surfaceContainer)
        assertEquals(light.background, appMaterialColors(false, BdFunPalette.StyleHyperBlue).background)
        assertEquals(dark.background, appMaterialColors(true, BdFunPalette.StyleHyperBlue).background)
        assertEquals(Color.White, appMaterialColors(true, BdFunPalette.StyleHyperBlue).onPrimary)
    }

    @Test
    fun bilibiliPinkThemeUsesWarmTintedNeutralsAndPinkAccentWithoutBlueLeak() {
        assertEquals(Color(0xFFFB7299), BdFunPalette.brand(BdFunPalette.StyleBiliPink, dark = false))
        assertEquals(Color(0xFF141414), contrastOnAccent(Color(0xFFF5F5F5)))
        assertEquals(Color.White, contrastOnAccent(Color(0xFFFB7299)))
        assertEquals(Color(0xFFF7F3F5), BdFunPalette.pageBackground(dark = false, style = BdFunPalette.StyleBiliPink))
        assertEquals(Color(0xFF120F11), BdFunPalette.pageBackground(dark = true, style = BdFunPalette.StyleBiliPink))

        val light = hyperLightColors(BdFunPalette.StyleBiliPink)
        val dark = hyperDarkColors(BdFunPalette.StyleBiliPink)
        assertMiuixColorsEqual(light, hyperLightColors(BrandPaletteId.BiliPink))
        assertMiuixColorsEqual(dark, hyperDarkColors(BrandPaletteId.BiliPink))

        assertEquals(Color(0xFFFB7299), light.primary)
        assertEquals(Color.White, light.onPrimary)
        assertEquals(Color(0xFFE9C9D3), light.disabledPrimaryButton)
        assertEquals(Color(0xFF9C5D70), light.disabledOnPrimaryButton)
        assertEquals(Color(0xFFFCEBF0), light.primaryContainer)
        assertEquals(Color(0xFFB82D57), light.onPrimaryContainer)
        assertEquals(Color(0xFFF7F3F5), light.background)
        assertEquals(Color(0xFFFFFFFF), light.surfaceContainer)
        assertEquals(Color(0xFFF0E9EC), light.surfaceContainerHigh)
        assertEquals(Color(0xFFE5DCE0), light.surfaceContainerHighest)
        assertTrue(wcagContrastRatio(light.onPrimaryContainer, light.primaryContainer) >= 4.5)

        assertEquals(Color(0xFFEB6E94), dark.primary)
        assertEquals(Color.White, dark.onPrimary)
        assertEquals(Color(0xFF3E2930), dark.disabledPrimaryButton)
        assertEquals(Color(0xFFB38B97), dark.disabledOnPrimaryButton)
        assertEquals(Color(0xFF3A222A), dark.primaryContainer)
        assertEquals(Color(0xFFFFB0C7), dark.onPrimaryContainer)
        assertEquals(Color(0xFF120F11), dark.background)
        assertEquals(Color(0xFF201C1E), dark.surfaceContainer)
        assertEquals(Color(0xFF2D272A), dark.surfaceContainerHigh)
        assertEquals(Color(0xFF3A3236), dark.surfaceContainerHighest)
        assertTrue(wcagContrastRatio(dark.onPrimaryContainer, dark.primaryContainer) >= 4.5)

        val blueTokens = setOf(
            Color(0xFF3482FF),
            Color(0xFFC2D9FF),
            Color(0xFF284171),
            Color(0xFF5D9BFF),
            Color(0xFF4A80F7),
            Color(0xFF5786F7),
            Color(0xFF6492FA),
            Color(0xFFC7DAFD),
            Color(0xFF263759),
            Color(0xFFEAF1FE),
            Color(0xFF1F2D4A),
            Color(0xFF1F2B42),
            Color(0xFF2454C4),
            Color(0xFFA4C2FF),
        )
        listOf(light, dark).forEach { scheme ->
            listOf(
                scheme.primary,
                scheme.disabledPrimary,
                scheme.disabledPrimaryButton,
                scheme.disabledPrimarySlider,
                scheme.primaryContainer,
                scheme.onPrimaryContainer,
                scheme.sliderKeyPointForeground,
            ).forEach { token ->
                assertNotEquals(true, token in blueTokens)
            }
        }
    }
}

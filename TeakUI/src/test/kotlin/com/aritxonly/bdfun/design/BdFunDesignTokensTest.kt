package com.aritxonly.bdfun.design

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.colorspace.ColorSpaces
import androidx.compose.ui.graphics.compositeOver
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import top.yukonga.miuix.kmp.theme.Colors
import kotlin.math.pow

private const val WcagAaNormalTextMinContrast = 4.5

private fun linearizeSrgbChannel(channel: Double): Double =
    if (channel <= 0.04045) channel / 12.92 else ((channel + 0.055) / 1.055).pow(2.4)

internal fun wcagRelativeLuminance(color: Color): Double {
    val srgb = color.convert(ColorSpaces.Srgb)
    val r = linearizeSrgbChannel(srgb.red.toDouble())
    val g = linearizeSrgbChannel(srgb.green.toDouble())
    val b = linearizeSrgbChannel(srgb.blue.toDouble())
    return 0.2126 * r + 0.7152 * g + 0.0722 * b
}

internal fun wcagContrastRatio(foreground: Color, background: Color): Double {
    val resolvedBg = if (background.alpha < 1f) background.compositeOver(Color.Black) else background
    val resolvedFg = if (foreground.alpha < 1f) foreground.compositeOver(resolvedBg) else foreground
    val l1 = wcagRelativeLuminance(resolvedFg)
    val l2 = wcagRelativeLuminance(resolvedBg)
    val lighter = maxOf(l1, l2)
    val darker = minOf(l1, l2)
    return (lighter + 0.05) / (darker + 0.05)
}

internal fun assertWcagAa(label: String, foreground: Color, background: Color) {
    val ratio = wcagContrastRatio(foreground, background)
    assertTrue(
        "$label contrast ratio ${"%.2f".format(ratio)}:1 is below WCAG 2.1 AA ($WcagAaNormalTextMinContrast:1)",
        ratio >= WcagAaNormalTextMinContrast,
    )
}

internal fun assertMiuixColorsEqual(expected: Colors, actual: Colors) {
    assertEquals(expected.primary, actual.primary)
    assertEquals(expected.onPrimary, actual.onPrimary)
    assertEquals(expected.primaryVariant, actual.primaryVariant)
    assertEquals(expected.primaryContainer, actual.primaryContainer)
    assertEquals(expected.onPrimaryContainer, actual.onPrimaryContainer)
    assertEquals(expected.disabledPrimary, actual.disabledPrimary)
    assertEquals(expected.disabledOnPrimary, actual.disabledOnPrimary)
    assertEquals(expected.disabledPrimaryButton, actual.disabledPrimaryButton)
    assertEquals(expected.disabledPrimarySlider, actual.disabledPrimarySlider)
    assertEquals(expected.background, actual.background)
    assertEquals(expected.onBackground, actual.onBackground)
    assertEquals(expected.surface, actual.surface)
    assertEquals(expected.onSurface, actual.onSurface)
    assertEquals(expected.surfaceContainer, actual.surfaceContainer)
    assertEquals(expected.surfaceContainerHigh, actual.surfaceContainerHigh)
    assertEquals(expected.surfaceContainerHighest, actual.surfaceContainerHighest)
    assertEquals(expected.outline, actual.outline)
    assertEquals(expected.dividerLine, actual.dividerLine)
    assertEquals(expected.sliderKeyPoint, actual.sliderKeyPoint)
    assertEquals(expected.sliderKeyPointForeground, actual.sliderKeyPointForeground)
}

internal fun assertMaterialColorSchemeEqual(expected: ColorScheme, actual: ColorScheme) {
    assertEquals(expected.primary, actual.primary)
    assertEquals(expected.onPrimary, actual.onPrimary)
    assertEquals(expected.primaryContainer, actual.primaryContainer)
    assertEquals(expected.onPrimaryContainer, actual.onPrimaryContainer)
    assertEquals(expected.background, actual.background)
    assertEquals(expected.onBackground, actual.onBackground)
    assertEquals(expected.surface, actual.surface)
    assertEquals(expected.onSurface, actual.onSurface)
    assertEquals(expected.surfaceContainer, actual.surfaceContainer)
    assertEquals(expected.surfaceContainerHigh, actual.surfaceContainerHigh)
    assertEquals(expected.surfaceContainerHighest, actual.surfaceContainerHighest)
    assertEquals(expected.outline, actual.outline)
    assertEquals(expected.outlineVariant, actual.outlineVariant)
}

class BdFunDesignTokensTest {
    private val builtInBrands = listOf(BrandPaletteId.HyperBlue, BrandPaletteId.BiliPink)

    @Test
    fun allEightOrthogonalCombinationsResolveWithoutCrossAxisBleed() {
        val resolved = mutableMapOf<Triple<AppearanceMode, BrandPaletteId, MaterialTier>, BdFunDesignTokens>()
        for (appearance in AppearanceMode.entries) {
            for (brandId in builtInBrands) {
                for (tier in MaterialTier.entries) {
                    val tokens = BrandPaletteRegistry.resolveTokens(appearance, brandId, tier)
                    resolved[Triple(appearance, brandId, tier)] = tokens
                    assertEquals(appearance, tokens.appearance)
                    assertEquals(brandId, tokens.brandId)
                    assertEquals(tier, tokens.materialTier)
                    assertConvenienceGettersMatchBrandRamp(tokens)
                }
            }
        }
        assertEquals(8, resolved.size)
        assertEquals(8, resolved.values.toSet().size)

        for (appearance in AppearanceMode.entries) {
            for (tier in MaterialTier.entries) {
                val blue = resolved.getValue(Triple(appearance, BrandPaletteId.HyperBlue, tier))
                val pink = resolved.getValue(Triple(appearance, BrandPaletteId.BiliPink, tier))
                assertNotEquals(blue.brandCore, pink.brandCore)
                assertNotEquals(blue.brandText, pink.brandText)
                assertNotEquals(blue.brandContainer, pink.brandContainer)
                assertNotEquals(blue.onBrandContainer, pink.onBrandContainer)
                assertNotEquals(blue.neutrals.background, pink.neutrals.background)
                assertNotEquals(blue.neutrals.surfaceContainerHigh, pink.neutrals.surfaceContainerHigh)
                assertNotEquals(blue.previewLightPalette, pink.previewLightPalette)
                assertNotEquals(blue.previewDarkPalette, pink.previewDarkPalette)
            }
        }

        for (brandId in builtInBrands) {
            for (tier in MaterialTier.entries) {
                val light = resolved.getValue(Triple(AppearanceMode.Light, brandId, tier))
                val dark = resolved.getValue(Triple(AppearanceMode.Dark, brandId, tier))
                assertTrue(wcagRelativeLuminance(light.neutrals.background) > 0.7)
                assertTrue(wcagRelativeLuminance(dark.neutrals.background) < 0.05)
                assertNotEquals(light.brandText, dark.brandText)
                assertNotEquals(light.brandContainer, dark.brandContainer)
                assertEquals(light.previewLightPalette, dark.previewLightPalette)
                assertEquals(light.previewDarkPalette, dark.previewDarkPalette)
            }
        }
    }

    @Test
    fun basicMaterialTierZeroesDiffuseGlowAndSoftShadowWhilePreservingBrandAndAppearance() {
        for (appearance in AppearanceMode.entries) {
            for (brandId in builtInBrands) {
                val advanced = BrandPaletteRegistry.resolveTokens(appearance, brandId, MaterialTier.Advanced)
                val basic = BrandPaletteRegistry.resolveTokens(appearance, brandId, MaterialTier.Basic)

                assertNotEquals(Color.Transparent, advanced.brandGlow)
                assertTrue(advanced.brandGlow.alpha > 0f)
                assertNotEquals(Color.Transparent, advanced.material.elevatedSurfaceSoftShadow)
                assertTrue(advanced.material.elevatedSurfaceSoftShadow.alpha > 0f)

                assertEquals(Color.Transparent, basic.brandGlow)
                assertEquals(0f, basic.brandGlow.alpha, 0f)
                assertEquals(Color.Transparent, basic.material.elevatedSurfaceSoftShadow)

                assertEquals(advanced.appearance, basic.appearance)
                assertEquals(advanced.brandId, basic.brandId)
                assertEquals(advanced.neutrals, basic.neutrals)
                assertEquals(advanced.brand.copy(brandGlow = Color.Transparent), basic.brand)
                assertEquals(advanced.previewLightPalette, basic.previewLightPalette)
                assertEquals(advanced.previewDarkPalette, basic.previewDarkPalette)
            }
        }
    }

    @Test
    fun storedStyleOverloadAndUnknownStyleFallbackMatchCanonicalAxisResolver() {
        val stylePairs = listOf(
            BdFunPalette.StyleHyperBlue to BrandPaletteId.HyperBlue,
            BdFunPalette.StyleBiliPink to BrandPaletteId.BiliPink,
            99 to BrandPaletteId.HyperBlue,
        )
        for ((style, expectedBrand) in stylePairs) {
            for (dark in listOf(false, true)) {
                val expectedAppearance = AppearanceMode.fromDark(dark)
                assertEquals(dark, expectedAppearance.isDark)
                for (tier in MaterialTier.entries) {
                    val byStyle = BrandPaletteRegistry.resolveTokens(dark, style, tier)
                    val byId = BrandPaletteRegistry.resolveTokens(expectedAppearance, expectedBrand, tier)
                    assertEquals(byId, byStyle)
                }
            }
        }
        assertEquals(BrandPaletteId.HyperBlue, BrandPaletteRegistry.resolve(BrandPaletteId("unknown_brand")).id)
    }

    @Test
    fun allBuiltInBrandTextAndContainerPairsMeetWcag21AaContrast() {
        assertEquals(21.0, wcagContrastRatio(Color.Black, Color.White), 0.01)
        assertEquals(1.0, wcagContrastRatio(Color.White, Color.White), 0.001)

        for (brandId in builtInBrands) {
            for (appearance in AppearanceMode.entries) {
                val tokens = BrandPaletteRegistry.resolveTokens(appearance, brandId, MaterialTier.Advanced)
                val tag = "${brandId.key}/${appearance.name}"

                assertWcagAa("$tag brandText on surfaceContainer", tokens.brandText, tokens.neutrals.surfaceContainer)
                assertWcagAa("$tag brandText on background", tokens.brandText, tokens.neutrals.background)
                assertWcagAa("$tag brandText on surfaceContainerHigh", tokens.brandText, tokens.neutrals.surfaceContainerHigh)
                assertWcagAa("$tag onBrandContainer on brandContainer", tokens.onBrandContainer, tokens.brandContainer)
                assertWcagAa("$tag textPrimary on surfaceContainer", tokens.neutrals.textPrimary, tokens.neutrals.surfaceContainer)
                assertWcagAa("$tag textPrimary on background", tokens.neutrals.textPrimary, tokens.neutrals.background)
                assertWcagAa("$tag textSecondary on surfaceContainer", tokens.neutrals.textSecondary, tokens.neutrals.surfaceContainer)
                assertWcagAa("$tag textSecondary on background", tokens.neutrals.textSecondary, tokens.neutrals.background)

                val miuix = if (appearance.isDark) hyperDarkColors(brandId) else hyperLightColors(brandId)
                assertWcagAa("$tag miuix onPrimaryContainer on primaryContainer", miuix.onPrimaryContainer, miuix.primaryContainer)
                assertWcagAa("$tag miuix onBackground on background", miuix.onBackground, miuix.background)
                assertWcagAa("$tag miuix onSurface on surfaceContainer", miuix.onSurface, miuix.surfaceContainer)
            }
        }
    }

    private fun assertConvenienceGettersMatchBrandRamp(tokens: BdFunDesignTokens) {
        assertEquals(tokens.brand.brandCore, tokens.brandCore)
        assertEquals(tokens.brand.brandText, tokens.brandText)
        assertEquals(tokens.brand.brandGradientStart, tokens.brandGradientStart)
        assertEquals(tokens.brand.brandGradientMid, tokens.brandGradientMid)
        assertEquals(tokens.brand.brandGradientEnd, tokens.brandGradientEnd)
        assertEquals(tokens.brand.brandContainer, tokens.brandContainer)
        assertEquals(tokens.brand.onBrandContainer, tokens.onBrandContainer)
        assertEquals(tokens.brand.brandGlow, tokens.brandGlow)
    }
}

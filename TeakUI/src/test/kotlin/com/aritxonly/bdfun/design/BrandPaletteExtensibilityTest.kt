package com.aritxonly.bdfun.design

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BrandPaletteExtensibilityTest {
    private val jadeId = BrandPaletteId("jade_green_test")
    private val jadeStoredStyle = 2

    @Test
    fun thirdBrandRegistrationCompletesAllTokenAndMiuixSlotsWithoutBusinessCodeChanges() {
        val jade = buildJadeGreenDefinition()
        val baselineIds = BrandPaletteRegistry.registeredIds()

        BrandPaletteRegistry.withTemporaryBrand(jade) { registered ->
            assertEquals(jadeId, registered.id)
            assertTrue(jadeId in BrandPaletteRegistry.registeredIds())
            assertEquals(jadeId, BrandPaletteRegistry.fromStoredStyle(jadeStoredStyle).id)
            assertEquals(Color(0xFFF2F6F4), BdFunPalette.pageBackground(dark = false, style = jadeStoredStyle))
            assertEquals(Color(0xFF0D1210), BdFunPalette.pageBackground(dark = true, style = jadeStoredStyle))

            for (appearance in AppearanceMode.entries) {
                val advanced = BrandPaletteRegistry.resolveTokens(appearance, jadeId, MaterialTier.Advanced)
                val basic = BrandPaletteRegistry.resolveTokens(appearance, jadeId, MaterialTier.Basic)

                assertAllSlotsSpecified(advanced)
                assertAllSlotsSpecified(basic)
                assertEquals(basic, BrandPaletteRegistry.resolveTokens(appearance.isDark, jadeStoredStyle, MaterialTier.Basic))
                assertNotEquals(Color.Transparent, advanced.brandGlow)
                assertTrue(advanced.brandGlow.alpha > 0f)
                assertEquals(Color.Transparent, basic.brandGlow)
                assertEquals(Color.Transparent, basic.material.elevatedSurfaceSoftShadow)

                assertZeroBuiltInLeak(advanced, appearance)
                assertJadeWcagAa(advanced, appearance)
            }

            assertMiuixAndMaterial3SchemesMatchJade(jade)
        }

        assertEquals(baselineIds, BrandPaletteRegistry.registeredIds())
        assertEquals(BrandPaletteId.HyperBlue, BrandPaletteRegistry.resolve(jadeId).id)
        assertEquals(BrandPaletteId.HyperBlue, BrandPaletteRegistry.fromStoredStyle(jadeStoredStyle).id)
    }

    @Test
    fun builtInBrandsCannotBeUnregisteredAndTemporaryBrandCleansUpOnFailure() {
        assertFalse(BrandPaletteRegistry.unregister(BrandPaletteId.HyperBlue))
        assertFalse(BrandPaletteRegistry.unregister(BrandPaletteId.BiliPink))
        assertFalse(BrandPaletteRegistry.unregister(BrandPaletteId("non_existent_brand")))
        assertTrue(BrandPaletteId.HyperBlue in BrandPaletteRegistry.registeredIds())
        assertTrue(BrandPaletteId.BiliPink in BrandPaletteRegistry.registeredIds())

        val jade = buildJadeGreenDefinition()
        val caught = runCatching {
            BrandPaletteRegistry.withTemporaryBrand(jade) {
                assertTrue(jadeId in BrandPaletteRegistry.registeredIds())
                error("simulated test failure")
            }
        }
        assertTrue(caught.isFailure)
        assertFalse(jadeId in BrandPaletteRegistry.registeredIds())
    }

    private fun assertMiuixAndMaterial3SchemesMatchJade(jade: BrandPaletteDefinition) {
        val lightById = hyperLightColors(jadeId)
        val lightByStyle = hyperLightColors(jadeStoredStyle)
        val darkById = hyperDarkColors(jadeId)
        val darkByStyle = hyperDarkColors(jadeStoredStyle)

        assertMiuixColorsEqual(lightById, lightByStyle)
        assertMiuixColorsEqual(darkById, darkByStyle)
        assertEquals(jade.light.brand.brandCore, lightById.primary)
        assertEquals(jade.light.brand.brandContainer, lightById.primaryContainer)
        assertEquals(jade.light.brand.onBrandContainer, lightById.onPrimaryContainer)
        assertEquals(jade.light.neutrals.background, lightById.background)
        assertEquals(jade.light.neutrals.surfaceContainer, lightById.surfaceContainer)

        assertEquals(jade.dark.brand.brandCore, darkById.primary)
        assertEquals(jade.dark.brand.brandContainer, darkById.primaryContainer)
        assertEquals(jade.dark.brand.onBrandContainer, darkById.onPrimaryContainer)
        assertEquals(jade.dark.neutrals.background, darkById.background)
        assertEquals(jade.dark.neutrals.surfaceContainer, darkById.surfaceContainer)

        val matLight = appMaterialColors(dark = false, brandId = jadeId)
        val matDark = appMaterialColors(dark = true, brandId = jadeId)
        assertMaterialColorSchemeEqual(matLight, appMaterialColors(dark = false, style = jadeStoredStyle))
        assertMaterialColorSchemeEqual(matDark, appMaterialColors(dark = true, style = jadeStoredStyle))
        assertEquals(jade.light.brand.brandCore, matLight.primary)
        assertEquals(jade.dark.brand.brandCore, matDark.primary)
        assertEquals(jade.light.neutrals.background, matLight.background)
        assertEquals(jade.dark.neutrals.background, matDark.background)

        assertWcagAa("jade light miuix onPrimaryContainer", lightById.onPrimaryContainer, lightById.primaryContainer)
        assertWcagAa("jade dark miuix onPrimaryContainer", darkById.onPrimaryContainer, darkById.primaryContainer)
    }

    private fun assertZeroBuiltInLeak(tokens: BdFunDesignTokens, appearance: AppearanceMode) {
        val blue = BrandPaletteRegistry.resolveTokens(appearance, BrandPaletteId.HyperBlue, tokens.materialTier)
        val pink = BrandPaletteRegistry.resolveTokens(appearance, BrandPaletteId.BiliPink, tokens.materialTier)
        listOf(blue, pink).forEach { builtIn ->
            assertNotEquals(builtIn.brandCore, tokens.brandCore)
            assertNotEquals(builtIn.brandText, tokens.brandText)
            assertNotEquals(builtIn.brandContainer, tokens.brandContainer)
            assertNotEquals(builtIn.onBrandContainer, tokens.onBrandContainer)
            assertNotEquals(builtIn.neutrals.background, tokens.neutrals.background)
        }
    }

    private fun assertJadeWcagAa(tokens: BdFunDesignTokens, appearance: AppearanceMode) {
        val tag = "jade/${appearance.name}"
        assertWcagAa("$tag brandText on surfaceContainer", tokens.brandText, tokens.neutrals.surfaceContainer)
        assertWcagAa("$tag brandText on background", tokens.brandText, tokens.neutrals.background)
        assertWcagAa("$tag brandText on surfaceContainerHigh", tokens.brandText, tokens.neutrals.surfaceContainerHigh)
        assertWcagAa("$tag onBrandContainer on brandContainer", tokens.onBrandContainer, tokens.brandContainer)
        assertWcagAa("$tag textPrimary on surfaceContainer", tokens.neutrals.textPrimary, tokens.neutrals.surfaceContainer)
        assertWcagAa("$tag textPrimary on background", tokens.neutrals.textPrimary, tokens.neutrals.background)
        assertWcagAa("$tag textSecondary on surfaceContainer", tokens.neutrals.textSecondary, tokens.neutrals.surfaceContainer)
        assertWcagAa("$tag textSecondary on background", tokens.neutrals.textSecondary, tokens.neutrals.background)
    }

    private fun assertAllSlotsSpecified(tokens: BdFunDesignTokens) {
        val colors = listOf(
            tokens.brand.brandCore,
            tokens.brand.brandText,
            tokens.brand.brandGradientStart,
            tokens.brand.brandGradientMid,
            tokens.brand.brandGradientEnd,
            tokens.brand.brandContainer,
            tokens.brand.onBrandContainer,
            tokens.brand.brandGlow,
            tokens.neutrals.background,
            tokens.neutrals.surfaceContainer,
            tokens.neutrals.surfaceContainerHigh,
            tokens.neutrals.surfaceContainerHighest,
            tokens.neutrals.textPrimary,
            tokens.neutrals.textSecondary,
            tokens.neutrals.textTertiary,
            tokens.neutrals.outline,
            tokens.neutrals.dividerLine,
            tokens.neutrals.secondaryControl,
            tokens.neutrals.disabledControl,
            tokens.material.floatingBarGlassScrim,
            tokens.material.floatingBarFallbackSurface,
            tokens.material.floatingBarFallbackBorder,
            tokens.material.elevatedSurfaceAoShadow,
            tokens.material.elevatedSurfaceSoftShadow,
            tokens.material.segmentedTrack,
            tokens.material.segmentedThumb,
            tokens.material.segmentedThumbShadow,
            tokens.previewLightPalette.backgroundStart,
            tokens.previewLightPalette.backgroundEnd,
            tokens.previewLightPalette.cardSurface,
            tokens.previewLightPalette.accentBarPrimary,
            tokens.previewLightPalette.accentBarSecondary,
            tokens.previewDarkPalette.backgroundStart,
            tokens.previewDarkPalette.backgroundEnd,
            tokens.previewDarkPalette.cardSurface,
            tokens.previewDarkPalette.accentBarPrimary,
            tokens.previewDarkPalette.accentBarSecondary,
        )
        colors.forEach { assertNotEquals(Color.Unspecified, it) }
        assertTrue(tokens.material.coverBottomScrim.isNotEmpty())
        tokens.material.coverBottomScrim.forEach { assertNotEquals(Color.Unspecified, it) }
    }

    private fun buildJadeGreenDefinition(): BrandPaletteDefinition = BrandPaletteDefinition(
        id = jadeId,
        displayName = "JadeGreen",
        storedStyle = jadeStoredStyle,
        light = buildJadeLightMode(),
        dark = buildJadeDarkMode(),
    )

    private fun buildJadeLightMode(): BrandModePalette {
        val coverScrim = listOf(Color(0x00000000), Color(0x5C000000), Color(0xC7000000))
        val advanced = MaterialTokens(
            floatingBarGlassScrim = Color(0x9EF6FDFA),
            floatingBarFallbackSurface = Color(0xF7FFFFFF),
            floatingBarFallbackBorder = Color(0x1A122A20),
            elevatedSurfaceAoShadow = Color(0x1F0E3024),
            elevatedSurfaceSoftShadow = Color(0x330E3024),
            coverBottomScrim = coverScrim,
            segmentedTrack = Color(0xFFE0EAE5),
            segmentedThumb = Color(0xFFFFFFFF),
            segmentedThumbShadow = Color(0x1F0E3024),
        )
        return BrandModePalette(
            brand = BrandRampTokens(
                brandCore = Color(0xFF22B583),
                brandText = Color(0xFF147A59),
                brandGradientStart = Color(0xFF57E0B1),
                brandGradientMid = Color(0xFF22B583),
                brandGradientEnd = Color(0xFF128A62),
                brandContainer = Color(0xFFE6F7F1),
                onBrandContainer = Color(0xFF0E6B4D),
                brandGlow = Color(0x7A149E70),
            ),
            controls = BrandControlTokens(
                disabledPrimary = Color(0xFFBFE9DA),
                disabledOnPrimary = Color(0xFFF2FCF8),
                disabledPrimaryButton = Color(0xFFBFE9DA),
                disabledPrimarySlider = Color(0xFFB2E4D2),
                sliderKeyPoint = Color(0xFF128A62),
            ),
            neutrals = NeutralSurfaceTokens(
                background = Color(0xFFF2F6F4),
                surfaceContainer = Color(0xFFFFFFFF),
                surfaceContainerHigh = Color(0xFFE7EFEA),
                surfaceContainerHighest = Color(0xFFD9E5DF),
                textPrimary = Color(0xFF121A17),
                textSecondary = Color(0xFF5C6E66),
                textTertiary = Color(0xFF75877F),
                outline = Color(0xFFD9E6DF),
                dividerLine = Color(0xFFE3ECE7),
                secondaryControl = Color(0xFFE0EAE5),
                disabledControl = Color(0xFFECF2EF),
            ),
            advancedMaterial = advanced,
            basicMaterial = advanced.copy(
                elevatedSurfaceAoShadow = Color(0x140E3024),
                elevatedSurfaceSoftShadow = Color.Transparent,
                segmentedThumbShadow = Color(0x14000000),
            ),
            preview = ThemePreviewPalette(
                backgroundStart = Color(0xFFEAF7F2),
                backgroundEnd = Color(0xFFD4EEE4),
                cardSurface = Color(0xFFFFFFFF),
                accentBarPrimary = Color(0xFF8ACCB4),
                accentBarSecondary = Color(0xFFC7E8DC),
            ),
        )
    }

    private fun buildJadeDarkMode(): BrandModePalette {
        val coverScrim = listOf(Color(0x00000000), Color(0x5C000000), Color(0xC7000000))
        val advanced = MaterialTokens(
            floatingBarGlassScrim = Color(0x8A151E1B),
            floatingBarFallbackSurface = Color(0xF71A201E),
            floatingBarFallbackBorder = Color(0x1CE8FFF6),
            elevatedSurfaceAoShadow = Color(0x9E000000),
            elevatedSurfaceSoftShadow = Color(0xBD000000),
            coverBottomScrim = coverScrim,
            segmentedTrack = Color(0xFF131917),
            segmentedThumb = Color(0xFF2B3833),
            segmentedThumbShadow = Color(0x73000000),
        )
        return BrandModePalette(
            brand = BrandRampTokens(
                brandCore = Color(0xFF3DC496),
                brandText = Color(0xFF5CD6AB),
                brandGradientStart = Color(0xFF64E3B7),
                brandGradientMid = Color(0xFF39BE90),
                brandGradientEnd = Color(0xFF1D8F69),
                brandContainer = Color(0xFF1C362D),
                onBrandContainer = Color(0xFF95EBD0),
                brandGlow = Color(0x7A3DC496),
            ),
            controls = BrandControlTokens(
                disabledPrimary = Color(0xFF214237),
                disabledOnPrimary = Color(0xFF7AAFA0),
                disabledPrimaryButton = Color(0xFF214237),
                disabledPrimarySlider = Color(0xFF2C5749),
                sliderKeyPoint = Color(0xFF1D8F69),
            ),
            neutrals = NeutralSurfaceTokens(
                background = Color(0xFF0D1210),
                surfaceContainer = Color(0xFF1A201E),
                surfaceContainerHigh = Color(0xFF252E2B),
                surfaceContainerHighest = Color(0xFF313D39),
                textPrimary = Color(0xFFEFF6F3),
                textSecondary = Color(0xFF889A92),
                textTertiary = Color(0xFF7A8C84),
                outline = Color(0xFF2C3834),
                dividerLine = Color(0xFF232C29),
                secondaryControl = Color(0xFF2E3B36),
                disabledControl = Color(0xFF222A27),
            ),
            advancedMaterial = advanced,
            basicMaterial = advanced.copy(
                elevatedSurfaceAoShadow = Color(0x57000000),
                elevatedSurfaceSoftShadow = Color.Transparent,
                segmentedThumbShadow = Color(0x33000000),
            ),
            preview = ThemePreviewPalette(
                backgroundStart = Color(0xFF182B24),
                backgroundEnd = Color(0xFF101B17),
                cardSurface = Color(0xFF213830),
                accentBarPrimary = Color(0xFF63A18B),
                accentBarSecondary = Color(0xFF3B6254),
            ),
        )
    }
}

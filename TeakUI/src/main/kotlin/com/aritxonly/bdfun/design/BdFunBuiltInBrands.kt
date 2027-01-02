package com.aritxonly.bdfun.design

import androidx.compose.ui.graphics.Color

private val DefaultCoverBottomScrim = listOf(
    Color(0x00000000),
    Color(0x5C000000),
    Color(0xC7000000),
)

internal val HyperBlueBrandDefinition = BrandPaletteDefinition(
    id = BrandPaletteId.HyperBlue,
    displayName = "澎湃蓝",
    storedStyle = BdFunPalette.StyleHyperBlue,
    light = hyperBlueLightPalette(),
    dark = hyperBlueDarkPalette(),
)

internal val BiliPinkBrandDefinition = BrandPaletteDefinition(
    id = BrandPaletteId.BiliPink,
    displayName = "哔哩粉",
    storedStyle = BdFunPalette.StyleBiliPink,
    light = biliPinkLightPalette(),
    dark = biliPinkDarkPalette(),
)

private fun hyperBlueLightPalette(): BrandModePalette {
    val advanced = MaterialTokens(
        floatingBarGlassScrim = Color(0x9EF8FAFF),
        floatingBarFallbackSurface = Color(0xF7FFFFFF),
        floatingBarFallbackBorder = Color(0x1A131C30),
        elevatedSurfaceAoShadow = Color(0x1F0F172A),
        elevatedSurfaceSoftShadow = Color(0x330F172A),
        coverBottomScrim = DefaultCoverBottomScrim,
        segmentedTrack = Color(0xFFE1E7F2),
        segmentedThumb = Color(0xFFFFFFFF),
        segmentedThumbShadow = Color(0x21122042),
    )
    return BrandModePalette(
        brand = BrandRampTokens(
            brandCore = Color(0xFF4A80F7),
            brandText = Color(0xFF2B60D8),
            brandGradientStart = Color(0xFF76A7FF),
            brandGradientMid = Color(0xFF4A80F7),
            brandGradientEnd = Color(0xFF2A5EE0),
            brandContainer = Color(0xFFEAF1FE),
            onBrandContainer = Color(0xFF2454C4),
            brandGlow = Color(0x80306CF0),
        ),
        controls = BrandControlTokens(
            disabledPrimary = Color(0xFFC7DAFD),
            disabledOnPrimary = Color(0xFFF5F8FF),
            disabledPrimaryButton = Color(0xFFC7DAFD),
            disabledPrimarySlider = Color(0xFFBBD2FB),
            sliderKeyPoint = Color(0xFF7AA3FA),
        ),
        neutrals = NeutralSurfaceTokens(
            background = Color(0xFFF1F4F9),
            surfaceContainer = Color(0xFFFFFFFF),
            surfaceContainerHigh = Color(0xFFE8EDF6),
            surfaceContainerHighest = Color(0xFFDCE3F0),
            textPrimary = Color(0xFF13161D),
            textSecondary = Color(0xFF667084),
            textTertiary = Color(0xFF7E889C),
            outline = Color(0xFFDDE4F0),
            dividerLine = Color(0xFFE4EAF4),
            secondaryControl = Color(0xFFE1E7F2),
            disabledControl = Color(0xFFECF0F7),
        ),
        advancedMaterial = advanced,
        basicMaterial = advanced.copy(
            elevatedSurfaceAoShadow = Color(0x140F172A),
            elevatedSurfaceSoftShadow = Color.Transparent,
            segmentedThumbShadow = Color(0x14000000),
        ),
        preview = ThemePreviewPalette(
            backgroundStart = Color(0xFFEDF2FD),
            backgroundEnd = Color(0xFFD6E4FC),
            cardSurface = Color(0xFFFFFFFF),
            accentBarPrimary = Color(0xFF92ACE4),
            accentBarSecondary = Color(0xFFCDDCF7),
        ),
    )
}

private fun hyperBlueDarkPalette(): BrandModePalette {
    val advanced = MaterialTokens(
        floatingBarGlassScrim = Color(0x8A161A24),
        floatingBarFallbackSurface = Color(0xF71B1E24),
        floatingBarFallbackBorder = Color(0x1CEBF2FF),
        elevatedSurfaceAoShadow = Color(0x9E000000),
        elevatedSurfaceSoftShadow = Color(0xBD000000),
        coverBottomScrim = DefaultCoverBottomScrim,
        segmentedTrack = Color(0xFF14181F),
        segmentedThumb = Color(0xFF2E3442),
        segmentedThumbShadow = Color(0x73000000),
    )
    return BrandModePalette(
        brand = BrandRampTokens(
            brandCore = Color(0xFF6492FA),
            brandText = Color(0xFF7DA7FF),
            brandGradientStart = Color(0xFF82ACFF),
            brandGradientMid = Color(0xFF5B8BF7),
            brandGradientEnd = Color(0xFF3869DF),
            brandContainer = Color(0xFF1F2B42),
            onBrandContainer = Color(0xFFA4C2FF),
            brandGlow = Color(0x85588AFA),
        ),
        controls = BrandControlTokens(
            disabledPrimary = Color(0xFF263759),
            disabledOnPrimary = Color(0xFF7C94C4),
            disabledPrimaryButton = Color(0xFF263759),
            disabledPrimarySlider = Color(0xFF334B78),
            sliderKeyPoint = Color(0xFF3869DF),
        ),
        neutrals = NeutralSurfaceTokens(
            background = Color(0xFF0D1015),
            surfaceContainer = Color(0xFF1B1E24),
            surfaceContainerHigh = Color(0xFF272C36),
            surfaceContainerHighest = Color(0xFF343A46),
            textPrimary = Color(0xFFF0F3F8),
            textSecondary = Color(0xFF8B93A3),
            textTertiary = Color(0xFF7E8799),
            outline = Color(0xFF2E3440),
            dividerLine = Color(0xFF252A34),
            secondaryControl = Color(0xFF323845),
            disabledControl = Color(0xFF242933),
        ),
        advancedMaterial = advanced,
        basicMaterial = advanced.copy(
            elevatedSurfaceAoShadow = Color(0x57000000),
            elevatedSurfaceSoftShadow = Color.Transparent,
            segmentedThumbShadow = Color(0x33000000),
        ),
        preview = ThemePreviewPalette(
            backgroundStart = Color(0xFF1B2436),
            backgroundEnd = Color(0xFF111621),
            cardSurface = Color(0xFF253044),
            accentBarPrimary = Color(0xFF6A7FA8),
            accentBarSecondary = Color(0xFF42506B),
        ),
    )
}

private fun biliPinkLightPalette(): BrandModePalette {
    val advanced = MaterialTokens(
        floatingBarGlassScrim = Color(0xA3FFF8FB),
        floatingBarFallbackSurface = Color(0xF7FFFFFF),
        floatingBarFallbackBorder = Color(0x1A2A141E),
        elevatedSurfaceAoShadow = Color(0x1F2A141E),
        elevatedSurfaceSoftShadow = Color(0x332A141E),
        coverBottomScrim = DefaultCoverBottomScrim,
        segmentedTrack = Color(0xFFEAE2E6),
        segmentedThumb = Color(0xFFFFFFFF),
        segmentedThumbShadow = Color(0x1F381422),
    )
    return BrandModePalette(
        brand = BrandRampTokens(
            brandCore = Color(0xFFFB7299),
            brandText = Color(0xFFBD2E59),
            brandGradientStart = Color(0xFFFF92B3),
            brandGradientMid = Color(0xFFFA6B95),
            brandGradientEnd = Color(0xFFD63B6B),
            brandContainer = Color(0xFFFCEBF0),
            onBrandContainer = Color(0xFFB82D57),
            brandGlow = Color(0x80EC4A7C),
        ),
        controls = BrandControlTokens(
            disabledPrimary = Color(0xFFE9C9D3),
            disabledOnPrimary = Color(0xFF9C5D70),
            disabledPrimaryButton = Color(0xFFE9C9D3),
            disabledPrimarySlider = Color(0xFFE9C9D3),
            sliderKeyPoint = Color(0xFFD63B6B),
        ),
        neutrals = NeutralSurfaceTokens(
            background = Color(0xFFF7F3F5),
            surfaceContainer = Color(0xFFFFFFFF),
            surfaceContainerHigh = Color(0xFFF0E9EC),
            surfaceContainerHighest = Color(0xFFE5DCE0),
            textPrimary = Color(0xFF1B1417),
            textSecondary = Color(0xFF75686D),
            textTertiary = Color(0xFF8C7E84),
            outline = Color(0xFFE8DFE3),
            dividerLine = Color(0xFFEFE7EA),
            secondaryControl = Color(0xFFEAE2E6),
            disabledControl = Color(0xFFF2ECEF),
        ),
        advancedMaterial = advanced,
        basicMaterial = advanced.copy(
            elevatedSurfaceAoShadow = Color(0x142A141E),
            elevatedSurfaceSoftShadow = Color.Transparent,
            segmentedThumbShadow = Color(0x14000000),
        ),
        preview = ThemePreviewPalette(
            backgroundStart = Color(0xFFFDF0F4),
            backgroundEnd = Color(0xFFF9DCE5),
            cardSurface = Color(0xFFFFFFFF),
            accentBarPrimary = Color(0xFFE29BB2),
            accentBarSecondary = Color(0xFFF3CEDB),
        ),
    )
}

private fun biliPinkDarkPalette(): BrandModePalette {
    val advanced = MaterialTokens(
        floatingBarGlassScrim = Color(0x8F20181C),
        floatingBarFallbackSurface = Color(0xF7201C1E),
        floatingBarFallbackBorder = Color(0x1CFFEEF4),
        elevatedSurfaceAoShadow = Color(0x9E000000),
        elevatedSurfaceSoftShadow = Color(0xBD000000),
        coverBottomScrim = DefaultCoverBottomScrim,
        segmentedTrack = Color(0xFF181416),
        segmentedThumb = Color(0xFF342C30),
        segmentedThumbShadow = Color(0x75000000),
    )
    return BrandModePalette(
        brand = BrandRampTokens(
            brandCore = Color(0xFFEB6E94),
            brandText = Color(0xFFF584A6),
            brandGradientStart = Color(0xFFFA8CAE),
            brandGradientMid = Color(0xFFE6678E),
            brandGradientEnd = Color(0xFFC2406A),
            brandContainer = Color(0xFF3A222A),
            onBrandContainer = Color(0xFFFFB0C7),
            brandGlow = Color(0x80EB6E94),
        ),
        controls = BrandControlTokens(
            disabledPrimary = Color(0xFF3E2930),
            disabledOnPrimary = Color(0xFFB38B97),
            disabledPrimaryButton = Color(0xFF3E2930),
            disabledPrimarySlider = Color(0xFF5A3541),
            sliderKeyPoint = Color(0xFFC2406A),
        ),
        neutrals = NeutralSurfaceTokens(
            background = Color(0xFF120F11),
            surfaceContainer = Color(0xFF201C1E),
            surfaceContainerHigh = Color(0xFF2D272A),
            surfaceContainerHighest = Color(0xFF3A3236),
            textPrimary = Color(0xFFF6F1F3),
            textSecondary = Color(0xFF9B8F94),
            textTertiary = Color(0xFF8D8086),
            outline = Color(0xFF362F33),
            dividerLine = Color(0xFF2B2528),
            secondaryControl = Color(0xFF383034),
            disabledControl = Color(0xFF2A2427),
        ),
        advancedMaterial = advanced,
        basicMaterial = advanced.copy(
            elevatedSurfaceAoShadow = Color(0x57000000),
            elevatedSurfaceSoftShadow = Color.Transparent,
            segmentedThumbShadow = Color(0x33000000),
        ),
        preview = ThemePreviewPalette(
            backgroundStart = Color(0xFF2C1D24),
            backgroundEnd = Color(0xFF191216),
            cardSurface = Color(0xFF38262E),
            accentBarPrimary = Color(0xFFB27A8D),
            accentBarSecondary = Color(0xFF6B4955),
        ),
    )
}

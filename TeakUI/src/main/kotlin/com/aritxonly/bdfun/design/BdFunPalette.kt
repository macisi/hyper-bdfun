package com.aritxonly.bdfun.design

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import top.yukonga.miuix.kmp.theme.Colors
import top.yukonga.miuix.kmp.theme.darkColorScheme as miuixDarkColorScheme
import top.yukonga.miuix.kmp.theme.lightColorScheme as miuixLightColorScheme

/**
 * bdFun 品牌色板兼容门面：底层全部由 `BrandPaletteRegistry` 驱动，
 * 同时保留全部既有常量与辅助函数以确保向后兼容。
 */
object BdFunPalette {
    const val StyleHyperBlue = 0
    const val StyleBiliPink = 1

    val DarkInk = Color(0xFF141414)

    val HyperBlueLight = Color(0xFF4A80F7)
    val HyperBlueLightDeep = Color(0xFF346CE6)
    val HyperBlueDark = Color(0xFF5786F7)
    val HyperBlueDarkDeep = Color(0xFF4072E8)

    val BiliPink = Color(0xFFFB7299)
    val BiliPinkDeep = Color(0xFFE05A82)
    val BiliPinkDark = Color(0xFFF06D93)
    val BiliPinkDarkDeep = Color(0xFFD9587E)

    fun isBiliPink(style: Int): Boolean = style == StyleBiliPink

    fun brand(style: Int, dark: Boolean = false): Color = when (val def = BrandPaletteRegistry.fromStoredStyle(style)) {
        HyperBlueBrandDefinition -> if (dark) HyperBlueDark else HyperBlueLight
        BiliPinkBrandDefinition -> if (dark) BiliPinkDark else BiliPink
        else -> (if (dark) def.dark else def.light).brand.brandCore
    }

    fun brandDeep(style: Int, dark: Boolean = false): Color = when (val def = BrandPaletteRegistry.fromStoredStyle(style)) {
        HyperBlueBrandDefinition -> if (dark) HyperBlueDarkDeep else HyperBlueLightDeep
        BiliPinkBrandDefinition -> if (dark) BiliPinkDarkDeep else BiliPinkDeep
        else -> (if (dark) def.dark else def.light).brand.brandGradientEnd
    }

    fun pageBackground(dark: Boolean, style: Int = StyleHyperBlue): Color =
        pageBackground(dark, BrandPaletteRegistry.fromStoredStyle(style).id)

    fun pageBackground(dark: Boolean, brandId: BrandPaletteId): Color {
        val definition = BrandPaletteRegistry.resolve(brandId)
        return (if (dark) definition.dark else definition.light).neutrals.background
    }
}

/** 浅色主题 Miuix 色板：按持久化 `style` 解析至 `BrandPaletteRegistry`。 */
fun hyperLightColors(style: Int = BdFunPalette.StyleHyperBlue): Colors =
    hyperLightColors(BrandPaletteRegistry.fromStoredStyle(style).id)

/** 浅色主题 Miuix 色板：完整映射方案 A 有色中性与四级品牌色槽位，杜绝硬编码分支与默认蓝泄漏。 */
fun hyperLightColors(brandId: BrandPaletteId): Colors {
    val mode = BrandPaletteRegistry.resolve(brandId).light
    val brand = mode.brand
    val controls = mode.controls
    val neutrals = mode.neutrals
    return miuixLightColorScheme(
        primary = brand.brandCore,
        onPrimary = controls.onPrimary,
        primaryVariant = brand.brandGradientEnd,
        onPrimaryVariant = controls.onPrimary,
        disabledPrimary = controls.disabledPrimary,
        disabledOnPrimary = controls.disabledOnPrimary,
        disabledPrimaryButton = controls.disabledPrimaryButton,
        disabledOnPrimaryButton = controls.disabledOnPrimary,
        disabledPrimarySlider = controls.disabledPrimarySlider,
        primaryContainer = brand.brandContainer,
        onPrimaryContainer = brand.onBrandContainer,
        secondary = neutrals.secondaryControl,
        onSecondary = controls.onPrimary,
        secondaryVariant = neutrals.surfaceContainerHigh,
        onSecondaryVariant = neutrals.textPrimary,
        disabledSecondary = neutrals.disabledControl,
        disabledOnSecondary = neutrals.textTertiary,
        disabledSecondaryVariant = neutrals.disabledControl,
        disabledOnSecondaryVariant = neutrals.textTertiary,
        background = neutrals.background,
        onBackground = neutrals.textPrimary,
        onBackgroundVariant = neutrals.textSecondary,
        surface = neutrals.background,
        onSurface = neutrals.textPrimary,
        surfaceVariant = neutrals.surfaceContainerHigh,
        onSurfaceSecondary = neutrals.textPrimary.copy(alpha = 0.78f),
        onSurfaceVariantSummary = neutrals.textSecondary,
        onSurfaceVariantActions = neutrals.textTertiary,
        disabledOnSurface = neutrals.textSecondary.copy(alpha = 0.45f),
        surfaceContainer = neutrals.surfaceContainer,
        onSurfaceContainer = neutrals.textPrimary,
        onSurfaceContainerVariant = neutrals.textSecondary,
        surfaceContainerHigh = neutrals.surfaceContainerHigh,
        onSurfaceContainerHigh = neutrals.textPrimary,
        surfaceContainerHighest = neutrals.surfaceContainerHighest,
        onSurfaceContainerHighest = neutrals.textPrimary,
        outline = neutrals.outline,
        dividerLine = neutrals.dividerLine,
        sliderKeyPoint = controls.sliderKeyPoint,
        sliderKeyPointForeground = brand.brandCore,
        sliderBackground = neutrals.dividerLine,
    )
}

/** 深色主题 Miuix 色板：按持久化 `style` 解析至 `BrandPaletteRegistry`。 */
fun hyperDarkColors(style: Int = BdFunPalette.StyleHyperBlue): Colors =
    hyperDarkColors(BrandPaletteRegistry.fromStoredStyle(style).id)

/** 深色主题 Miuix 色板：完整映射方案 A 暗夜中性与四级品牌色槽位，确保任意已注册品牌对比度与层级统一。 */
fun hyperDarkColors(brandId: BrandPaletteId): Colors {
    val mode = BrandPaletteRegistry.resolve(brandId).dark
    val brand = mode.brand
    val controls = mode.controls
    val neutrals = mode.neutrals
    return miuixDarkColorScheme(
        primary = brand.brandCore,
        onPrimary = controls.onPrimary,
        primaryVariant = brand.brandGradientEnd,
        onPrimaryVariant = controls.onPrimary,
        disabledPrimary = controls.disabledPrimary,
        disabledOnPrimary = controls.disabledOnPrimary,
        disabledPrimaryButton = controls.disabledPrimaryButton,
        disabledOnPrimaryButton = controls.disabledOnPrimary,
        disabledPrimarySlider = controls.disabledPrimarySlider,
        primaryContainer = brand.brandContainer,
        onPrimaryContainer = brand.onBrandContainer,
        secondary = neutrals.secondaryControl,
        onSecondary = neutrals.textPrimary,
        secondaryVariant = neutrals.surfaceContainerHigh,
        onSecondaryVariant = neutrals.textPrimary,
        disabledSecondary = neutrals.disabledControl,
        disabledOnSecondary = neutrals.textTertiary,
        disabledSecondaryVariant = neutrals.disabledControl,
        disabledOnSecondaryVariant = neutrals.textTertiary,
        background = neutrals.background,
        onBackground = neutrals.textPrimary,
        onBackgroundVariant = neutrals.textSecondary,
        surface = neutrals.background,
        onSurface = neutrals.textPrimary,
        surfaceVariant = neutrals.surfaceContainerHigh,
        onSurfaceSecondary = neutrals.textPrimary.copy(alpha = 0.80f),
        onSurfaceVariantSummary = neutrals.textSecondary,
        onSurfaceVariantActions = neutrals.textTertiary,
        disabledOnSurface = neutrals.textSecondary.copy(alpha = 0.45f),
        surfaceContainer = neutrals.surfaceContainer,
        onSurfaceContainer = neutrals.textPrimary,
        onSurfaceContainerVariant = neutrals.textSecondary,
        surfaceContainerHigh = neutrals.surfaceContainerHigh,
        onSurfaceContainerHigh = neutrals.textPrimary,
        surfaceContainerHighest = neutrals.surfaceContainerHighest,
        onSurfaceContainerHighest = neutrals.textPrimary,
        outline = neutrals.outline,
        dividerLine = neutrals.dividerLine,
        sliderKeyPoint = controls.sliderKeyPoint,
        sliderKeyPointForeground = brand.brandCore,
        sliderBackground = neutrals.disabledControl,
    )
}

/** Material 控件与 Miuix 共用方案 A 有色中性表面和品牌主色，按持久化 `style` 解析。 */
fun appMaterialColors(dark: Boolean, style: Int = BdFunPalette.StyleHyperBlue): ColorScheme =
    appMaterialColors(dark, BrandPaletteRegistry.fromStoredStyle(style).id)

/** Material 控件与 Miuix 共用方案 A 有色中性表面和品牌主色，按 `BrandPaletteId` 解析。 */
fun appMaterialColors(dark: Boolean, brandId: BrandPaletteId): ColorScheme {
    val colors = if (dark) hyperDarkColors(brandId) else hyperLightColors(brandId)
    val base = if (dark) darkColorScheme() else lightColorScheme()
    return base.copy(
        primary = colors.primary,
        onPrimary = colors.onPrimary,
        primaryContainer = colors.primaryContainer,
        onPrimaryContainer = colors.onPrimaryContainer,
        background = colors.background,
        onBackground = colors.onBackground,
        surface = colors.surface,
        onSurface = colors.onSurface,
        surfaceVariant = colors.surfaceVariant,
        onSurfaceVariant = colors.onBackgroundVariant,
        surfaceContainer = colors.surfaceContainer,
        surfaceContainerHigh = colors.surfaceContainerHigh,
        surfaceContainerHighest = colors.surfaceContainerHighest,
        outline = colors.outline,
        outlineVariant = colors.dividerLine,
    )
}

/** 计算落在强调色背景上的前景色（白字或深墨字），确保高亮度强调色对比度。 */
fun contrastOnAccent(accent: Color): Color =
    if (accent.luminance() > 0.5f) BdFunPalette.DarkInk else Color.White

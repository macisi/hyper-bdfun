package com.aritxonly.bdfun.design

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import top.yukonga.miuix.kmp.theme.Colors
import top.yukonga.miuix.kmp.theme.darkColorScheme as miuixDarkColorScheme
import top.yukonga.miuix.kmp.theme.lightColorScheme as miuixLightColorScheme

/** bdFun 唯一品牌色板数据：提供 HyperOS 4 原生「澎湃蓝」与克制自然的官方「哔哩粉」，表面严格保持 HyperOS 4 纯净中性 4 阶。 */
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

    fun brand(style: Int, dark: Boolean = false): Color = when {
        isBiliPink(style) && dark -> BiliPinkDark
        isBiliPink(style) -> BiliPink
        dark -> HyperBlueDark
        else -> HyperBlueLight
    }

    fun brandDeep(style: Int, dark: Boolean = false): Color = when {
        isBiliPink(style) && dark -> BiliPinkDarkDeep
        isBiliPink(style) -> BiliPinkDeep
        dark -> HyperBlueDarkDeep
        else -> HyperBlueLightDeep
    }

    fun pageBackground(dark: Boolean): Color = if (dark) Color(0xFF000000) else Color(0xFFF3F3F3)
}

/** 浅色主题 Miuix 色板：补全所有主色/禁用/滑块/容器槽位，杜绝未覆写槽位泄漏默认蓝。 */
fun hyperLightColors(style: Int = BdFunPalette.StyleHyperBlue): Colors {
    val pink = BdFunPalette.isBiliPink(style)
    val primary = if (pink) BdFunPalette.BiliPink else BdFunPalette.HyperBlueLight
    val primaryDeep = if (pink) BdFunPalette.BiliPinkDeep else BdFunPalette.HyperBlueLightDeep
    val disabledPrimary = if (pink) Color(0xFFE9C9D3) else Color(0xFFC7DAFD)
    val disabledPrimaryButton = if (pink) Color(0xFFE9C9D3) else Color(0xFFC7DAFD)
    val disabledOnPrimary = if (pink) Color(0xFF9C5D70) else Color(0xFFF5F8FF)
    val disabledSlider = if (pink) Color(0xFFE9C9D3) else Color(0xFFBBD2FB)
    val primaryContainer = if (pink) Color(0xFFFCE8EE) else Color(0xFFEAF1FE)
    val onPrimaryContainer = if (pink) Color(0xFFC83E67) else Color(0xFF2B63DC)
    return miuixLightColorScheme(
        primary = primary,
        onPrimary = Color.White,
        primaryVariant = primaryDeep,
        onPrimaryVariant = Color.White,
        disabledPrimary = disabledPrimary,
        disabledOnPrimary = disabledOnPrimary,
        disabledPrimaryButton = disabledPrimaryButton,
        disabledOnPrimaryButton = disabledOnPrimary,
        disabledPrimarySlider = disabledSlider,
        primaryContainer = primaryContainer,
        onPrimaryContainer = onPrimaryContainer,
        secondary = Color(0xFFE5E5E5),
        onSecondary = Color.White,
        secondaryVariant = Color(0xFFE8E8E8),
        onSecondaryVariant = BdFunPalette.DarkInk,
        disabledSecondary = Color(0xFFEFEFEF),
        disabledOnSecondary = Color(0xFFA8A8A8),
        disabledSecondaryVariant = Color(0xFFEFEFEF),
        disabledOnSecondaryVariant = Color(0xFFA8A8A8),
        background = Color(0xFFF3F3F3),
        onBackground = Color(0xFF141414),
        onBackgroundVariant = Color(0xFF757575),
        surface = Color(0xFFF3F3F3),
        onSurface = Color(0xFF141414),
        surfaceVariant = Color(0xFFE8E8E8),
        onSurfaceSecondary = Color(0xFF141414).copy(alpha = 0.78f),
        onSurfaceVariantSummary = Color(0xFF757575),
        onSurfaceVariantActions = Color(0xFF8C8C8C),
        disabledOnSurface = Color(0xFF757575).copy(alpha = 0.45f),
        surfaceContainer = Color(0xFFFFFFFF),
        onSurfaceContainer = Color(0xFF141414),
        onSurfaceContainerVariant = Color(0xFF757575),
        surfaceContainerHigh = Color(0xFFE8E8E8),
        onSurfaceContainerHigh = Color(0xFF141414),
        surfaceContainerHighest = Color(0xFFDCDCDC),
        onSurfaceContainerHighest = Color(0xFF141414),
        outline = Color(0xFFE5E5E5),
        dividerLine = Color(0xFFEAEAEA),
        sliderKeyPoint = if (pink) BdFunPalette.BiliPinkDeep else Color(0xFF7AA3FA),
        sliderKeyPointForeground = primary,
        sliderBackground = Color(0xFFEAEAEA),
    )
}

/** 深色主题 Miuix 色板：补全所有主色/禁用/滑块/容器槽位，确保澎湃蓝与哔哩粉对比度和容器层级统一。 */
fun hyperDarkColors(style: Int = BdFunPalette.StyleHyperBlue): Colors {
    val pink = BdFunPalette.isBiliPink(style)
    val primary = if (pink) BdFunPalette.BiliPinkDark else BdFunPalette.HyperBlueDark
    val onPrimary = Color.White
    val primaryDeep = if (pink) BdFunPalette.BiliPinkDarkDeep else BdFunPalette.HyperBlueDarkDeep
    val disabledPrimary = if (pink) Color(0xFF3E2930) else Color(0xFF263759)
    val disabledPrimaryButton = if (pink) Color(0xFF3E2930) else Color(0xFF263759)
    val disabledOnPrimary = if (pink) Color(0xFFB38B97) else Color(0xFF7C94C4)
    val disabledSlider = if (pink) Color(0xFF5A3541) else Color(0xFF334B78)
    val primaryContainer = if (pink) Color(0xFF3B232B) else Color(0xFF1F2D4A)
    val onPrimaryContainer = if (pink) Color(0xFFF7A8BF) else Color(0xFF9EBCFC)
    return miuixDarkColorScheme(
        primary = primary,
        onPrimary = onPrimary,
        primaryVariant = primaryDeep,
        onPrimaryVariant = onPrimary,
        disabledPrimary = disabledPrimary,
        disabledOnPrimary = disabledOnPrimary,
        disabledPrimaryButton = disabledPrimaryButton,
        disabledOnPrimaryButton = disabledOnPrimary,
        disabledPrimarySlider = disabledSlider,
        primaryContainer = primaryContainer,
        onPrimaryContainer = onPrimaryContainer,
        secondary = Color(0xFF3A3A3C),
        onSecondary = Color(0xFFF5F5F5),
        secondaryVariant = Color(0xFF363636),
        onSecondaryVariant = Color(0xFFF5F5F5),
        disabledSecondary = Color(0xFF2C2C2E),
        disabledOnSecondary = Color(0xFF6E6E73),
        disabledSecondaryVariant = Color(0xFF2C2C2E),
        disabledOnSecondaryVariant = Color(0xFF6E6E73),
        background = Color(0xFF000000),
        onBackground = Color(0xFFF5F5F5),
        onBackgroundVariant = Color(0xFF8F8F8F),
        surface = Color(0xFF000000),
        onSurface = Color(0xFFF5F5F5),
        surfaceVariant = Color(0xFF363636),
        onSurfaceSecondary = Color(0xFFF5F5F5).copy(alpha = 0.80f),
        onSurfaceVariantSummary = Color(0xFF8F8F8F),
        onSurfaceVariantActions = Color(0xFF8E8E93),
        disabledOnSurface = Color(0xFF8F8F8F).copy(alpha = 0.45f),
        surfaceContainer = Color(0xFF242424),
        onSurfaceContainer = Color(0xFFF5F5F5),
        onSurfaceContainerVariant = Color(0xFF8F8F8F),
        surfaceContainerHigh = Color(0xFF363636),
        onSurfaceContainerHigh = Color(0xFFF5F5F5),
        surfaceContainerHighest = Color(0xFF434343),
        onSurfaceContainerHighest = Color(0xFFF5F5F5),
        outline = Color(0xFF3D3D3D),
        dividerLine = Color(0xFF303030),
        sliderKeyPoint = if (pink) BdFunPalette.BiliPinkDarkDeep else BdFunPalette.HyperBlueDarkDeep,
        sliderKeyPointForeground = primary,
        sliderBackground = Color(0xFF2C2C2E),
    )
}

/** Material 控件与 Miuix 共用中性表面和主题主色，避免独立页面沿用旧色板。 */
fun appMaterialColors(dark: Boolean, style: Int = BdFunPalette.StyleHyperBlue): androidx.compose.material3.ColorScheme {
    val colors = if (dark) hyperDarkColors(style) else hyperLightColors(style)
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

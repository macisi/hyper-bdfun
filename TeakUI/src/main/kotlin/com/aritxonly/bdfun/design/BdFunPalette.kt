package com.aritxonly.bdfun.design

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import top.yukonga.miuix.kmp.theme.darkColorScheme as miuixDarkColorScheme
import top.yukonga.miuix.kmp.theme.lightColorScheme as miuixLightColorScheme

/** bdFun Neo 唯一品牌色板数据，不持有设置或进程状态。 */
object BdFunPalette {
    val InkLight = Color(0xFF141414)
    val InkDark = Color(0xFFF5F5F5)
    val MediaAccent = Color(0xFFE64B3B)
    val MediaAccentDeep = Color(0xFFC93B2C)
    val NeoBlue = MediaAccent
    val NeoBlueDeep = MediaAccentDeep
    val NeoBlueDark = MediaAccent
    val AcPink = MediaAccent
    val AcPinkDeep = MediaAccentDeep
    val HyperBlue = MediaAccent
    val HyperBlueDeep = MediaAccentDeep
    val XmOrange = MediaAccent
    val XmOrangeDeep = MediaAccentDeep
    val OpGreen = MediaAccent
    val OpGreenDeep = MediaAccentDeep
    fun brand(style: Int): Color = MediaAccent
    fun brandDeep(style: Int): Color = MediaAccentDeep
    fun pageBackground(dark: Boolean): Color = if (dark) Color(0xFF000000) else Color(0xFFF3F3F3)
}

fun hyperLightColors(brand: Color) = miuixLightColorScheme(
    primary = BdFunPalette.InkLight,
    onPrimary = Color.White,
    primaryVariant = BdFunPalette.InkLight,
    onPrimaryVariant = Color(0xFF3A3A3A),
    secondaryVariant = Color(0xFFE8E8E8),
    onSecondaryVariant = BdFunPalette.InkLight,
    background = Color(0xFFF3F3F3),
    onBackground = Color(0xFF141414),
    onBackgroundVariant = Color(0xFF757575),
    surface = Color(0xFFF3F3F3),
    onSurface = Color(0xFF141414),
    surfaceVariant = Color(0xFFE8E8E8),
    onSurfaceSecondary = Color(0xFF141414).copy(alpha = 0.78f),
    onSurfaceVariantSummary = Color(0xFF757575),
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
)

fun hyperDarkColors(brand: Color, brandDeep: Color): top.yukonga.miuix.kmp.theme.Colors =
    miuixDarkColorScheme(
        primary = BdFunPalette.InkDark,
        onPrimary = BdFunPalette.InkLight,
        primaryVariant = Color(0xFFE5E5E5),
        onPrimaryVariant = BdFunPalette.InkLight,
        secondaryVariant = Color(0xFF262626),
        onSecondaryVariant = BdFunPalette.InkDark,
        background = Color(0xFF000000),
        onBackground = Color(0xFFF5F5F5),
        onBackgroundVariant = Color(0xFF8F8F8F),
        surface = Color(0xFF000000),
        onSurface = Color(0xFFF5F5F5),
        surfaceVariant = Color(0xFF262626),
        onSurfaceSecondary = Color(0xFFF5F5F5).copy(alpha = 0.80f),
        onSurfaceVariantSummary = Color(0xFF8F8F8F),
        disabledOnSurface = Color(0xFF8F8F8F).copy(alpha = 0.45f),
        surfaceContainer = Color(0xFF181818),
        onSurfaceContainer = Color(0xFFF5F5F5),
        onSurfaceContainerVariant = Color(0xFF8F8F8F),
        surfaceContainerHigh = Color(0xFF262626),
        onSurfaceContainerHigh = Color(0xFFF5F5F5),
        surfaceContainerHighest = Color(0xFF333333),
        onSurfaceContainerHighest = Color(0xFFF5F5F5),
        outline = Color(0xFF2A2A2A),
        dividerLine = Color(0xFF222222),
    )

/** Material 控件与 Miuix 共用中性色，避免独立页面沿用旧色板。 */
fun appMaterialColors(dark: Boolean, brand: Color, brandDeep: Color): androidx.compose.material3.ColorScheme {
    val colors = if (dark) hyperDarkColors(brand, brandDeep) else hyperLightColors(brand)
    val base = if (dark) darkColorScheme() else lightColorScheme()
    return base.copy(
        primary = colors.primary,
        onPrimary = colors.onPrimary,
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

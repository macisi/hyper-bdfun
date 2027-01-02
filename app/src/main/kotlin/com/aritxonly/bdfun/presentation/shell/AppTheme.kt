package com.aritxonly.bdfun

import androidx.compose.ui.graphics.Color
import com.aritxonly.bdfun.design.BdFunPalette

internal fun appPageBackground(dark: Boolean, style: Int = BdFunPalette.StyleHyperBlue): Color =
    BdFunPalette.pageBackground(dark, style)

/** 直接读取本容器的设置，Compose 观察同一个来源。 */
internal class AppThemePalette(private val currentStyle: () -> Int) {
    val style: Int get() = currentStyle()
    val brand: Color get() = BdFunPalette.brand(style)
    val brandDeep: Color get() = BdFunPalette.brandDeep(style)
    fun brand(dark: Boolean): Color = BdFunPalette.brand(style, dark)
    fun brandDeep(dark: Boolean): Color = BdFunPalette.brandDeep(style, dark)
}

internal fun hyperLightColors(style: Int = BdFunPalette.StyleHyperBlue) =
    com.aritxonly.bdfun.design.hyperLightColors(style)

internal fun hyperDarkColors(style: Int = BdFunPalette.StyleHyperBlue) =
    com.aritxonly.bdfun.design.hyperDarkColors(style)

internal fun appMaterialColors(dark: Boolean, style: Int = BdFunPalette.StyleHyperBlue) =
    com.aritxonly.bdfun.design.appMaterialColors(dark, style)

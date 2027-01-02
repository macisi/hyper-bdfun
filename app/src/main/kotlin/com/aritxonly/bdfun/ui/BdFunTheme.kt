package com.aritxonly.bdfun.ui

import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import com.aritxonly.bdfun.BdFunContainerRadius
import com.aritxonly.bdfun.design.AppearanceMode
import com.aritxonly.bdfun.design.BdFunPalette
import com.aritxonly.bdfun.design.BrandPaletteRegistry
import com.aritxonly.bdfun.design.LocalBdFunTokens
import com.aritxonly.bdfun.design.LocalFollowMenu
import com.aritxonly.teakui.TeakUITheme
import com.aritxonly.teakui.ThemeMode
import com.aritxonly.teakui.chrome.LocalAppAnimationsEnabled
import com.aritxonly.teakui.material.resolveMaterialTier
import com.aritxonly.teakui.theme.TeakUiStyle
import top.yukonga.miuix.kmp.material.isRuntimeShaderSupported
import top.yukonga.miuix.kmp.theme.Colors

/**
 * bdFun 唯一的主题入口。
 *
 * 目标系统只有 HyperOS：这里固定 ThemeMode.Hyper 与 HyperOS 4 界面预设，
 * 页面不要直接调用 TeakUITheme 或传入其他模式。
 */
@Composable
internal fun BdFunTheme(
    dark: Boolean,
    lightColors: Colors,
    darkColors: Colors,
    materialColors: ColorScheme,
    blurEnabled: Boolean,
    refractionEnabled: Boolean,
    fontScale: Float,
    hapticsEnabled: Boolean,
    predictiveBackEnabled: Boolean,
    colorStyle: Int = BdFunPalette.StyleHyperBlue,
    animationsEnabled: Boolean = true,
    content: @Composable () -> Unit,
) {
    SideEffect { TeakUiStyle.style = 2 }
    val appearance = AppearanceMode.fromDark(dark)
    val materialTier = remember(blurEnabled) {
        resolveMaterialTier(blurEnabled, isRuntimeShaderSupported())
    }
    val designTokens = remember(appearance, colorStyle, materialTier) {
        BrandPaletteRegistry.resolveTokens(
            dark = dark,
            storedStyle = colorStyle,
            materialTier = materialTier,
        )
    }
    CompositionLocalProvider(
        LocalFollowMenu provides { mid, followed, toggle -> followMenu(mid, followed, toggle) },
        LocalBdFunTokens provides designTokens,
        LocalAppAnimationsEnabled provides animationsEnabled,
    ) {
        TeakUITheme(
            mode = ThemeMode.Hyper,
            cornerRadius = BdFunContainerRadius,
            dark = dark,
            lightColors = lightColors,
            darkColors = darkColors,
            materialColors = materialColors,
            blurEnabled = blurEnabled,
            refractionEnabled = refractionEnabled,
            fontScale = fontScale,
            hapticsEnabled = hapticsEnabled,
            predictiveBackEnabled = predictiveBackEnabled,
            content = content,
        )
    }
}

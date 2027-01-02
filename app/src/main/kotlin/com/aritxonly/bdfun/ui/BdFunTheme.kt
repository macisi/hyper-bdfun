package com.aritxonly.bdfun.ui

import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import com.aritxonly.bdfun.BdFunContainerRadius
import com.aritxonly.bdfun.design.LocalFollowMenu
import com.aritxonly.teakui.TeakUITheme
import com.aritxonly.teakui.ThemeMode
import com.aritxonly.teakui.theme.TeakUiStyle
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
    content: @Composable () -> Unit,
) {
    SideEffect { TeakUiStyle.style = 2 }
    CompositionLocalProvider(
        LocalFollowMenu provides { mid, followed, toggle -> followMenu(mid, followed, toggle) },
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

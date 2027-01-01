package com.aritxonly.bdfun.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.sp
import top.yukonga.miuix.kmp.theme.Colors
import top.yukonga.miuix.kmp.theme.TextStyles

private val HyperSettingsSwitchOffLight = Color(0xFFE5E5E5)
private val HyperSettingsSwitchOffDark = Color(0xFF3A3A3C)
private val HyperSettingsSliderBgLight = Color(0xFFF0F0F0)
private val HyperSettingsSliderBgDark = Color(0xFF2C2C2E)

/** 设置页与引导页复用当前全局主题主色，不再覆写独立蓝色，仅微调开关底轨与滑块背景。 */
internal fun hyperSettingsColors(base: Colors): Colors {
    val dark = base.background.luminance() < 0.5f
    return base.copy(
        secondary = if (dark) HyperSettingsSwitchOffDark else HyperSettingsSwitchOffLight,
        onSecondary = base.onPrimary,
        sliderBackground = if (dark) HyperSettingsSliderBgDark else HyperSettingsSliderBgLight,
        onSurfaceVariantActions = if (dark) Color(0xFF8E8E93) else Color(0xFF8C8C8C),
    )
}

internal fun hyperSettingsTextStyles(base: TextStyles): TextStyles = base.copy(
    headline1 = base.headline1.copy(fontSize = 16.sp),
    body2 = base.body2.copy(fontSize = 13.sp),
)

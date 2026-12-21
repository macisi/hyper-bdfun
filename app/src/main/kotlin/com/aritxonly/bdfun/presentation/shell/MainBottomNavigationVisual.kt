package com.aritxonly.bdfun

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.aritxonly.bdfun.feature.settings.presentation.SettingsBindings
import com.aritxonly.bdfun.ui.UiSwapDurationMs
import com.aritxonly.bdfun.ui.rememberManualProgress
import com.aritxonly.bdfun.ui.rememberSpringFloat
import com.aritxonly.bdfun.ui.BackgroundPlayback

internal data class MainBottomNavigationVisual(
    val tabBarCovered: Boolean, val tabBarAlpha: Float, val barSelectedColor: Color,
    val discSlot: Float,
    /** 宽屏下唱片画在右下角搜索键上方（HyperOS 4）。 */
    val discWide: Boolean,
)

@Composable
internal fun rememberMainBottomNavigationVisual(
    settings: SettingsBindings, dark: Boolean, wideNavigation: Boolean, searchVisible: Boolean,
): MainBottomNavigationVisual {
    // 视频详情页隐藏底栏，避免遮挡播放器控件
    val tabBarCovered = searchVisible
    val tabBarAlpha = rememberManualProgress(
        if (tabBarCovered) 0f else 1f,
        UiSwapDurationMs,
    )
    val barSelectedColor = if (settings.colorStyle == 1) {
        if (dark) Color.White else Color(0xFF1B1C1F)
    } else {
        BrandPink
    }

    val discWide = wideNavigation
    // 播放控件选「画中画」时由系统小窗接管，底栏不再多停一张唱片。
    val liveDiscActive = BackgroundPlayback.state.value.liveRoomId != null
    val discVisible = !searchVisible && BackgroundPlayback.active &&
        (liveDiscActive || (settings.showDiscAfterVideo && settings.exitVideoControl == 1))
    val discSlot = rememberSpringFloat(
        target = if (discVisible) 1f else 0f,
        stiffness = 300f,
        damping = 26f,
    )

    return MainBottomNavigationVisual(
        tabBarCovered, tabBarAlpha, barSelectedColor, discSlot, discWide = discWide,
    )
}

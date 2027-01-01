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
    val barSelectedColor = top.yukonga.miuix.kmp.theme.MiuixTheme.colorScheme.primary

    val discWide = wideNavigation
    // 播放控件选「画中画」或关闭退出续播时，不展示唱片浮窗。
    val discVisible = !searchVisible &&
        com.aritxonly.bdfun.core.domain.shouldShowBackgroundDisc(
            showDiscAfterVideo = settings.showDiscAfterVideo,
            exitVideoControl = settings.exitVideoControl,
            playbackActive = BackgroundPlayback.active,
        )
    val discSlot = rememberSpringFloat(
        target = if (discVisible) 1f else 0f,
        stiffness = 300f,
        damping = 26f,
    )

    return MainBottomNavigationVisual(
        tabBarCovered, tabBarAlpha, barSelectedColor, discSlot, discWide = discWide,
    )
}

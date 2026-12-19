package com.aritxonly.bdfun.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.aritxonly.teakui.chrome.TeakChromeDefaults
import com.aritxonly.teakui.navigation.TeakFloatingTabBarDefaults
import com.aritxonly.bdfun.feature.settings.presentation.SettingsBindings

internal data class DiscPlacement(
    val endPadding: Dp,
    val bottomOffset: Dp,
    val size: Dp,
)

@Composable
internal fun rememberDiscPlacement(settings: SettingsBindings, tabCount: Int = 3, stackedInSearch: Boolean = true): DiscPlacement {
    val windowWidthDp = LocalConfiguration.current.screenWidthDp.dp
    val tabBarWidth = minOf(
        TeakFloatingTabBarDefaults.MaximumWidth,
        TeakFloatingTabBarDefaults.MaximumItemWidth * tabCount,
        (windowWidthDp - 32.dp).coerceAtLeast(0.dp),
    )
    val discWidth = TeakFloatingTabBarDefaults.Height
    val discGap = 8.dp
    val groupLeft = ((windowWidthDp - tabBarWidth - discGap - discWidth) / 2)
        .coerceAtLeast(0.dp)
    if (stackedInSearch) {
        // 首页/主壳的唱片叠进搜索位，由 MainDockStack 自己定位，这里的值不参与绘制。
        return DiscPlacement(endPadding = 0.dp, bottomOffset = (-70).dp, size = discWidth)
    }
    val endPadding = (groupLeft - 8.dp).coerceAtLeast(0.dp)
    val bottomOffset = 4.dp - if (settings.bottomBarRaise) {
        TeakChromeDefaults.RaisedBottomBarExtra
    } else {
        0.dp
    }
    return DiscPlacement(
        endPadding = endPadding,
        bottomOffset = bottomOffset,
        size = discWidth,
    )
}

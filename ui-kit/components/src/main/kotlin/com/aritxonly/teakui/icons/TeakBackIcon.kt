package com.aritxonly.teakui.icons

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.ImageVector
import com.aritxonly.teakui.adapter.LocalThemeAdapter
import com.aritxonly.teakui.adapter.ThemeImplementation

/** 返回导航的图标随主题切换，尺寸、颜色和无障碍文案由原按钮决定。 */
@Composable
@OptIn(ThemeImplementation::class)
fun teakBackIcon(hyperIcon: ImageVector = AdaptiveTeakUIIcons.current.Back): ImageVector =
    LocalThemeAdapter.current.backIcon(hyperIcon)

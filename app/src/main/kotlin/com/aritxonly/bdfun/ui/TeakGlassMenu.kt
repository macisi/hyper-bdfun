package com.aritxonly.bdfun.ui

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.aritxonly.bdfun.design.HyperAnchoredGlassMenu

/**
 * 设置页二级菜单同款的 HyperOS 4 硬件模糊下拉菜单，可锚定到任意按钮 / 评论位置。
 *
 * Hyper 主题下走 [HyperAnchoredGlassMenu] 有界 WindowBlur；其他主题由其自动委托回原实现。
 */
@Composable
fun TeakGlassMenu(
    visible: Boolean,
    onDismiss: () -> Unit,
    anchorInWindow: Rect,
    modifier: Modifier = Modifier,
    minWidth: Dp = 180.dp,
    maxWidth: Dp = 300.dp,
    maxHeight: Dp = 460.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    HyperAnchoredGlassMenu(
        visible = visible,
        onDismiss = onDismiss,
        anchorInWindow = anchorInWindow,
        modifier = modifier,
        minWidth = minWidth,
        maxWidth = maxWidth,
        maxHeight = maxHeight,
        content = content,
    )
}

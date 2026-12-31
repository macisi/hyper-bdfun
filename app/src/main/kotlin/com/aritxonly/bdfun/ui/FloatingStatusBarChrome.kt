package com.aritxonly.bdfun.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.statusBars
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 纯净悬浮顶栏宿主：渐隐保护层覆盖状态栏与整个悬浮顶栏高度，
 * 让上滑滚出的卡片与文字在浮岛间隙和胶囊下沿自然退场，避免硬切穿帮。
 */
@Composable
internal fun FloatingStatusBarChrome(
    scrollProgress: Float,
    modifier: Modifier = Modifier,
    extraHeight: Dp = HomeTopBarHeight + 12.dp,
    content: @Composable BoxScope.() -> Unit,
) {
    val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val bg = MiuixTheme.colorScheme.background
    Box(modifier = modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .height(statusBarTop + extraHeight)
                .graphicsLayer { alpha = scrollProgress.coerceIn(0f, 1f) }
                .background(
                    Brush.verticalGradient(
                        0f to bg.copy(alpha = 0.96f),
                        0.48f to bg.copy(alpha = 0.84f),
                        0.78f to bg.copy(alpha = 0.36f),
                        1f to Color.Transparent,
                    ),
                ),
        )
        content()
    }
}

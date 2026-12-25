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
import androidx.compose.ui.unit.dp
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 纯净悬浮顶栏宿主：只给状态栏区域铺一层随滚动渐显的柔和纯色渐隐保护层，
 * 不再铺全宽大半径模糊条，避免与前景悬浮玻璃胶囊互相打架。
 */
@Composable
internal fun FloatingStatusBarChrome(
    scrollProgress: Float,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val bg = MiuixTheme.colorScheme.background
    Box(modifier = modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .height(statusBarTop + 16.dp)
                .graphicsLayer { alpha = scrollProgress.coerceIn(0f, 1f) }
                .background(
                    Brush.verticalGradient(
                        0f to bg.copy(alpha = 0.88f),
                        0.58f to bg.copy(alpha = 0.44f),
                        1f to Color.Transparent,
                    ),
                ),
        )
        content()
    }
}

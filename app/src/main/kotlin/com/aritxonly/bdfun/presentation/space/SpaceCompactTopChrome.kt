package com.aritxonly.bdfun

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import com.aritxonly.teakui.chrome.TeakChromeDefaults
import com.aritxonly.teakui.chrome.TeakTopOverlay
import com.aritxonly.teakui.chrome.ProgressiveTopBarMaterial
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
internal fun SpaceCompactTopChrome(
    state: SpaceChromeState, onBack: () -> Unit, glyph: Color,
    actions: @Composable androidx.compose.foundation.layout.RowScope.(Color) -> Unit,
) {
    val colors = MiuixTheme.colorScheme
    val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()

    ProgressiveTopBarMaterial(scrollProgress = state.headerProgress) {
        Box(modifier = Modifier.fillMaxWidth()) {
            // 在折叠后的顶栏图标与标题背后铺设渐变实色保护层，防止半收起时徽章/UID 穿透模糊层显影。
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .height(statusBarTop + TeakChromeDefaults.TopBarHeight + 16.dp)
                    .graphicsLayer { alpha = ((state.headerProgress - 0.12f) / 0.88f).coerceIn(0f, 1f) }
                    .background(
                        Brush.verticalGradient(
                            0.00f to colors.background,
                            0.86f to colors.background,
                            0.94f to colors.background.copy(alpha = 0.60f),
                            1.00f to Color.Transparent,
                        ),
                    ),
            )
            TeakTopOverlay(
                revealed = state.headerProgress > 0f, onBack = onBack, glyphColor = glyph,
                trailing = { actions(glyph) },
                // 竖屏滚动后顶栏显示一个小标题（UP 昵称），右侧有 2 枚按钮时保留对称安全边距避免紧贴搜索图标。
                center = {
                    val shown = ((state.headerProgress - 0.55f) / 0.45f).coerceIn(0f, 1f)
                    if (shown > 0.01f && state.title.isNotBlank()) {
                        Text(
                            text = state.title,
                            color = colors.onBackground,
                            fontSize = TeakChromeDefaults.SmallTitleFontSize,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .padding(horizontal = 112.dp)
                                .graphicsLayer { alpha = shown },
                        )
                    }
                },
            )
        }
    }
}

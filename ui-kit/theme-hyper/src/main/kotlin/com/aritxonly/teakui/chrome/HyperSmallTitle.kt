@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.aritxonly.teakui.chrome

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 固定顶栏：渐变模糊背景 + 居中小标题。
 *
 * 小标题只在 [collapse] 超过 [TeakChromeDefaults.SmallTitleThreshold] 后出现，
 * 且始终用固定的 260ms 补间（淡入 + 去模糊 + 微量上移），不会因为手指滚动速度
 * 而忽快忽慢。
 */
@Composable
fun TeakTopBar(
    title: String,
    collapse: Float,
    modifier: Modifier = Modifier,
    barHeight: Dp = TeakChromeDefaults.TopBarHeight,
    titleThreshold: Float = TeakChromeDefaults.SmallTitleThreshold,
    revealDurationMs: Float = TeakChromeDefaults.SmallTitleRevealDurationMs,
    /** 没有大标题的页面（如私信）强制常显小标题。 */
    titleAlwaysVisible: Boolean = false,
    /** 顶栏渐变模糊的显隐：0 = 完全透明，1 = 正常显示。 */
    barBlurFraction: Float = 1f,
    /** 聊天等没有折叠标题的页面可固定顶栏材质强度。 */
    topBarMaterialProgress: Float? = null,
) {
    val statusBarTop = WindowInsets.statusBarsIgnoringVisibility.asPaddingValues().calculateTopPadding()
    val animatedShown = rememberManualProgress(
        target = if (collapse > titleThreshold) 1f else 0f,
        durationMs = revealDurationMs,
    )
    val shown = if (titleAlwaysVisible) 1f else animatedShown
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(barHeight + statusBarTop),
    ) {
        val classic = com.aritxonly.teakui.theme.TeakUiStyle.isClassic
        if (classic) {
            // 经典：顶栏常驻，整条用 Miuix 玻璃模糊（关闭高级材质时自动退化为平面）。
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .teakClassicBarGlass(),
            )
            // 玻璃上再压一层半透明底色，保证标题和图标在内容滚过时仍然清晰。
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(MiuixTheme.colorScheme.surfaceContainer.copy(alpha = 0.62f)),
            )
            SmallTitleText(title, statusBarTop, 1f)
        } else {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .graphicsLayer { alpha = barBlurFraction.coerceIn(0f, 1f) }
                    .teakProgressiveBarBlur(),
            )
            SmallTitleText(title, statusBarTop, shown)
        }
    }
}

/** 顶栏居中小标题；[reveal] 同时控制淡入与上移，0 时不参与布局/绘制。 */
@Composable
private fun BoxScope.SmallTitleText(text: String, statusBarTop: Dp, reveal: Float) {
    val shown = reveal.coerceIn(0f, 1f)
    if (shown <= 0.001f) return
    Text(
        text = text,
        color = MaterialTheme.colorScheme.onSurface,
        fontSize = if (isCompactPortraitTopBar()) TeakChromeDefaults.CompactSmallTitleFontSize else TeakChromeDefaults.SmallTitleFontSize,
        fontWeight = FontWeight.Medium,
        modifier = Modifier
            .align(Alignment.Center)
            .padding(top = statusBarTop)
            .offset(y = -TeakChromeDefaults.SmallTitleLift)
            .graphicsLayer {
                alpha = shown
                translationY = (1f - shown) * TeakChromeDefaults.SmallTitleRise.toPx()
            }
            .blur(TeakChromeDefaults.SmallTitleBlurRadius * (1f - shown)),
    )
}

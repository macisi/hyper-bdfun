package com.aritxonly.bdfun.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.aritxonly.teakui.chrome.LocalProgressiveTopBarMaterialHosted
import com.aritxonly.teakui.chrome.LocalTopBarButtonMaterialProgress
import com.aritxonly.teakui.material.LocalTeakBackdrop
import com.aritxonly.teakui.material.LocalTeakMaterialSpec
import top.yukonga.miuix.kmp.blur.ProgressiveBlur
import top.yukonga.miuix.kmp.blur.progressiveTextureBlur
import top.yukonga.miuix.kmp.theme.MiuixTheme

private const val FloatingBarProgressiveBlurRadius = 20f
private const val QuinticFallbackMaxAlpha = 0.90f
private const val QuinticFallbackStopCount = 16

/**
 * 纯净悬浮顶栏宿主：对齐 Miuix `ProgressiveTopAppBarBand` 渐进模糊 + 柔和渐隐 scrim，
 * 并通过 [LocalProgressiveTopBarMaterialHosted] 接管内层 `TeakTopBarSurface` 的背景，
 * 避免与旧 `teakProgressiveBarBlur` 叠加出不透明黑底硬切穿帮。
 */
@Composable
internal fun FloatingStatusBarChrome(
    scrollProgress: Float,
    modifier: Modifier = Modifier,
    extraHeight: Dp = HomeTopBarHeight + 24.dp,
    content: @Composable BoxScope.() -> Unit,
) {
    val statusBarTop = rememberStatusBarTop()
    val bg = MiuixTheme.colorScheme.background
    val backdrop = LocalTeakBackdrop.current
    val material = LocalTeakMaterialSpec.current
    val clampedProgress = scrollProgress.coerceIn(0f, 1f)
    val bandActive = clampedProgress > 0.001f
    val buttonMaterialProgress = remember { mutableFloatStateOf(1f) }

    Box(modifier = modifier.fillMaxWidth()) {
        val bandModifier = Modifier
            .align(Alignment.TopCenter)
            .fillMaxWidth()
            .height(statusBarTop + extraHeight)
            .graphicsLayer { alpha = clampedProgress }

        if (material.textureBlurEnabled && backdrop != null) {
            val blurScrim = remember(bg) {
                Brush.verticalGradient(
                    0f to bg.copy(alpha = 0.56f),
                    0.25f to bg.copy(alpha = 0.48f),
                    0.50f to bg.copy(alpha = 0.34f),
                    0.75f to bg.copy(alpha = 0.16f),
                    0.90f to bg.copy(alpha = 0.05f),
                    1f to Color.Transparent,
                )
            }
            Box(
                modifier = bandModifier
                    .progressiveTextureBlur(
                        backdrop = backdrop,
                        shape = RectangleShape,
                        blurRadius = FloatingBarProgressiveBlurRadius,
                        gradient = ProgressiveBlur.Top,
                        enabled = bandActive,
                    )
                    .drawWithContent {
                        drawContent()
                        if (bandActive) drawRect(brush = blurScrim)
                    },
            )
        } else {
            val fallbackBrush = remember(bg) {
                val stops = Array(QuinticFallbackStopCount + 1) { index ->
                    val t = index / QuinticFallbackStopCount.toFloat()
                    val fade = t * t * t * (t * (t * 6f - 15f) + 10f)
                    t to bg.copy(alpha = QuinticFallbackMaxAlpha * (1f - fade))
                }
                Brush.verticalGradient(colorStops = stops)
            }
            Box(modifier = bandModifier.background(fallbackBrush))
        }
        CompositionLocalProvider(
            LocalProgressiveTopBarMaterialHosted provides true,
            LocalTopBarButtonMaterialProgress provides buttonMaterialProgress,
        ) {
            content()
        }
    }
}

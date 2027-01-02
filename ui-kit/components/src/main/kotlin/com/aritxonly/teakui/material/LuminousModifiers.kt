package com.aritxonly.teakui.material

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import com.aritxonly.teakui.chrome.LocalReducedMotion
import com.aritxonly.teakui.chrome.TeakMotionTokens
import kotlinx.coroutines.delay

/** 仅在高级材质且存在可见光晕色时绘制同色系弥散光晕。 */
fun shouldDrawDiffuseBrandGlow(materialTier: MaterialTier, glowColor: Color): Boolean =
    materialTier == MaterialTier.Advanced &&
        glowColor != Color.Unspecified &&
        glowColor != Color.Transparent &&
        glowColor.alpha > 0f

/** 仅在高级材质、非低动态且窗口聚焦时调度周期性斜向高光扫光。 */
fun shouldRunPeriodicShimmer(
    materialTier: MaterialTier,
    reducedMotion: Boolean,
    windowFocused: Boolean,
): Boolean = materialTier == MaterialTier.Advanced && !reducedMotion && windowFocused

/**
 * 同色系双层弥散光晕：仅绘制外侧彩色投影，不附加描边，避免与 Miuix 玻璃内描边叠加冲突。
 * 基础材质或透明光晕色下直接返回原 [Modifier]。
 */
@Composable
fun Modifier.diffuseBrandGlow(
    glowColor: Color,
    shape: Shape,
    tightRadius: Dp = 10.dp,
    wideRadius: Dp = 24.dp,
    yOffset: Dp = 4.dp,
    materialTier: MaterialTier = LocalMaterialTier.current,
): Modifier {
    if (!shouldDrawDiffuseBrandGlow(materialTier, glowColor)) return this
    val opaqueGlow = glowColor.copy(alpha = 1f)
    val tightAlpha = glowColor.alpha.coerceIn(0f, 1f)
    val wideAlpha = (glowColor.alpha * 0.68f).coerceIn(0f, 1f)
    return this
        .dropShadow(
            shape = shape,
            shadow = Shadow(
                radius = wideRadius,
                spread = (-2).dp,
                offset = DpOffset(0.dp, yOffset * 2f),
                color = opaqueGlow,
                alpha = wideAlpha,
            ),
        )
        .dropShadow(
            shape = shape,
            shadow = Shadow(
                radius = tightRadius,
                spread = (-1).dp,
                offset = DpOffset(0.dp, yOffset),
                color = opaqueGlow,
                alpha = tightAlpha,
            ),
        )
}

/**
 * 周期性斜向高光扫光：在基础材质、低动态降级态或窗口失焦时提前短路返回原 [Modifier]，
 * 不创建动画状态也不启动协程。
 */
@Composable
fun Modifier.periodicDiagonalShimmer(
    shape: Shape,
    shimmerColor: Color = Color.White,
    cycleDurationMillis: Int = 2800,
    materialTier: MaterialTier = LocalMaterialTier.current,
    reducedMotion: Boolean = LocalReducedMotion.current,
): Modifier {
    val windowFocused = LocalWindowInfo.current.isWindowFocused
    if (!shouldRunPeriodicShimmer(materialTier, reducedMotion, windowFocused)) return this
    val safeCycle = cycleDurationMillis.coerceAtLeast(600)
    val idleMs = (safeCycle * 0.48f).toLong()
    val sweepMs = (safeCycle - idleMs.toInt()).coerceAtLeast(240)
    val progress = remember { Animatable(0f) }
    LaunchedEffect(safeCycle) {
        while (true) {
            progress.snapTo(0f)
            delay(idleMs)
            progress.animateTo(
                targetValue = 1f,
                animationSpec = tween(
                    durationMillis = sweepMs,
                    easing = TeakMotionTokens.SceneEasing,
                ),
            )
        }
    }
    return this
        .clip(shape)
        .drawWithContent {
            drawContent()
            drawDiagonalShimmerBand(
                progress = progress.value,
                shimmerColor = shimmerColor,
            )
        }
}

private fun DrawScope.drawDiagonalShimmerBand(progress: Float, shimmerColor: Color) {
    if (progress <= 0f || progress >= 1f) return
    val width = size.width
    val height = size.height
    if (width <= 0f || height <= 0f) return
    val edgeFade = minOf(progress / 0.15f, (1f - progress) / 0.15f).coerceIn(0f, 1f)
    val peakAlpha = (0.64f * shimmerColor.alpha * edgeFade).coerceIn(0f, 1f)
    if (peakAlpha <= 0.001f) return

    val halfSpan = ((width * 0.46f).coerceAtLeast(height * 0.5f)) * 0.5f
    val extent = halfSpan * 1.15f + height * 0.22f
    val centerX = -extent + (width + extent * 2f) * progress
    val centerY = height * 0.5f
    val dy = halfSpan * 0.404f
    val brush = Brush.linearGradient(
        colorStops = arrayOf(
            0f to shimmerColor.copy(alpha = 0f),
            0.5f to shimmerColor.copy(alpha = peakAlpha),
            1f to shimmerColor.copy(alpha = 0f),
        ),
        start = Offset(centerX - halfSpan, centerY - dy),
        end = Offset(centerX + halfSpan, centerY + dy),
    )
    drawRect(brush = brush)
}

package com.aritxonly.teakui.chrome

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.runtime.*
import com.aritxonly.teakui.adapter.LocalThemeAdapter
import com.aritxonly.teakui.adapter.ThemeImplementation

val LocalTeakTopOverlayRevealed = compositionLocalOf { true }
val LocalProgressiveTopBarMaterialHosted = staticCompositionLocalOf { false }
val LocalTopBarScrollProgress = androidx.compose.runtime.compositionLocalOf<Float?> { null }

/**
 * 顶栏按钮的材质进度。
 *
 * 这里故意暴露 `State<Float>` 而不是 Float：滚动渐显只应在 draw 阶段读取，
 * 不能因为进度变化让整个顶栏重新组合、重新测量。按钮/阴影请用
 * `graphicsLayer { alpha = state.value }` 这类绘制期读法。
 */
val LocalTopBarButtonMaterialProgress = staticCompositionLocalOf<State<Float>> {
    mutableStateOf(0f)
}

@Composable
fun rememberTopBarEdgeProgress(target: Float? = LocalTopBarScrollProgress.current): State<Float> =
    animateFloatAsState((target ?: 0f).coerceIn(0f, 1f), tween(280, easing = FastOutSlowInEasing),
        label = "progressive-top-bar-material")

@Composable
@OptIn(ThemeImplementation::class)
fun topBarToolMaterialProgress(scrollProgress: Float): Float =
    if (LocalThemeAdapter.current.toolMaterialFollowsScroll) scrollProgress else 1f

/** 只有工具材质本身需要随滚动变化时，才订阅宿主进度。 */
@Composable
@OptIn(ThemeImplementation::class)
fun topBarToolScrollState(): State<Float>? =
    if (LocalProgressiveTopBarMaterialHosted.current && LocalThemeAdapter.current.toolMaterialFollowsScroll)
        LocalTopBarButtonMaterialProgress.current else null

/**
 * 顶栏按钮/阴影的 draw 期 alpha 提供器。
 *
 * 不在顶栏材质宿主内时返回 null，调用方继续使用静态 [materialAlpha]；
 * 在宿主内时返回读取 [LocalTopBarButtonMaterialProgress] 的 lambda，
 * 让进度只在绘制阶段生效。
 */
@Composable
fun topBarMaterialAlphaProvider(): (() -> Float)? {
    val state = topBarToolScrollState() ?: return null
    return remember(state) { { state.value.coerceIn(0f, 1f) } }
}

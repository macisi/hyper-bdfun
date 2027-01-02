package com.aritxonly.bdfun.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.IntSize
import com.aritxonly.teakui.chrome.TeakMotionTokens
import com.aritxonly.teakui.chrome.isReducedMotion
import com.aritxonly.teakui.chrome.rememberSystemAnimatorDurationScale
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.hypot
import kotlin.math.roundToInt

/** 触发全屏主题切换过渡（圆形流体波纹扩散；低动态或不支持抓帧时自动降级为轻量淡入淡出）。 */
internal class ThemeRevealController(
    private val trigger: (originInRoot: Offset?, applyChange: () -> Unit) -> Unit,
) {
    fun transition(originInRoot: Offset? = null, applyChange: () -> Unit) {
        trigger(originInRoot, applyChange)
    }
}

internal val LocalThemeRevealController = staticCompositionLocalOf<ThemeRevealController?> { null }

private enum class ThemeRevealStyle { CircularWave, Crossfade }

private class ThemeRevealState {
    var snapshot by mutableStateOf<ImageBitmap?>(null)
    var originInHost by mutableStateOf<Offset?>(null)
    var style by mutableStateOf(ThemeRevealStyle.CircularWave)
    var hostOffsetInRoot by mutableStateOf(Offset.Zero)
    var activeJob: Job? = null
    val progress = Animatable(1f)
}

@Composable
internal fun ThemeRevealHost(
    animationsEnabled: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val systemDurationScale = rememberSystemAnimatorDurationScale()
    val reducedMotion = isReducedMotion(animationsEnabled, systemDurationScale)
    val graphicsLayer = rememberGraphicsLayer()
    val scope = rememberCoroutineScope()
    val state = remember { ThemeRevealState() }

    val controller = remember(scope, graphicsLayer, reducedMotion) {
        ThemeRevealController { originInRoot, applyChange ->
            state.activeJob?.cancel()
            state.activeJob = scope.launch {
                val captured = runCatching { graphicsLayer.toImageBitmap() }.getOrNull()
                if (captured == null) {
                    state.snapshot = null
                    applyChange()
                    return@launch
                }
                state.snapshot = captured
                state.originInHost = originInRoot?.let { it - state.hostOffsetInRoot }
                state.style = if (reducedMotion) ThemeRevealStyle.Crossfade else ThemeRevealStyle.CircularWave
                state.progress.snapTo(0f)
                applyChange()
                val spec = if (reducedMotion) {
                    TeakMotionTokens.reducedFadeTween<Float>()
                } else {
                    TeakMotionTokens.sceneTween()
                }
                try {
                    state.progress.animateTo(targetValue = 1f, animationSpec = spec)
                } finally {
                    state.snapshot = null
                }
            }
        }
    }

    CompositionLocalProvider(LocalThemeRevealController provides controller) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .onGloballyPositioned { coords ->
                    state.hostOffsetInRoot = coords.positionInRoot()
                },
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .drawWithContent {
                        graphicsLayer.record {
                            this@drawWithContent.drawContent()
                        }
                        drawLayer(graphicsLayer)
                    },
            ) {
                content()
            }
            val bitmap = state.snapshot
            if (bitmap != null) {
                ThemeRevealOverlay(
                    snapshot = bitmap,
                    originInHost = state.originInHost,
                    style = state.style,
                    progress = state.progress.value,
                )
            }
        }
    }
}

@Composable
private fun ThemeRevealOverlay(
    snapshot: ImageBitmap,
    originInHost: Offset?,
    style: ThemeRevealStyle,
    progress: Float,
) {
    val clamped = progress.coerceIn(0f, 1f)
    Canvas(modifier = Modifier.fillMaxSize()) {
        val dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt())
        if (dstSize.width <= 0 || dstSize.height <= 0) return@Canvas
        if (style == ThemeRevealStyle.Crossfade) {
            val alpha = (1f - clamped).coerceIn(0f, 1f)
            if (alpha > 0.001f) {
                drawImage(image = snapshot, dstSize = dstSize, alpha = alpha)
            }
            return@Canvas
        }
        val center = originInHost ?: Offset(size.width * 0.5f, size.height * 0.5f)
        val maxX = maxOf(center.x, size.width - center.x).coerceAtLeast(0f)
        val maxY = maxOf(center.y, size.height - center.y).coerceAtLeast(0f)
        val radius = hypot(maxX, maxY) * clamped
        val cutout = Path().apply {
            addOval(Rect(center = center, radius = radius))
        }
        clipPath(path = cutout, clipOp = ClipOp.Difference) {
            drawImage(image = snapshot, dstSize = dstSize)
        }
    }
}

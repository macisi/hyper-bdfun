package com.aritxonly.teakui.navigation

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import com.aritxonly.teakui.chrome.TeakMotion
import com.kyant.shapes.Capsule
import com.kyant.shapes.RoundedCornerStyle
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlin.math.abs

internal data class ChipIndicatorBounds(val left: Float, val width: Float)

@Composable
internal fun rememberSlidingChipIndicator(target: TeakChipStop?): () -> ChipIndicatorBounds {
    val indicatorLeft = remember { Animatable(target?.left ?: 0f) }
    val indicatorWidth = remember { Animatable(target?.width ?: 0f) }
    val travelSpeed = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(target, TeakMotion.enabled) {
        if (target == null) return@LaunchedEffect
        if (!TeakMotion.enabled) {
            indicatorLeft.snapTo(target.left)
            indicatorWidth.snapTo(target.width)
            travelSpeed.floatValue = 0f
            return@LaunchedEffect
        }
        val distance = abs(target.left - indicatorLeft.value)
        val damping = (0.78f + distance / 1200f * 0.10f).coerceIn(0.78f, 0.88f)
        var previous = indicatorLeft.value
        var previousAt = System.nanoTime()
        coroutineScope {
            launch {
                indicatorLeft.animateTo(target.left, spring(dampingRatio = damping, stiffness = 320f)) {
                    val now = System.nanoTime()
                    val dt = ((now - previousAt) / 1_000_000_000f).coerceIn(0.004f, 0.05f)
                    travelSpeed.floatValue =
                        travelSpeed.floatValue * 0.45f + ((value - previous) / dt) * 0.55f
                    previous = value
                    previousAt = now
                }
                travelSpeed.floatValue = 0f
            }
            launch {
                indicatorWidth.animateTo(target.width, spring(dampingRatio = 0.78f, stiffness = 420f))
            }
        }
    }
    return remember {
        {
            val speed = travelSpeed.floatValue.coerceIn(-4000f, 4000f)
            val stretch = (abs(speed) / 1000f * 24f).coerceIn(0f, 36f)
            ChipIndicatorBounds(indicatorLeft.value - stretch / 2f, (indicatorWidth.value + stretch).coerceAtLeast(4f))
        }
    }
}

internal fun Modifier.chipSize(widthPx: Int, heightPx: Int): Modifier = layout { measurable, _ ->
    val constraints = Constraints(
        minWidth = widthPx, maxWidth = widthPx,
        minHeight = heightPx, maxHeight = heightPx,
    )
    val placeable = measurable.measure(constraints)
    layout(widthPx, heightPx) { placeable.place(0, 0) }
}

/**
 * 连续圆角胶囊路径：和 Miuix 用的 `com.kyant.shapes.Capsule` 同一套形状（Continuous），
 * 不是普通圆角。调用方只在尺寸变化时构建一次。
 */
internal fun continuousCapsulePath(
    size: Size,
    layoutDirection: LayoutDirection,
    density: Density,
): Path = Path().apply {
    val capsule = Capsule(RoundedCornerStyle.Continuous)
    when (val outline = capsule.createOutline(size, layoutDirection, density)) {
        is Outline.Generic -> addPath(outline.path)
        is Outline.Rounded -> addRoundRect(outline.roundRect)
        else -> addRect(Rect(0f, 0f, size.width, size.height))
    }
}

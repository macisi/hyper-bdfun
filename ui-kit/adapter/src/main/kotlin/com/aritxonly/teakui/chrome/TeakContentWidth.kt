package com.aritxonly.teakui.chrome

import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

/** 沿用原宽度规则，滚动手势重构不改变居中内容的排版。 */
internal fun resolveTeakContentWidth(
    availableWidth: Int?, explicitMaxWidth: Int?, wideBreakpoint: Int, defaultMaxWidth: Int,
): Int = when {
    explicitMaxWidth != null -> minOf(availableWidth ?: Int.MAX_VALUE, explicitMaxWidth)
    availableWidth == null -> defaultMaxWidth
    availableWidth >= wideBreakpoint -> minOf((availableWidth * 0.7f).roundToInt(), defaultMaxWidth)
    else -> availableWidth
}

/** 宽屏居中阅读列的像素宽度（< 600dp 返回 null，表示铺满容器）。 */
fun teakCenteredListWidthPx(availableWidthPx: Int, density: Density): Int? {
    val wideBpPx = with(density) { 600.dp.roundToPx() }
    if (availableWidthPx < wideBpPx) return null
    return resolveTeakContentWidth(availableWidthPx, null, wideBpPx, with(density) { 680.dp.roundToPx() })
}

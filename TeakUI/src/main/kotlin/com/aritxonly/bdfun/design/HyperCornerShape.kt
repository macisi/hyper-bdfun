package com.aritxonly.bdfun.design

import androidx.compose.runtime.Immutable
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import top.yukonga.miuix.kmp.squircle.addSquircleRect

internal data class ResolvedCornerRadiiPx(
    val topLeft: Float,
    val topRight: Float,
    val bottomRight: Float,
    val bottomLeft: Float,
) {
    val isAllZero: Boolean
        get() = topLeft <= 0f && topRight <= 0f && bottomRight <= 0f && bottomLeft <= 0f
}

/**
 * HyperOS 4 连续曲率（G2 Squircle）圆角形状，供 `:TeakUI`、`:feature:*` 与 `:app` 共用。
 */
@Immutable
class HyperCornerShape(
    val topStart: Dp = 0.dp,
    val topEnd: Dp = 0.dp,
    val bottomEnd: Dp = 0.dp,
    val bottomStart: Dp = 0.dp,
) : Shape {
    constructor(radius: Dp) : this(
        topStart = radius,
        topEnd = radius,
        bottomEnd = radius,
        bottomStart = radius,
    )

    internal fun resolveRadiiPx(
        layoutDirection: LayoutDirection,
        density: Density,
    ): ResolvedCornerRadiiPx {
        val tl = if (layoutDirection == LayoutDirection.Ltr) topStart else topEnd
        val tr = if (layoutDirection == LayoutDirection.Ltr) topEnd else topStart
        val br = if (layoutDirection == LayoutDirection.Ltr) bottomEnd else bottomStart
        val bl = if (layoutDirection == LayoutDirection.Ltr) bottomStart else bottomEnd
        return ResolvedCornerRadiiPx(
            topLeft = with(density) { tl.toPx() }.coerceAtLeast(0f),
            topRight = with(density) { tr.toPx() }.coerceAtLeast(0f),
            bottomRight = with(density) { br.toPx() }.coerceAtLeast(0f),
            bottomLeft = with(density) { bl.toPx() }.coerceAtLeast(0f),
        )
    }

    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Outline {
        if (size.width <= 0f || size.height <= 0f) {
            return Outline.Rectangle(Rect(0f, 0f, size.width, size.height))
        }
        val radii = resolveRadiiPx(layoutDirection, density)
        if (radii.isAllZero) {
            return Outline.Rectangle(Rect(0f, 0f, size.width, size.height))
        }
        val path = Path().apply {
            addSquircleRect(
                width = size.width,
                height = size.height,
                topLeft = radii.topLeft,
                topRight = radii.topRight,
                bottomRight = radii.bottomRight,
                bottomLeft = radii.bottomLeft,
            )
        }
        return Outline.Generic(path)
    }

    override fun equals(other: Any?): Boolean =
        other is HyperCornerShape &&
            other.topStart == topStart &&
            other.topEnd == topEnd &&
            other.bottomEnd == bottomEnd &&
            other.bottomStart == bottomStart

    override fun hashCode(): Int {
        var result = topStart.hashCode()
        result = 31 * result + topEnd.hashCode()
        result = 31 * result + bottomEnd.hashCode()
        result = 31 * result + bottomStart.hashCode()
        return result
    }

    override fun toString(): String =
        "HyperCornerShape(topStart=$topStart, topEnd=$topEnd, bottomEnd=$bottomEnd, bottomStart=$bottomStart)"
}

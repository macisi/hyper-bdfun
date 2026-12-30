package com.aritxonly.teakui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.kyant.shapes.RoundedCornerStyle
import com.kyant.shapes.UnevenRoundedRectangle

/** 未指定时，各类卡片继续使用自己的默认半径。 */
val LocalTeakCornerRadius = staticCompositionLocalOf { Dp.Unspecified }

/** 内容容器和转场动画共用相同的半径。 */
@Composable
fun teakContainerRadius(defaultRadius: Dp = 22.dp): Dp {
    val scoped = LocalTeakCornerRadius.current
    return if (scoped == Dp.Unspecified) defaultRadius else scoped
}

/** 供已持有阴影、边框或点击手势的卡片共享同一 G2 轮廓。 */
@Composable
fun teakContainerShape(
    defaultRadius: Dp = 22.dp,
    roundTop: Boolean = true,
    roundBottom: Boolean = true,
): Shape {
    val radius = teakContainerRadius(defaultRadius)
    return remember(radius, roundTop, roundBottom) {
        val top = if (roundTop) radius else 0.dp
        val bottom = if (roundBottom) radius else 0.dp
        UnevenRoundedRectangle(top, top, bottom, bottom, RoundedCornerStyle.Continuous)
    }
}

/** 裁剪正文并绘制同一轮廓的底色；间距在轮廓内部。 */
@Composable
fun TeakContainer(
    modifier: Modifier = Modifier,
    color: Color = TeakUI.colors.surface,
    shape: Shape = teakContainerShape(),
    contentPadding: PaddingValues = PaddingValues(0.dp),
    contentAlignment: Alignment = Alignment.TopStart,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(
        modifier = modifier.clip(shape).background(color).padding(contentPadding),
        contentAlignment = contentAlignment,
        content = content,
    )
}

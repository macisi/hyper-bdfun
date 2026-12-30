package com.aritxonly.teakui.material

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.aritxonly.teakui.adapter.ThemeImplementation

/** 叠在 Origin 玻璃底片上，位于控件内容与材质高光下方。 */
@ThemeImplementation
fun originGlassWhiteOverlay(isLight: Boolean): Color =
    Color.White.copy(alpha = if (isLight) .20f else .012f)

/** 两条 Origin 玻璃管线使用相同比例，保留各组件原本的强度差。 */
@ThemeImplementation
fun originGlassOpacity(alpha: Float): Float = alpha * .9f

@ThemeImplementation
fun originGlassBlur(radius: Dp): Dp = radius * .9f

@ThemeImplementation
fun originGlassShadowStyle(isLight: Boolean): Shadow = Shadow(
    radius = 16.dp,
    color = Color.Black.copy(alpha = if (isLight) .10f else .12f),
    offset = DpOffset(0.dp, 1.dp),
)

@ThemeImplementation
fun Modifier.originGlassShadow(
    shape: Shape,
    isLight: Boolean,
    alpha: Float = 1f,
    alphaProvider: (() -> Float)? = null,
): Modifier {
    val style = originGlassShadowStyle(isLight)
    return dropShadow(shape) {
        radius = style.radius.toPx()
        color = style.color
        offset = Offset(style.offset.x.toPx(), style.offset.y.toPx())
        this.alpha = (alphaProvider?.invoke() ?: alpha).coerceIn(0f, 1f)
    }
}

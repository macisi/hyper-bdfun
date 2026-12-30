@file:OptIn(com.aritxonly.teakui.adapter.ThemeImplementation::class)
package com.aritxonly.teakui.adapter.segment

import android.graphics.RenderEffect
import android.graphics.Shader
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.BasicText
import androidx.compose.ui.text.TextStyle
import com.aritxonly.teakui.adapter.ThemeImplementation
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt


@ThemeImplementation
data class ChannelSegmentStyle(
    val selectedText: Color,
    val unselectedText: Color,
    val indicator: Modifier,
    val motionEnabled: Boolean = true,
    val underline: Boolean = false,
)

/** 为各主题提供一致的分段布局、拖动、分页跟随与吸附，表面和选中指示由主题绘制。 */
@Composable
@ThemeImplementation
fun ChannelSegmentContent(
    options: List<String>, selected: Int, onSelect: (Int) -> Unit,
    itemWidth: Dp, position: State<Float>?, maxDisplay: Int, style: ChannelSegmentStyle,
) {
    require(maxDisplay > 0 && maxDisplay % 2 == 1) { "maxDisplay must be a positive odd integer, got $maxDisplay" }
    val limit = maxDisplay
    // 由外层胶囊统一裁切；内层裁切会在 4dp 内边距处提前截断提示字。
    BoxWithConstraints(Modifier.width(itemWidth * limit)) {
        val density = LocalDensity.current
        val widthPx = with(density) { maxWidth.toPx() }
        val frameInset = if (style.underline) 0f else with(density) { 4.dp.toPx() }
        val geometry = AdaptiveTabGeometry(options.size, widthPx, adaptiveTabItemWidth(widthPx, limit, frameInset))
        val scope = rememberCoroutineScope()
        val interactions = remember { MutableInteractionSource() }
        val pressed = interactions.collectIsPressedAsState()
        val dragged = interactions.collectIsDraggedAsState()
        val motion = remember(options) { AdaptiveTabMotion() }
        val fallback = animateFloatAsState(selected.toFloat(), tween(if (style.motionEnabled) 280 else 0))
        val external by rememberUpdatedState(position ?: fallback)
        val latestSelect by rememberUpdatedState(onSelect)
        val motionEnabled = style.motionEnabled
        val direction = if (LocalLayoutDirection.current == LayoutDirection.Rtl) -1f else 1f
        val current = remember(motion, geometry) {
            derivedStateOf { motion.value(external.value).coerceIn(0f, options.lastIndex.toFloat()) }
        }
        val active by remember(current) { derivedStateOf { current.value.roundToInt() } }
        val select: (Int) -> Unit = { target ->
            motion.select(target, { external.value }, scope, motionEnabled, latestSelect)
        }
        val drag = rememberDraggableState { delta -> motion.drag(delta * direction, geometry.item, options.size) }
        Box(Modifier.width(maxWidth).draggable(drag, Orientation.Horizontal,
            interactionSource = interactions,
            onDragStarted = { motion.begin(external.value) },
            onDragStopped = { velocity -> select(motion.end(velocity * direction, geometry.item, options.size)) },
        )) {
            ScrollableSegmentIndicator(current, geometry, direction, motion, pressed.value || dragged.value, style)
            val itemDp = with(density) { geometry.item.toDp() }
            Row(Modifier.wrapContentWidth(Alignment.Start, unbounded = true)
                .width(itemDp * options.size).graphicsLayer {
                    translationX = -direction * geometry.scroll(current.value)
                }.selectableGroup()) {
                options.forEachIndexed { index, label ->
                    ScrollableSegmentLabel(label, index, active, geometry, current, select, interactions, style)
                }
            }
        }
    }
}

@Composable
private fun ScrollableSegmentLabel(
    label: String, index: Int, active: Int, geometry: AdaptiveTabGeometry,
    current: State<Float>, onSelect: (Int) -> Unit, interactions: MutableInteractionSource, style: ChannelSegmentStyle,
) {
    val density = LocalDensity.current
    val classic = style.underline
    val direction = if (LocalLayoutDirection.current == LayoutDirection.Rtl) -1f else 1f
    val blur = remember(density) {
        RenderEffect.createBlurEffect(1.5f * density.density, 1.5f * density.density, Shader.TileMode.DECAL)
            .asComposeRenderEffect()
    }
    Box(
        Modifier.width(with(density) { geometry.item.toDp() }).height(if (classic) 36.dp else 32.dp)
            .selectable(selected = index == active, interactionSource = interactions, indication = null,
                role = Role.Tab, onClick = { onSelect(index) }),
        contentAlignment = Alignment.Center,
    ) {
        val color by animateColorAsState(
            if (index == active) style.selectedText else style.unselectedText,
            tween(if (style.motionEnabled) 120 else 0),
        )
        BasicText(text = label, style = TextStyle(fontSize = 13.sp, color = color), maxLines = 1,
            modifier = Modifier.graphicsLayer {
                translationX = if (index == active) 0f else direction * geometry.edgeInset(index, current.value)
                scaleX = geometry.labelScale(index, current.value)
                scaleY = scaleX
                alpha = 1f - geometry.edgeFade(index, current.value)
            })
        // 清晰/模糊两层交叉淡入，不在越过阈值时突然切换 RenderEffect。
        // 模糊层覆盖整个槽位，给字形周围留出采样空间，避免在字形包围盒处硬截断。
        Box(Modifier.matchParentSize().clearAndSetSemantics {}.graphicsLayer {
            renderEffect = blur
            translationX = if (index == active) 0f else direction * geometry.edgeInset(index, current.value)
            scaleX = geometry.labelScale(index, current.value)
            scaleY = scaleX
            alpha = geometry.edgeFade(index, current.value) * .45f
        }, contentAlignment = Alignment.Center) {
            BasicText(text = label, style = TextStyle(fontSize = 13.sp, color = color), maxLines = 1)
        }
    }
}

@Composable
private fun ScrollableSegmentIndicator(
    current: State<Float>, geometry: AdaptiveTabGeometry, direction: Float,
    motion: AdaptiveTabMotion, pressed: Boolean, style: ChannelSegmentStyle,
) {
    val density = LocalDensity.current
    val item = with(density) { geometry.item.toDp() }
    val classic = style.underline
    val enabled = style.motionEnabled
    val pressScale = animateFloatAsState(
        if (pressed && enabled) (52f / 56f) else 1f,
        if (enabled) spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMedium) else tween(0),
    )
    val stretch = animateFloatAsState(
        if (enabled) (kotlin.math.abs(motion.velocity) / 8f).coerceAtMost(1f) * .18f else 0f,
        if (enabled) spring(Spring.DampingRatioNoBouncy, Spring.StiffnessHigh) else tween(0),
    )
    Box(Modifier.width(if (classic) item * .32f else item)
        .height(if (classic) 3.dp else 32.dp)
        .graphicsLayer {
            translationX = direction * (geometry.indicator(current.value) + if (classic) geometry.item * .34f else 0f)
            translationY = if (classic) 30.dp.toPx() else 0f
            // 中间位置保持不动，只有胶囊形状随速度拉伸并回弹。
            scaleX = pressScale.value * (1f + stretch.value)
            scaleY = pressScale.value / (1f + stretch.value * .35f)
        }.then(style.indicator))
}

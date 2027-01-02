package com.aritxonly.bdfun.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aritxonly.teakui.chrome.LocalReducedMotion
import com.aritxonly.teakui.chrome.TeakChromeDefaults
import com.aritxonly.teakui.chrome.TeakMotionTokens
import com.aritxonly.teakui.material.GlassMaterialRecipe
import com.aritxonly.teakui.material.TeakGlassDefaults
import com.aritxonly.teakui.material.TeakGlassSurface
import com.aritxonly.teakui.systemMaterial
import com.kyant.shapes.Capsule
import top.yukonga.miuix.kmp.blur.Backdrop
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.sin

private val ChannelCapsuleShape = Capsule()

internal fun neoFloatingGlassVeil(isDark: Boolean): Color =
    if (isDark) Color(0x6B1C1C1E) else Color(0x8AFFFFFF)

/** 只记录各频道槽位的横向坐标与宽度，避免每帧滑动时触发整个顶栏重组。 */
private class ChannelSlotMetrics(size: Int) {
    val lefts = FloatArray(size)
    val widths = FloatArray(size)
    var version by mutableIntStateOf(0)

    fun update(index: Int, left: Float, width: Float) {
        if (index !in lefts.indices) return
        if (lefts[index] != left || widths[index] != width) {
            lefts[index] = left
            widths[index] = width
            version += 1
        }
    }

    fun interpolate(pos: Float): Pair<Float, Float>? {
        if (lefts.isEmpty()) return null
        val clamped = pos.coerceIn(0f, lefts.lastIndex.toFloat())
        val start = floor(clamped).toInt().coerceIn(0, lefts.lastIndex)
        val end = ceil(clamped).toInt().coerceIn(0, lefts.lastIndex)
        val startW = widths[start]
        val endW = widths[end]
        if (startW <= 0f || endW <= 0f) return null
        val frac = clamped - start
        return (lefts[start] + (lefts[end] - lefts[start]) * frac) to (startW + (endW - startW) * frac)
    }
}

@Composable
internal fun NeoHomeChannelStrip(
    tabs: HomeTopBarTabs,
    material: HomeTopBarMaterial,
    modifier: Modifier = Modifier,
) {
    NeoGlassChannelCapsule(
        options = tabs.options,
        selected = tabs.selected,
        onSelect = tabs.onSelect,
        recipe = material.recipe,
        backdrop = material.backdrop,
        modifier = modifier,
        position = tabs.position,
    )
}

@Composable
internal fun NeoGlassChannelCapsule(
    options: List<String>,
    selected: Int,
    onSelect: (Int) -> Unit,
    recipe: GlassMaterialRecipe,
    backdrop: Backdrop?,
    modifier: Modifier = Modifier,
    itemHorizontalPadding: Dp = 11.dp,
    position: State<Float>? = null,
) {
    val selectedIndex = selected.coerceIn(0, (options.size - 1).coerceAtLeast(0))
    val isDark = MaterialTheme.colorScheme.onSurface.luminance() > 0.5f
    val reducedMotion = LocalReducedMotion.current
    val fallbackAnim = remember { Animatable(selectedIndex.toFloat()) }
    LaunchedEffect(selectedIndex, reducedMotion, position) {
        if (position == null) {
            fallbackAnim.animateTo(
                targetValue = selectedIndex.toFloat(),
                animationSpec = TeakMotionTokens.resolveComponentSpec(
                    reducedMotion = reducedMotion,
                    visibilityThreshold = 0.001f,
                ),
            )
        }
    }
    val posState = position ?: fallbackAnim.asState()
    val velocityProvider: () -> Float = { if (position == null) fallbackAnim.velocity else 0f }
    val slots = remember(options.size) { ChannelSlotMetrics(options.size) }
    val pillColor = if (isDark) Color(0x2EFFFFFF) else Color(0x16000000)

    TeakGlassSurface(
        modifier = modifier.height(TeakChromeDefaults.currentTopBarButtonSize).systemMaterial(),
        shape = ChannelCapsuleShape,
        neutralChrome = true,
        flatBackgroundAlpha = TeakGlassDefaults.flatBackgroundAlpha(),
        recipe = recipe,
        backdrop = backdrop,
        contentAlignment = Alignment.CenterStart,
    ) {
        Row(
            modifier = Modifier
                .fillMaxHeight()
                .background(neoFloatingGlassVeil(isDark))
                .horizontalScroll(rememberScrollState())
                .padding(4.dp)
                .drawBehind {
                    // 读取 version 以在布局测量完成后重绘指示器；放在 padding 之后与 child.positionInParent() 坐标系完全一致。
                    slots.version
                    val pos = posState.value
                    val bounds = slots.interpolate(pos) ?: return@drawBehind
                    val pillHeight = size.height.coerceAtLeast(0f)
                    val velocity = velocityProvider()
                    val stretch = computeSegmentThumbStretch(pos, velocity, reducedMotion)
                    val originX = computeSegmentThumbOriginX(velocity, stretch)
                    val stretchedWidth = bounds.second * (1f + stretch)
                    val stretchedLeft = bounds.first - (stretchedWidth - bounds.second) * originX
                    drawRoundRect(
                        color = pillColor,
                        topLeft = Offset(stretchedLeft, 0f),
                        size = Size(stretchedWidth, pillHeight),
                        cornerRadius = CornerRadius(pillHeight / 2f, pillHeight / 2f),
                    )
                },
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            options.forEachIndexed { index, label ->
                NeoChannelPillItem(
                    label = label,
                    index = index,
                    position = posState,
                    horizontalPadding = itemHorizontalPadding,
                    onPlaced = { left, width -> slots.update(index, left, width) },
                    onClick = { onSelect(index) },
                )
            }
        }
    }
}

private fun computeSegmentThumbStretch(pos: Float, velocity: Float, reducedMotion: Boolean): Float {
    if (reducedMotion) return 0f
    val frac = (pos - floor(pos)).coerceIn(0f, 1f)
    val phaseStretch = sin(PI * frac).toFloat().coerceAtLeast(0f) * 0.11f
    val velocityStretch = (abs(velocity) * 0.025f).coerceIn(0f, 0.13f)
    return maxOf(phaseStretch, velocityStretch).coerceIn(0f, 0.14f)
}

private fun computeSegmentThumbOriginX(velocity: Float, stretch: Float): Float {
    if (stretch <= 0.001f || velocity == 0f) return 0.5f
    return if (velocity > 0f) 0.35f else 0.65f
}

@Composable
private fun NeoChannelPillItem(
    label: String,
    index: Int,
    position: State<Float>,
    horizontalPadding: Dp,
    onPlaced: (Float, Float) -> Unit,
    onClick: () -> Unit,
) {
    val colors = MiuixTheme.colorScheme
    val activeWeight = (1f - abs(position.value - index)).coerceIn(0f, 1f)
    val textColor = lerp(colors.onBackground.copy(alpha = 0.62f), colors.onBackground, activeWeight)
    Box(
        modifier = Modifier
            .fillMaxHeight()
            .onPlaced { coords ->
                onPlaced(coords.positionInParent().x, coords.size.width.toFloat())
            }
            .clip(ChannelCapsuleShape)
            .clickable(interactionSource = null, indication = null, onClick = onClick)
            .padding(horizontal = horizontalPadding),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = textColor,
            fontSize = 14.sp,
            fontWeight = if (activeWeight >= 0.5f) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = 1,
        )
    }
}

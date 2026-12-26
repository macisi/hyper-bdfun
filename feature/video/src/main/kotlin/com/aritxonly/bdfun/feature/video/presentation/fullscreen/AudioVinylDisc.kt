package com.aritxonly.bdfun.ui

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.aritxonly.bdfun.design.HyperCornerShape
import com.aritxonly.teakui.chrome.TeakMotion
import com.aritxonly.teakui.icons.AdaptiveTeakUIIcons.Companion.current as teakIcons
import com.aritxonly.teakui.icons.AppGlyph
import kotlinx.coroutines.isActive

/** 听视频封面视觉组件：支持标准圆角封面与黑胶唱盘平滑切换，黑胶带阻尼惯性停转与唱针抬落动效。 */
@Composable
internal fun AudioVinylDiscCover(
    cover: String,
    style: AudioCoverStyle,
    playing: Boolean,
    motion: AudioVinylMotionStateHolder,
    coverSlot: @Composable (String, Modifier) -> Unit,
    onToggleStyle: () -> Unit,
    discSize: Dp,
    albumWidth: Dp = discSize,
    albumHeight: Dp = discSize,
    albumCornerRadius: Dp = 24.dp,
    showTonearm: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val motionEnabled = TeakMotion.enabled
    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(style, playing, motionEnabled, motion, lifecycleOwner) {
        if (style != AudioCoverStyle.Vinyl || !motionEnabled) {
            motion.stepFrame(0f, playing = false, motionEnabled = false)
            return@LaunchedEffect
        }
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            var lastNanos = 0L
            while (isActive) {
                withFrameNanos { now ->
                    if (lastNanos != 0L) {
                        val dt = (now - lastNanos) / 1_000_000_000f
                        motion.stepFrame(dt, playing = playing, motionEnabled = true)
                    }
                    lastNanos = now
                }
                if (!playing && motion.velocityDegPerSec.floatValue <= 0f) break
            }
        }
    }
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (pressed) 0.94f else 1f,
        animationSpec = spring(dampingRatio = 0.74f, stiffness = 500f),
        label = "coverStylePressScale",
    )
    Box(
        modifier = modifier
            .graphicsLayer { scaleX = pressScale; scaleY = pressScale }
            .clickable(interactionSource = interaction, indication = null, onClick = onToggleStyle),
        contentAlignment = Alignment.Center,
    ) {
        Crossfade(targetState = style, animationSpec = tween(260), label = "audioCoverStyle") { target ->
            when (target) {
                AudioCoverStyle.Album -> coverSlot(
                    cover,
                    Modifier
                        .size(width = albumWidth, height = albumHeight)
                        .clip(HyperCornerShape(albumCornerRadius))
                        .border(1.dp, Color.White.copy(alpha = 0.14f), HyperCornerShape(albumCornerRadius))
                        .background(Color.White.copy(alpha = 0.08f)),
                )
                AudioCoverStyle.Vinyl -> VinylPlatterView(
                    cover = cover,
                    discSize = discSize,
                    playing = playing,
                    rotationDeg = { motion.rotationDeg.floatValue },
                    coverSlot = coverSlot,
                    showTonearm = showTonearm,
                )
            }
        }
    }
}

@Composable
private fun VinylPlatterView(
    cover: String,
    discSize: Dp,
    playing: Boolean,
    rotationDeg: () -> Float,
    coverSlot: @Composable (String, Modifier) -> Unit,
    showTonearm: Boolean,
) {
    val tonearmAngle by animateFloatAsState(
        targetValue = if (playing) 0f else -26f,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = 260f),
        label = "vinylTonearmAngle",
    )
    Box(modifier = Modifier.size(discSize), contentAlignment = Alignment.Center) {
        Spacer(
            modifier = Modifier
                .fillMaxSize()
                .drawWithCache {
                    val radius = size.minDimension * 0.48f
                    val center = Offset(size.width / 2f, size.height / 2f)
                    val platterBrush = Brush.radialGradient(
                        colors = listOf(Color(0xFF1A1C22), Color(0xFF0E0F13), Color(0xFF181A20)),
                        center = center,
                        radius = radius,
                    )
                    val grooveColor = Color.White.copy(alpha = 0.05f)
                    val rimColor = Color.White.copy(alpha = 0.14f)
                    val grooveStroke = Stroke(width = 1.dp.toPx())
                    val rimStroke = Stroke(width = 1.4.dp.toPx())
                    onDrawBehind {
                        drawCircle(brush = platterBrush, radius = radius, center = center)
                        for (step in 0 until 6) {
                            drawCircle(
                                color = grooveColor,
                                radius = radius * (0.64f + step * 0.055f),
                                center = center,
                                style = grooveStroke,
                            )
                        }
                        drawCircle(color = rimColor, radius = radius, center = center, style = rimStroke)
                    }
                },
        )
        val innerSize = discSize * 0.56f
        coverSlot(
            cover,
            Modifier
                .size(innerSize)
                .graphicsLayer {
                    rotationZ = rotationDeg()
                    shape = CircleShape
                    clip = true
                }
                .border(1.5.dp, Color.Black.copy(alpha = 0.65f), CircleShape)
                .background(Color.White.copy(alpha = 0.08f)),
        )
        Box(
            modifier = Modifier
                .size(discSize * 0.08f)
                .clip(CircleShape)
                .background(Color(0xFF111216))
                .border(1.5.dp, Color.White.copy(alpha = 0.55f), CircleShape),
        )
        if (showTonearm) {
            VinylTonearmCanvas(
                angleDeg = { tonearmAngle },
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

@Composable
private fun VinylTonearmCanvas(angleDeg: () -> Float, modifier: Modifier) {
    Canvas(modifier = modifier) {
        val pivot = Offset(size.width * 0.86f, size.height * 0.10f)
        val armLen = size.minDimension * 0.34f
        val rad = Math.toRadians(128.0 + angleDeg())
        val tip = Offset(
            x = pivot.x + (kotlin.math.cos(rad) * armLen).toFloat(),
            y = pivot.y + (kotlin.math.sin(rad) * armLen).toFloat(),
        )
        drawLine(
            color = Color.Black.copy(alpha = 0.45f),
            start = pivot + Offset(2f, 4f),
            end = tip + Offset(2f, 4f),
            strokeWidth = 4.dp.toPx(),
            cap = StrokeCap.Round,
        )
        drawLine(
            color = Color(0xFFE6E8EE),
            start = pivot,
            end = tip,
            strokeWidth = 3.2.dp.toPx(),
            cap = StrokeCap.Round,
        )
        drawCircle(color = Color(0xFFCED2DC), radius = 6.dp.toPx(), center = pivot)
        drawCircle(color = Color(0xFF22252E), radius = 2.5.dp.toPx(), center = pivot)
    }
}

@Composable
internal fun AudioCoverStyleTogglePill(
    style: AudioCoverStyle,
    accentColor: Color,
    compact: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val label = if (style == AudioCoverStyle.Vinyl) "黑胶" else "封面"
    Row(
        modifier = modifier
            .clip(HyperCornerShape(100.dp))
            .background(Color.White.copy(alpha = 0.12f))
            .border(1.dp, Color.White.copy(alpha = 0.15f), HyperCornerShape(100.dp))
            .clickable(interactionSource = null, indication = null, onClick = onToggle)
            .padding(horizontal = if (compact) 8.dp else 11.dp, vertical = if (compact) 4.dp else 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        AppGlyph(teakIcons.drawables.Palette, accentColor, size = if (compact) 12.dp else 14.dp)
        Text(
            text = label,
            color = Color.White.copy(alpha = 0.92f),
            fontSize = if (compact) 10.5.sp else 11.5.sp,
            fontWeight = FontWeight.Medium,
        )
    }
}

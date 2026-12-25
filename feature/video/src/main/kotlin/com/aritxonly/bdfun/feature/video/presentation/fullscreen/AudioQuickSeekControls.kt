package com.aritxonly.bdfun.ui

import android.os.SystemClock
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aritxonly.bdfun.core.domain.AudioQuickSeekAccumulator
import com.aritxonly.bdfun.core.domain.formatAudioQuickSeekLabel
import com.aritxonly.bdfun.design.HyperCornerShape
import com.aritxonly.teakui.theme.LocalHapticsEnabled
import kotlinx.coroutines.delay

internal class AudioQuickSeekController(
    private val accumulator: AudioQuickSeekAccumulator,
    private val onSeek: (Long) -> Unit,
    private val onHaptic: () -> Unit,
) {
    var feedbackLabel by mutableStateOf<String?>(null)
        private set
    var feedbackRevision by mutableIntStateOf(0)
        private set

    fun step(positionMs: Long, durationMs: Long, deltaMs: Long) {
        val outcome = accumulator.step(SystemClock.elapsedRealtime(), positionMs, durationMs, deltaMs)
        feedbackLabel = formatAudioQuickSeekLabel(outcome.accumulatedDeltaMs)
        feedbackRevision++
        onHaptic()
        onSeek(outcome.targetMs)
    }

    fun clearFeedback() {
        feedbackLabel = null
        accumulator.reset()
    }
}

@Composable
internal fun rememberAudioQuickSeekController(onSeek: (Long) -> Unit): AudioQuickSeekController {
    val context = LocalContext.current
    val view = LocalView.current
    val hapticsEnabled = LocalHapticsEnabled.current
    val haptics = remember(context, hapticsEnabled, view) { VideoActionHaptics(context, hapticsEnabled, view) }
    val controller = remember(onSeek, haptics) {
        AudioQuickSeekController(
            accumulator = AudioQuickSeekAccumulator(),
            onSeek = onSeek,
            onHaptic = { haptics.stepDetent() },
        )
    }
    LaunchedEffect(controller.feedbackRevision) {
        if (controller.feedbackRevision > 0) {
            delay(950L)
            controller.clearFeedback()
        }
    }
    return controller
}

@Composable
internal fun AudioQuickSeekButton(
    forward: Boolean,
    buttonSize: Dp,
    iconSize: Dp,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.90f else 1f,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 550f),
        label = "audioQuickSeekScale",
    )
    val label = if (forward) "前进 15 秒" else "后退 15 秒"
    Box(
        modifier = modifier
            .size(buttonSize)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.14f))
            .semantics { contentDescription = label }
            .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        AudioQuickSeekArcGlyph(forward, Color.White.copy(alpha = 0.94f), Modifier.size(iconSize))
        Text(
            text = "15",
            color = Color.White,
            fontSize = if (buttonSize >= 42.dp) 10.sp else 8.5.sp,
            fontWeight = FontWeight.Bold,
            lineHeight = 10.sp,
            modifier = Modifier.graphicsLayer { translationY = 1.dp.toPx() },
        )
    }
}

@Composable
private fun AudioQuickSeekArcGlyph(forward: Boolean, tint: Color, modifier: Modifier) {
    Canvas(modifier = modifier) {
        val strokeWidth = size.minDimension * 0.09f
        val inset = strokeWidth * 1.4f
        val arcSize = Size(size.width - inset * 2f, size.height - inset * 2f)
        val topLeft = Offset(inset, inset)
        // 顺时针（前进）/ 逆时针（后退）绘制顶部留口圆弧，中心嵌入「15」。
        drawArc(
            color = tint,
            startAngle = if (forward) -65f else -115f,
            sweepAngle = if (forward) 295f else -295f,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
        )
        val tipX = if (forward) topLeft.x + arcSize.width * 0.78f else topLeft.x + arcSize.width * 0.22f
        val tipY = topLeft.y + arcSize.height * 0.12f
        val arm = size.minDimension * 0.15f
        val arrow = Path().apply {
            if (forward) {
                moveTo(tipX - arm * 0.9f, tipY - arm * 0.55f)
                lineTo(tipX, tipY)
                lineTo(tipX - arm * 0.25f, tipY + arm * 0.9f)
            } else {
                moveTo(tipX + arm * 0.9f, tipY - arm * 0.55f)
                lineTo(tipX, tipY)
                lineTo(tipX + arm * 0.25f, tipY + arm * 0.9f)
            }
        }
        drawPath(
            path = arrow,
            color = tint,
            style = Stroke(width = strokeWidth, cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
    }
}

@Composable
internal fun AudioQuickSeekFeedbackPill(label: String?, modifier: Modifier = Modifier) {
    AnimatedVisibility(
        visible = !label.isNullOrBlank(),
        enter = fadeIn(tween(120)) + scaleIn(tween(140), initialScale = 0.92f),
        exit = fadeOut(tween(180)) + scaleOut(tween(160), targetScale = 0.95f),
        modifier = modifier,
    ) {
        Box(
            modifier = Modifier
                .clip(HyperCornerShape(100.dp))
                .background(Color.Black.copy(alpha = 0.58f))
                .border(1.dp, Color.White.copy(alpha = 0.18f), HyperCornerShape(100.dp))
                .padding(horizontal = 14.dp, vertical = 6.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = label.orEmpty(),
                color = Color.White,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
            )
        }
    }
}

/** 听视频背景双击手势：左侧后退 15s、中间播放/暂停、右侧前进 15s。 */
internal fun Modifier.audioQuickSeekDoubleTap(
    onRewind: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onForward: () -> Unit,
): Modifier = pointerInput(onRewind, onTogglePlayPause, onForward) {
    detectTapGestures(
        onDoubleTap = { offset ->
            val ratio = if (size.width > 0) offset.x / size.width.toFloat() else 0.5f
            when {
                ratio < 0.38f -> onRewind()
                ratio > 0.62f -> onForward()
                else -> onTogglePlayPause()
            }
        },
    )
}

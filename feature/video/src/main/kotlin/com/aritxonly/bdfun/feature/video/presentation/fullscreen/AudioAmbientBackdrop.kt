package com.aritxonly.bdfun.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.aritxonly.bdfun.core.domain.AudioAmbientPalette
import com.aritxonly.bdfun.core.domain.DefaultAudioAmbientPalette
import com.aritxonly.teakui.chrome.TeakMotion
import kotlinx.coroutines.isActive
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private const val AMBIENT_STEP_MIN_NANOS = 40_000_000L

private class AudioBackdropMotionStateHolder {
    val phaseRad = mutableFloatStateOf(0f)
}

/** 封面主色调动态氛围光背景：3 组低饱和径向光斑随 Lissajous 轨迹缓慢漂移，不可见/暂停时冻结省电。 */
@Composable
internal fun AudioBackdropLayer(
    cover: String,
    image: @Composable (String, Modifier) -> Unit,
    playing: Boolean = true,
    palette: AudioAmbientPalette = DefaultAudioAmbientPalette,
    alpha: Float = 0.52f,
    topAlpha: Float = 0.22f,
    bottomAlpha: Float = 0.88f,
) {
    val primaryColor by animateColorAsState(Color(palette.primaryArgb), tween(650), label = "ambientPrimary")
    val secondaryColor by animateColorAsState(Color(palette.secondaryArgb), tween(650), label = "ambientSecondary")
    val accentColor by animateColorAsState(Color(palette.accentArgb), tween(650), label = "ambientAccent")
    val motionState = remember { AudioBackdropMotionStateHolder() }
    val animateMotion = playing && TeakMotion.enabled
    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(animateMotion, lifecycleOwner) {
        if (!animateMotion) return@LaunchedEffect
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            var lastNanos = 0L
            var lastPublishNanos = 0L
            var pendingPhase = motionState.phaseRad.floatValue
            while (isActive) {
                withFrameNanos { now ->
                    if (lastNanos != 0L) {
                        val dt = ((now - lastNanos) / 1_000_000_000f).coerceIn(0f, 0.05f)
                        pendingPhase = (pendingPhase + dt * 0.22f) % (2f * PI.toFloat() * 10f)
                        if (lastPublishNanos == 0L || now - lastPublishNanos >= AMBIENT_STEP_MIN_NANOS) {
                            motionState.phaseRad.floatValue = pendingPhase
                            lastPublishNanos = now
                        }
                    } else {
                        lastPublishNanos = now
                    }
                    lastNanos = now
                }
            }
        }
    }
    Box(modifier = Modifier.fillMaxSize().background(Color(0xFF08090D))) {
        image(cover, Modifier.fillMaxSize().graphicsLayer { this.alpha = (alpha * 0.72f).coerceIn(0.18f, 0.45f) })
        AmbientMeshGlowSpacer(motionState, primaryColor, secondaryColor, accentColor, topAlpha, bottomAlpha)
    }
}

@Composable
private fun AmbientMeshGlowSpacer(
    motionState: AudioBackdropMotionStateHolder,
    primaryColor: Color,
    secondaryColor: Color,
    accentColor: Color,
    topAlpha: Float,
    bottomAlpha: Float,
) {
    Spacer(
        modifier = Modifier
            .fillMaxSize()
            .drawWithCache {
                val w = size.width
                val h = size.height
                val r1 = maxOf(w, h) * 0.68f
                val r2 = r1 * 0.92f
                val r3 = r1 * 0.65f
                val brush1 = Brush.radialGradient(
                    colors = listOf(primaryColor.copy(alpha = 0.78f), Color.Transparent),
                    center = Offset.Zero,
                    radius = r1,
                )
                val brush2 = Brush.radialGradient(
                    colors = listOf(secondaryColor.copy(alpha = 0.74f), Color.Transparent),
                    center = Offset.Zero,
                    radius = r2,
                )
                val brush3 = Brush.radialGradient(
                    colors = listOf(accentColor.copy(alpha = 0.24f), Color.Transparent),
                    center = Offset.Zero,
                    radius = r3,
                )
                val scrim = Brush.verticalGradient(
                    0f to Color.Black.copy(alpha = topAlpha),
                    0.55f to Color.Black.copy(alpha = 0.28f),
                    1f to Color.Black.copy(alpha = bottomAlpha),
                )
                onDrawBehind {
                    val phase = motionState.phaseRad.floatValue
                    translate(w * (0.28f + 0.14f * cos(phase)), h * (0.30f + 0.12f * sin(phase * 0.7f))) {
                        drawCircle(brush = brush1, radius = r1, center = Offset.Zero)
                    }
                    translate(w * (0.76f + 0.12f * sin(phase * 0.85f)), h * (0.64f + 0.14f * cos(phase * 0.65f))) {
                        drawCircle(brush = brush2, radius = r2, center = Offset.Zero)
                    }
                    translate(w * (0.50f + 0.16f * sin(phase * 0.55f + 1.2f)), h * (0.45f + 0.10f * cos(phase * 0.9f))) {
                        drawCircle(brush = brush3, radius = r3, center = Offset.Zero)
                    }
                    drawRect(scrim)
                }
            },
    )
}

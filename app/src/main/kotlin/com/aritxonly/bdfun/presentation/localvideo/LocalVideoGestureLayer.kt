package com.aritxonly.bdfun.presentation.localvideo

import android.app.Activity
import android.content.Context
import android.media.AudioManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aritxonly.bdfun.core.domain.LOCAL_VIDEO_BOOST_SPEED
import com.aritxonly.bdfun.core.domain.clampLocalSeekMs
import com.aritxonly.bdfun.core.domain.formatLocalDurationMs
import com.aritxonly.bdfun.core.domain.formatLocalSpeedLabel
import com.aritxonly.bdfun.design.applyWindowBrightness
import com.aritxonly.bdfun.design.currentWindowBrightness
import com.kyant.shapes.Capsule
import kotlin.math.abs
import kotlin.math.roundToInt

internal sealed interface LocalGestureHud {
    data class Seek(val positionMs: Long, val deltaMs: Long, val durationMs: Long) : LocalGestureHud
    data class Brightness(val percent: Int) : LocalGestureHud
    data class Volume(val percent: Int) : LocalGestureHud
    data class Boost(val speed: Float) : LocalGestureHud
}

private enum class DragMode { None, Horizontal, Brightness, Volume }

@Composable
internal fun LocalVideoGestureLayer(
    locked: Boolean,
    playing: Boolean,
    positionMs: Long,
    durationMs: Long,
    speed: Float,
    onToggleControls: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onBoostChanged: (Boolean) -> Unit,
    onSeekCommit: (Long) -> Unit,
    onHudChange: (LocalGestureHud?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    val currentLocked by rememberUpdatedState(locked)
    val currentPlaying by rememberUpdatedState(playing)
    val currentPos by rememberUpdatedState(positionMs)
    val currentDur by rememberUpdatedState(durationMs)
    val currentSpeed by rememberUpdatedState(speed)
    Box(
        modifier = modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                detectTapGestures(
                    onTap = { onToggleControls() },
                    onDoubleTap = { if (!currentLocked) onTogglePlayPause() },
                    onLongPress = {
                        if (!currentLocked && currentPlaying) {
                            val boost = maxOf(LOCAL_VIDEO_BOOST_SPEED, currentSpeed)
                            onBoostChanged(true)
                            onHudChange(LocalGestureHud.Boost(boost))
                        }
                    },
                    onPress = {
                        tryAwaitRelease()
                        if (!currentLocked) {
                            onBoostChanged(false)
                            onHudChange(null)
                        }
                    },
                )
            }
            .pointerInput(activity, audioManager) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    if (currentLocked) return@awaitEachGesture
                    handleDragGesture(
                        startX = down.position.x,
                        startY = down.position.y,
                        width = size.width.coerceAtLeast(1),
                        height = size.height.coerceAtLeast(1),
                        activity = activity,
                        audioManager = audioManager,
                        positionMs = currentPos,
                        durationMs = currentDur,
                        onSeekCommit = onSeekCommit,
                        onHudChange = onHudChange,
                    )
                }
            },
    )
}

private suspend fun androidx.compose.ui.input.pointer.AwaitPointerEventScope.handleDragGesture(
    startX: Float,
    startY: Float,
    width: Int,
    height: Int,
    activity: Activity?,
    audioManager: AudioManager?,
    positionMs: Long,
    durationMs: Long,
    onSeekCommit: (Long) -> Unit,
    onHudChange: (LocalGestureHud?) -> Unit,
) {
    val touchSlop = viewConfiguration.touchSlop
    var mode = DragMode.None
    var startBrightness = 0.5f
    var startVolumeRatio = 0.5f
    var pendingSeekMs = positionMs
    val maxVolume = audioManager?.getStreamMaxVolume(AudioManager.STREAM_MUSIC)?.coerceAtLeast(1) ?: 15
    while (true) {
        val event = awaitPointerEvent()
        val change = event.changes.firstOrNull() ?: break
        if (!change.pressed) break
        val dx = change.position.x - startX
        val dy = change.position.y - startY
        if (mode == DragMode.None) {
            if (abs(dx) < touchSlop && abs(dy) < touchSlop) continue
            mode = when {
                abs(dx) > abs(dy) && durationMs > 0L -> DragMode.Horizontal
                abs(dy) > abs(dx) && startX < width / 2f -> DragMode.Brightness.also {
                    startBrightness = currentWindowBrightness(activity)
                }
                abs(dy) > abs(dx) -> DragMode.Volume.also {
                    val currentVol = audioManager?.getStreamVolume(AudioManager.STREAM_MUSIC) ?: 0
                    startVolumeRatio = currentVol.toFloat() / maxVolume.toFloat()
                }
                else -> DragMode.None
            }
        }
        when (mode) {
            DragMode.Horizontal -> {
                val range = minOf(90_000L, maxOf(20_000L, durationMs / 2L))
                val delta = ((dx / width.toFloat()) * range).toLong()
                pendingSeekMs = clampLocalSeekMs(positionMs + delta, durationMs)
                onHudChange(LocalGestureHud.Seek(pendingSeekMs, pendingSeekMs - positionMs, durationMs))
                change.consume()
            }
            DragMode.Brightness -> {
                val next = (startBrightness - dy / (height * 0.7f)).coerceIn(0f, 1f)
                applyWindowBrightness(activity, next, -dy)
                onHudChange(LocalGestureHud.Brightness((next * 100f).roundToInt()))
                change.consume()
            }
            DragMode.Volume -> {
                val next = (startVolumeRatio - dy / (height * 0.7f)).coerceIn(0f, 1f)
                audioManager?.setStreamVolume(AudioManager.STREAM_MUSIC, (next * maxVolume).roundToInt(), 0)
                onHudChange(LocalGestureHud.Volume((next * 100f).roundToInt()))
                change.consume()
            }
            DragMode.None -> Unit
        }
    }
    if (mode == DragMode.Horizontal) onSeekCommit(pendingSeekMs)
    if (mode != DragMode.None) onHudChange(null)
}

@Composable
internal fun BoxScope.LocalGestureHudPill(hud: LocalGestureHud?) {
    AnimatedVisibility(
        visible = hud != null,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = Modifier.align(Alignment.Center),
    ) {
        val text = when (val item = hud) {
            is LocalGestureHud.Seek -> {
                val sign = if (item.deltaMs >= 0L) "+" else "-"
                "${formatLocalDurationMs(item.positionMs)} / ${formatLocalDurationMs(item.durationMs)}  ($sign${formatLocalDurationMs(abs(item.deltaMs))})"
            }
            is LocalGestureHud.Brightness -> "亮度 ${item.percent}%"
            is LocalGestureHud.Volume -> "音量 ${item.percent}%"
            is LocalGestureHud.Boost -> "${formatLocalSpeedLabel(item.speed)} 倍速播放中"
            null -> ""
        }
        Box(
            modifier = Modifier
                .clip(Capsule())
                .background(Color.Black.copy(alpha = 0.68f))
                .padding(horizontal = 18.dp, vertical = 10.dp),
        ) {
            Text(text = text, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Medium)
        }
    }
}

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
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerInputChange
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
import com.aritxonly.bdfun.feature.localvideo.application.LocalGestureHud
import com.kyant.shapes.Capsule
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private enum class DragMode { None, Horizontal, Brightness, Volume }

private class GestureCallbacks(
    val onToggleControls: () -> Unit,
    val onTogglePlayPause: () -> Unit,
    val onBoostChanged: (Boolean) -> Unit,
    val onSeekCommit: (Long) -> Unit,
    val onHudChange: (LocalGestureHud?) -> Unit,
)

private class TapTracker {
    var pendingSingleTap: Job? = null
}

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
    val tapScope = rememberCoroutineScope()
    val tapTracker = remember { TapTracker() }
    val currentLocked by rememberUpdatedState(locked)
    val currentPlaying by rememberUpdatedState(playing)
    val currentPos by rememberUpdatedState(positionMs)
    val currentDur by rememberUpdatedState(durationMs)
    val currentSpeed by rememberUpdatedState(speed)
    val callbacks = rememberUpdatedState(
        GestureCallbacks(onToggleControls, onTogglePlayPause, onBoostChanged, onSeekCommit, onHudChange),
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .pointerInput(activity, audioManager) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val cb = callbacks.value
                    val first = awaitInitialClassification(down, currentLocked, currentPlaying, currentSpeed, cb)
                    when (first) {
                        is InitialOutcome.Tap -> handleTap(tapScope, tapTracker, currentLocked, viewConfiguration.doubleTapTimeoutMillis, cb)
                        InitialOutcome.Boost -> handleBoostUntilRelease(cb)
                        is InitialOutcome.Drag -> handleDrag(
                            first.mode, first.change, down.position.x, down.position.y,
                            size.width.coerceAtLeast(1), size.height.coerceAtLeast(1),
                            activity, audioManager, currentPos, currentDur, cb,
                        )
                    }
                }
            },
    )
}

private sealed interface InitialOutcome {
    data object Tap : InitialOutcome
    data object Boost : InitialOutcome
    data class Drag(val mode: DragMode, val change: PointerInputChange) : InitialOutcome
}

private suspend fun AwaitPointerEventScope.awaitInitialClassification(
    down: PointerInputChange,
    locked: Boolean,
    playing: Boolean,
    speed: Float,
    cb: GestureCallbacks,
): InitialOutcome {
    val touchSlop = viewConfiguration.touchSlop
    val longPressMs = viewConfiguration.longPressTimeoutMillis
    val startX = down.position.x
    val startY = down.position.y
    val deadline = down.uptimeMillis + longPressMs
    while (true) {
        val remaining = (deadline - currentEvent.changes.firstOrNull()?.uptimeMillis.let { it ?: down.uptimeMillis }).coerceAtLeast(1L)
        val event = withTimeoutOrNull(remaining) { awaitPointerEvent() }
        if (event == null) {
            if (!locked && playing) {
                cb.onBoostChanged(true)
                cb.onHudChange(LocalGestureHud.Boost(maxOf(LOCAL_VIDEO_BOOST_SPEED, speed)))
                return InitialOutcome.Boost
            }
            return waitForReleaseAsTap()
        }
        val change = event.changes.firstOrNull() ?: return InitialOutcome.Tap
        if (!change.pressed) return InitialOutcome.Tap
        val dx = change.position.x - startX
        val dy = change.position.y - startY
        if (!locked && (abs(dx) > touchSlop || abs(dy) > touchSlop)) {
            val mode = when {
                abs(dx) > abs(dy) -> DragMode.Horizontal
                startX < size.width / 2f -> DragMode.Brightness
                else -> DragMode.Volume
            }
            return InitialOutcome.Drag(mode, change)
        }
    }
}

private suspend fun AwaitPointerEventScope.waitForReleaseAsTap(): InitialOutcome {
    while (true) {
        val change = awaitPointerEvent().changes.firstOrNull() ?: break
        if (!change.pressed) break
    }
    return InitialOutcome.Tap
}

private suspend fun AwaitPointerEventScope.handleBoostUntilRelease(cb: GestureCallbacks) {
    while (true) {
        val change = awaitPointerEvent().changes.firstOrNull() ?: break
        change.consume()
        if (!change.pressed) break
    }
    cb.onBoostChanged(false)
    cb.onHudChange(null)
}

private fun handleTap(
    scope: kotlinx.coroutines.CoroutineScope,
    tracker: TapTracker,
    locked: Boolean,
    doubleTapTimeoutMs: Long,
    cb: GestureCallbacks,
) {
    val existing = tracker.pendingSingleTap
    if (!locked && existing != null && existing.isActive) {
        existing.cancel()
        tracker.pendingSingleTap = null
        cb.onTogglePlayPause()
        return
    }
    existing?.cancel()
    tracker.pendingSingleTap = scope.launch {
        if (!locked) delay(doubleTapTimeoutMs)
        tracker.pendingSingleTap = null
        cb.onToggleControls()
    }
}

private suspend fun AwaitPointerEventScope.handleDrag(
    mode: DragMode,
    initialChange: PointerInputChange,
    startX: Float,
    startY: Float,
    width: Int,
    height: Int,
    activity: Activity?,
    audioManager: AudioManager?,
    positionMs: Long,
    durationMs: Long,
    cb: GestureCallbacks,
) {
    if (mode == DragMode.Horizontal && durationMs <= 0L) return
    val maxVolume = audioManager?.getStreamMaxVolume(AudioManager.STREAM_MUSIC)?.coerceAtLeast(1) ?: 15
    val startBrightness = if (mode == DragMode.Brightness) currentWindowBrightness(activity) else 0.5f
    val startVolumeRatio = if (mode == DragMode.Volume) {
        (audioManager?.getStreamVolume(AudioManager.STREAM_MUSIC) ?: 0).toFloat() / maxVolume.toFloat()
    } else 0.5f
    var pendingSeekMs = positionMs
    fun apply(change: PointerInputChange) {
        val dx = change.position.x - startX
        val dy = change.position.y - startY
        when (mode) {
            DragMode.Horizontal -> {
                val range = minOf(90_000L, maxOf(20_000L, durationMs / 2L))
                pendingSeekMs = clampLocalSeekMs(positionMs + ((dx / width.toFloat()) * range).toLong(), durationMs)
                cb.onHudChange(LocalGestureHud.Seek(pendingSeekMs, pendingSeekMs - positionMs, durationMs))
            }
            DragMode.Brightness -> {
                val next = (startBrightness - dy / (height * 0.7f)).coerceIn(0f, 1f)
                applyWindowBrightness(activity, next, -dy)
                cb.onHudChange(LocalGestureHud.Brightness((next * 100f).roundToInt()))
            }
            DragMode.Volume -> {
                val next = (startVolumeRatio - dy / (height * 0.7f)).coerceIn(0f, 1f)
                audioManager?.setStreamVolume(AudioManager.STREAM_MUSIC, (next * maxVolume).roundToInt(), 0)
                cb.onHudChange(LocalGestureHud.Volume((next * 100f).roundToInt()))
            }
            DragMode.None -> Unit
        }
        change.consume()
    }
    apply(initialChange)
    while (true) {
        val change = awaitPointerEvent().changes.firstOrNull() ?: break
        if (!change.pressed) break
        apply(change)
    }
    if (mode == DragMode.Horizontal) cb.onSeekCommit(pendingSeekMs)
    cb.onHudChange(null)
}

@Composable
internal fun BoxScope.LocalGestureHudPill(hud: LocalGestureHud?) {
    AnimatedVisibility(visible = hud != null, enter = fadeIn(), exit = fadeOut(), modifier = Modifier.align(Alignment.Center)) {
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
            modifier = Modifier.clip(Capsule()).background(Color.Black.copy(alpha = 0.68f)).padding(horizontal = 18.dp, vertical = 10.dp),
        ) { Text(text = text, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Medium) }
    }
}

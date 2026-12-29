package com.aritxonly.bdfun.ui

import android.app.Activity
import android.content.Context
import android.media.AudioManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.aritxonly.bdfun.core.application.PlaybackController
import com.aritxonly.bdfun.core.domain.RatioBoundaryTracker
import com.aritxonly.bdfun.core.domain.SeekBoundaryTickTracker
import com.aritxonly.bdfun.core.domain.SeekScrubTickTracker
import com.aritxonly.bdfun.core.domain.computeHorizontalSeekDeltaMs
import com.aritxonly.bdfun.core.domain.isSeekCancelArmed
import com.aritxonly.bdfun.core.model.video.SponsorSegment
import com.aritxonly.bdfun.core.model.video.VideoChapter
import kotlin.math.roundToInt

@Composable
internal fun playerInteractionModifier(
    playback: PlaybackController,
    ui: VideoPlayerUiStateHolder,
    fullscreen: Boolean,
    page: PlayerPageHost, options: PlayerGestureOptions,
    onToggleFullscreen: () -> Unit,
    chapters: List<VideoChapter> = emptyList(),
    sponsorSegments: List<SponsorSegment> = emptyList(),
    onRewindSeek: (Long, Long) -> Unit = { _, _ -> },
): Modifier {
    val context = LocalContext.current
    val audio = remember { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }
    val density = LocalDensity.current
    val controlTopPx = with(density) { (if (fullscreen) 64.dp else 32.dp).toPx() }
    val controlBottomPx = with(density) { (if (fullscreen) 118.dp else 42.dp).toPx() }
    val cancelThresholdPx = with(density) { 56.dp.toPx() }
    val panel by ui.fsPanel
    val input by ui.fsInputOpen
    val audioOnly by ui.fsAudioOnly
    val locked by ui.fsLocked
    val bindings = remember(playback, ui, page, options, controlTopPx, controlBottomPx, cancelThresholdPx, onToggleFullscreen) {
        VideoPlayerGestureBindings(context, audio, playback, ui, page, options, controlTopPx, controlBottomPx, cancelThresholdPx, onToggleFullscreen)
    }
    bindings.chapters = chapters
    bindings.sponsorSegments = sponsorSegments
    bindings.onRewindSeek = onRewindSeek
    return if (panel == FullscreenPanel.None && !input && !audioOnly && !locked) {
        Modifier.playerGestures(
            bindings.create(),
            options.verticalGesturesEnabled,
            fullscreen,
        )
    } else {
        Modifier
    }
}

private class VideoPlayerGestureBindings(
    private val context: Context,
    private val audio: AudioManager,
    private val playback: PlaybackController,
    private val ui: VideoPlayerUiStateHolder,
    private val page: PlayerPageHost, private val options: PlayerGestureOptions,
    private val controlTopPx: Float,
    private val controlBottomPx: Float,
    private val cancelThresholdPx: Float,
    private val onToggleFullscreen: () -> Unit,
) {
    var chapters: List<VideoChapter> = emptyList()
    var sponsorSegments: List<SponsorSegment> = emptyList()
    var onRewindSeek: (Long, Long) -> Unit = { _, _ -> }
    private val boundaryTracker = SeekBoundaryTickTracker()
    private val scrubTracker = SeekScrubTickTracker()
    private val verticalEdgeTracker = RatioBoundaryTracker()
    private var lastScrubPreviewMs = -1L
    private val activity = context as? Activity
    private val PlayerUiState get() = page
    private val playing get() = playback.state.value.playing
    private var controlsVisible by ui.controlsVisible
    private var boostSpeed by ui.boostSpeed
    private var boosting by ui.boosting
    private var speed by ui.speed
    private var fsSeekLook by ui.fsSeekLook
    private var fsScrubbing by ui.fsScrubbing
    private var seekBaseMs by ui.seekBaseMs
    private var seekPreviewMs by ui.seekPreviewMs
    private var seekCancelArmed by ui.seekCancelArmed
    private var seekBarAnchorRatio by ui.seekBarAnchorRatio
    private var dragBase by ui.dragBase
    private var brightnessTip by ui.brightnessTip
    private var volumeTip by ui.volumeTip

    private fun touch() { ui.interactionTick.intValue++ }

    private val onTap: () -> Unit = {
        controlsVisible = !controlsVisible
        touch()
    }

    private val onDoubleTap: () -> Unit = {
        togglePlay(playback, playing)
        touch()
    }

    private val onLongPressStart: () -> Unit = {
        if (playing) {
            boostSpeed = options.boostDefaultSpeed()
            // 先让播放器收到倍速，再触发界面状态，减少“先震动、后加速”的感觉。
            playback.setSpeed(boostSpeed)
            boosting = true
            // 触发加速的瞬间震一下，确认手势已生效
            if (options.hapticsEnabled()) buzzDevice(context)
            // 面板/控件开着时直接收起，把画面让出来
            controlsVisible = false
            PlayerUiState.controlsVisible = false
        }
    }

    private val onLongPressEnd: () -> Unit = {
        playback.setSpeed(speed)
        boosting = false
    }

    private val onDragStart: (Boolean, Boolean, Boolean) -> Unit = { leftSide, horizontal, verticalAllowed ->
        if (horizontal) {
            fsSeekLook = 0f
            fsScrubbing = true
            seekCancelArmed = false
            seekBarAnchorRatio = -1f
            boundaryTracker.reset()
            seekBaseMs = playback.refresh().positionMs
            scrubTracker.start(seekBaseMs)
            seekPreviewMs = seekBaseMs
            lastScrubPreviewMs = seekBaseMs
            controlsVisible = true
            PlayerUiState.controlsVisible = true
            touch()
        } else if (verticalAllowed) {
            dragBase = if (leftSide) {
                com.aritxonly.bdfun.design.currentWindowBrightness(activity)
            } else {
                currentVolumeRatio(audio)
            }
            verticalEdgeTracker.reset(dragBase)
            if (leftSide) {
                brightnessTip = dragBase
            } else {
                volumeTip = dragBase
            }
        }
    }

    private val onDrag: (Boolean, Float) -> Unit = { leftSide, totalDy ->
        val next = (dragBase - totalDy / 1200f).coerceIn(0f, 1f)
        if (options.hapticsEnabled() && verticalEdgeTracker.onValue(next)) {
            VideoActionHaptics(context, enabled = true, view = activity?.window?.decorView).boundaryLimit()
        }
        if (leftSide) {
            com.aritxonly.bdfun.design.applyWindowBrightness(activity, next, totalDy)
            brightnessTip = next
        } else {
            setVolumeRatio(audio, next)
            volumeTip = next
        }
    }

    private val onHorizontalDrag: (Float) -> Unit = { fraction ->
        fsSeekLook = (fraction / 0.04f).coerceIn(-1f, 1f)
        val duration = playback.refresh().durationMs.coerceAtLeast(0L)
        if (duration > 0) {
            val delta = computeHorizontalSeekDeltaMs(fraction, duration)
            val nextMs = (seekBaseMs + delta).coerceIn(0L, duration)
            if (options.hapticsEnabled() && !seekCancelArmed) {
                val nowMs = android.os.SystemClock.elapsedRealtime()
                val boundaryTick = boundaryTracker.onScrub(
                    previousMs = lastScrubPreviewMs,
                    currentMs = nextMs,
                    chapters = chapters,
                    sponsorSegments = sponsorSegments,
                    nowMs = nowMs,
                )
                if (boundaryTick) {
                    scrubTracker.suppress(nextMs, nowMs)
                    VideoActionHaptics(context, enabled = true).seekTick()
                } else if (scrubTracker.onScrub(nextMs, duration, nowMs)) {
                    VideoActionHaptics(context, enabled = true).stepDetent()
                }
            }
            lastScrubPreviewMs = nextMs
            seekPreviewMs = nextMs
        }
    }

    private val onHorizontalDragDy: (Float) -> Unit = { totalDy ->
        val nextArmed = isSeekCancelArmed(totalDy, cancelThresholdPx, seekCancelArmed)
        if (nextArmed != seekCancelArmed) {
            seekCancelArmed = nextArmed
            if (options.hapticsEnabled()) {
                // 进入/退出取消区都重新对齐刻度基准，取消期间不再叠加常规或边界刻度。
                scrubTracker.suppress(lastScrubPreviewMs, android.os.SystemClock.elapsedRealtime())
                if (nextArmed) {
                    VideoActionHaptics(context, enabled = true, view = activity?.window?.decorView).boundaryLimit()
                }
            }
        }
    }

    private val onDragEnd: () -> Unit = {
        fsSeekLook = 0f
        if (fsScrubbing) {
            fsScrubbing = false
            controlsVisible = false
            PlayerUiState.controlsVisible = false
        }
        brightnessTip = null
        volumeTip = null
        val canceled = seekCancelArmed
        seekCancelArmed = false
        seekBarAnchorRatio = -1f
        if (!canceled && seekPreviewMs >= 0L) {
            onRewindSeek(seekBaseMs, seekPreviewMs)
            playback.setScrubbingMode(false)
            playback.seekTo(seekPreviewMs)
        }
        seekPreviewMs = -1L
    }

    // 控件可见时，顶部标题栏和底部控制条交给控件自己处理，
    // 中间视频区域仍然可以单击/双击/拖动。

    private val ignoreDown: (Offset, Float) -> Boolean = { position, height ->
        controlsVisible &&
            (position.y < controlTopPx ||
                position.y > height - controlBottomPx)
    }

    private val centerSwipeEnabled: Boolean = options.centerSwipeEnabled()

    private val onCenterSwipe: () -> Unit = { onToggleFullscreen() }

    private val boostSwipeEnabled: Boolean = options.boostSwipeEnabled()

    private val onBoostSwipe: (Float) -> Unit = { fraction ->
        val base = options.boostDefaultSpeed()
        // 每改一次倍速，ExoPlayer 都要把音频管线 drain + flush 一遍并重建 Sonic；
        // 无极调节等于每个 touch move 重建一次，手指一滑就是几十次。
        // 量化到 0.1 倍，并在值没变时直接丢弃，避免这种重建风暴。
        val next = (((base + fraction * 6f) * 10f).roundToInt() / 10f).coerceIn(1f, 5f)
        if (next != boostSpeed) {
            boostSpeed = next
            playback.setSpeed(next)
        }
    }

    fun create(): GestureCallbacks = GestureCallbacks(
        onTap = onTap,
        captureDanmaku = { ui.danmakuHit.at(it) },
        onDoubleTap = onDoubleTap,
        onLongPressStart = onLongPressStart,
        onLongPressEnd = onLongPressEnd,
        onDragStart = onDragStart,
        onDrag = onDrag,
        onHorizontalDrag = onHorizontalDrag,
        onHorizontalDragDy = onHorizontalDragDy,
        onDragEnd = onDragEnd,
        ignoreDown = ignoreDown,
        swipe = GestureSwipeCallbacks(
            centerSwipeEnabled, onCenterSwipe, boostSwipeEnabled, onBoostSwipe,
        ),
    )
}

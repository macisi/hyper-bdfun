package com.aritxonly.bdfun.ui

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import com.kyant.shapes.Capsule
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import com.aritxonly.bdfun.core.domain.isSeekCancelArmed
import com.aritxonly.bdfun.core.domain.snapSeekRatioToChapter
import com.aritxonly.bdfun.core.model.video.SponsorSegment
import com.aritxonly.bdfun.core.model.video.VideoChapter
import com.aritxonly.bdfun.design.BdFunPalette
import com.aritxonly.teakui.theme.LocalHapticsEnabled

@Composable
fun FullscreenSeekBar(
    positionMs: Long,
    durationMs: Long,
    bufferedMs: Long = 0L,
    onSeek: (Long) -> Unit,
    modifier: Modifier = Modifier,
    externalPressed: Boolean = false,
    externalLook: Float = 0f,
    scrub: FullscreenScrubActions = FullscreenScrubActions({}, {}, {}, {}),
    chapters: List<VideoChapter> = emptyList(),
    accentColor: Color = BdFunPalette.brand(BdFunPalette.StyleHyperBlue, dark = true),
    sponsorSegments: List<SponsorSegment> = emptyList(),
    heatmap: SeekHeatmapDisplay = SeekHeatmapDisplay(),
) {

    val ui = remember { FullscreenSeekBarUiStateHolder() }
    val context = LocalContext.current
    val view = LocalView.current
    val hapticsEnabled = LocalHapticsEnabled.current
    val haptics = remember(context, hapticsEnabled, view) {
        VideoActionHaptics(context, hapticsEnabled, view)
    }
    SideEffect {
        ui.chapters = chapters
        ui.sponsorSegments = sponsorSegments
        ui.onBoundaryTick = haptics::seekTick
        ui.onScrubTick = haptics::stepDetent
    }
    val pressed by ui.pressed
    val dragRatio by ui.dragRatio
    val dragLook by ui.dragLook
    val ratio = if (durationMs > 0) {
        (positionMs.toFloat() / durationMs).coerceIn(0f, 1f)
    } else {
        0f
    }
    val shown = if (dragRatio >= 0f) dragRatio else ratio
    val active = pressed || externalPressed
    val targetCurveHeight = when {
        heatmap.buckets.isEmpty() -> 0.dp
        active -> 22.dp
        heatmap.onlyWhileScrubbing -> 0.dp
        else -> 13.dp
    }
    val curveHeight by animateDpAsState(targetCurveHeight, tween(180), label = "heatmapHeight")
    BoxWithConstraints(
        modifier = modifier
            .height(24.dp)
            .fullscreenSeekGestures(durationMs, ui, onSeek, scrub),
        contentAlignment = Alignment.CenterStart,
    ) {
        if (curveHeight > 0.5.dp && heatmap.buckets.isNotEmpty()) {
            SeekHeatmapCurve(
                buckets = heatmap.buckets,
                progress = shown,
                accentColor = accentColor,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .padding(bottom = 13.dp)
                    .height(curveHeight),
            )
        }
        FullscreenSeekTrack(maxWidth, shown, durationMs, bufferedMs, active, dragLook, externalLook, chapters, accentColor)
    }
}

@Composable
private fun Modifier.fullscreenSeekGestures(
    durationMs: Long, ui: FullscreenSeekBarUiStateHolder,
    onSeek: (Long) -> Unit, scrub: FullscreenScrubActions,
): Modifier {
    var pressed by ui.pressed
    var dragRatio by ui.dragRatio
    var dragLook by ui.dragLook
    val latestOnSeek by rememberUpdatedState(onSeek)
    val latestScrub by rememberUpdatedState(scrub)
    return pointerInput(durationMs) {
        val cancelThresholdPx = 56.dp.toPx()
        val snapRadiusPx = 4.dp.toPx()
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            pressed = true
            dragLook = 0f
            var cancelArmed = false
            var snappedChapterMs = -1L
            ui.boundaryTracker.reset()
            ui.scrubTracker.reset()
            latestScrub.onScrubStart()
            latestScrub.onScrubLook(0f)
            latestScrub.onScrubCancelChanged(false)
            var lastX = down.position.x
            var lastScrubMs = -1L
            if (durationMs > 0) {
                dragRatio = (down.position.x / size.width).coerceIn(0f, 1f)
                lastScrubMs = (dragRatio * durationMs).toLong()
                ui.scrubTracker.start(lastScrubMs)
                latestScrub.onScrubPreview(lastScrubMs)
                latestScrub.onScrubRatio(dragRatio)
            }
            while (true) {
                val event = awaitPointerEvent()
                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                if (!change.pressed) break
                val dx = change.position.x - lastX
                if (kotlin.math.abs(dx) > 0.5f) {
                    dragLook = (dragLook + dx / (size.width * 0.08f))
                        .coerceIn(-1f, 1f)
                    latestScrub.onScrubLook(dragLook)
                }
                lastX = change.position.x
                val nextArmed = isSeekCancelArmed(change.position.y - down.position.y, cancelThresholdPx, cancelArmed)
                if (nextArmed != cancelArmed) {
                    cancelArmed = nextArmed
                    handleSeekCancelTransition(ui, nextArmed, lastScrubMs, latestScrub.onScrubCancelChanged)
                }
                if (durationMs > 0) {
                    val rawRatio = (change.position.x / size.width).coerceIn(0f, 1f)
                    val snapRadiusRatio = if (size.width > 0) (snapRadiusPx / size.width).coerceAtMost(0.015f) else 0f
                    dragRatio = snapSeekRatioToChapter(rawRatio, durationMs, ui.chapters, snapRadiusRatio)
                    val currentMs = (dragRatio * durationMs).toLong()
                    snappedChapterMs = notifyScrubTicks(
                        ui, lastScrubMs, currentMs, durationMs, dragRatio != rawRatio, snappedChapterMs,
                        suppressHaptic = cancelArmed,
                    )
                    lastScrubMs = currentMs
                    latestScrub.onScrubPreview(currentMs)
                    latestScrub.onScrubRatio(dragRatio)
                }
                change.consume()
            }
            val commitMs = if (!cancelArmed && durationMs > 0 && dragRatio >= 0f) {
                (dragRatio * durationMs).toLong()
            } else -1L
            dragRatio = -1f
            dragLook = 0f
            pressed = false
            latestScrub.onScrubEnd()
            latestScrub.onScrubLook(0f)
            latestScrub.onScrubPreview(-1L)
            latestScrub.onScrubRatio(-1f)
            latestScrub.onScrubCancelChanged(false)
            if (commitMs >= 0L) latestOnSeek(commitMs)
        }
    }
}

private fun handleSeekCancelTransition(
    ui: FullscreenSeekBarUiStateHolder,
    armed: Boolean,
    lastScrubMs: Long,
    onCancelChanged: (Boolean) -> Unit,
) {
    onCancelChanged(armed)
    if (lastScrubMs >= 0L) {
        ui.scrubTracker.suppress(lastScrubMs, android.os.SystemClock.elapsedRealtime())
    }
    if (armed) ui.onBoundaryTick()
}

private fun notifyScrubTicks(
    ui: FullscreenSeekBarUiStateHolder,
    previousMs: Long,
    currentMs: Long,
    durationMs: Long,
    snapped: Boolean,
    lastSnappedMs: Long,
    suppressHaptic: Boolean,
): Long {
    val nowMs = android.os.SystemClock.elapsedRealtime()
    var tickFired = ui.boundaryTracker.onScrub(
        previousMs = previousMs,
        currentMs = currentMs,
        chapters = ui.chapters,
        sponsorSegments = ui.sponsorSegments,
        nowMs = nowMs,
    )
    val nextSnappedMs = if (snapped) {
        if (lastSnappedMs != currentMs) tickFired = true
        currentMs
    } else {
        -1L
    }
    if (tickFired || suppressHaptic) {
        // 边界/吸附优先；短暂压住常规刻度，避免截断双段提示或同一段位移重复触发。
        ui.scrubTracker.suppress(currentMs, nowMs)
        // 取消预备那一帧已经提示过，不再叠加边界/吸附触感；取消态后续帧也保持静默。
        if (tickFired && !suppressHaptic) ui.onBoundaryTick()
    } else if (ui.scrubTracker.onScrub(currentMs, durationMs, nowMs)) {
        ui.onScrubTick()
    }
    return nextSnappedMs
}

@Composable
private fun FullscreenSeekTrack(
    w: androidx.compose.ui.unit.Dp, shown: Float, durationMs: Long, bufferedMs: Long,
    thick: Boolean, dragLook: Float, externalLook: Float,
    chapters: List<VideoChapter>,
    accentColor: Color,
) {
    val thickness = if (thick) 4.dp else 2.5.dp
    val seekPink = accentColor
    val bufferedRatio = if (durationMs > 0) {
        (bufferedMs.toFloat() / durationMs).coerceIn(shown, 1f)
    } else {
        0f
    }
    val segments = LocalSponsorSegments.current
    Box(Modifier.fillMaxWidth().height(thickness).sponsorDots(segments) { durationMs }) {
        if (chapters.isNotEmpty() && durationMs > 0L) {
            ChapterProgressTrack(chapters, durationMs, shown, bufferedRatio, seekPink,
                Modifier.fillMaxWidth().height(thickness))
        } else {
            Box(Modifier.fillMaxWidth().height(thickness).clip(Capsule()).background(Color.White.copy(alpha = 0.3f)))
            Box(Modifier.width(w * bufferedRatio).height(thickness).clip(Capsule()).background(Color.White.copy(alpha = 0.52f)))
            Box(Modifier.width(w * shown).height(thickness).clip(Capsule()).background(seekPink))
        }
    }
    val thumbSize = 17.6.dp
    val activeLook = if (kotlin.math.abs(dragLook) > 0.01f) dragLook else externalLook
    val thumbX = (w * shown - thumbSize / 2f)
        .coerceIn(0.dp, (w - thumbSize).coerceAtLeast(0.dp))
    TvSeekThumb(
        look = activeLook,
        modifier = Modifier
            .padding(start = thumbX)
            .offset(y = (-1).dp)
            .size(thumbSize),
    )
}

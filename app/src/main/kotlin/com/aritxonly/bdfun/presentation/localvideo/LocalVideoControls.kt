package com.aritxonly.bdfun.presentation.localvideo

import android.content.res.Configuration
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aritxonly.bdfun.core.domain.formatLocalDurationMs
import com.aritxonly.bdfun.core.domain.formatLocalSpeedLabel
import com.aritxonly.bdfun.design.PauseGlyph
import com.aritxonly.bdfun.design.PlayGlyph
import com.aritxonly.bdfun.feature.localvideo.application.LocalPlayerPanel
import com.aritxonly.bdfun.playback.LocalVideoPlaybackState
import com.aritxonly.bdfun.ui.CastGlyphSmall
import com.aritxonly.bdfun.ui.FullscreenStatusLine
import com.aritxonly.bdfun.ui.PipGlyphSmall
import com.aritxonly.bdfun.ui.TeakIcon
import com.aritxonly.teakui.icons.AdaptiveTeakUIIcons.Companion.current as teakIcons
import kotlin.math.abs

@Composable
internal fun localOverlayAccent(): Color = com.aritxonly.bdfun.design.BdFunPalette.brand(
    com.aritxonly.bdfun.feature.settings.presentation.LocalSettingsBindings.current.colorStyle,
    dark = true,
)

internal class LocalVideoControlActions(
    val onBack: () -> Unit,
    val onOpenCast: () -> Unit,
    val onEnterPip: () -> Unit,
    val onOpenPanel: (LocalPlayerPanel) -> Unit,
    val onToggleLock: () -> Unit,
    val onTogglePlayPause: () -> Unit,
    val onToggleOrientation: () -> Unit,
    val onScrubChange: (Boolean, Long) -> Unit,
    val onSeekCommit: (Long) -> Unit,
)

@Composable
internal fun BoxScope.LocalVideoControls(
    state: LocalVideoPlaybackState,
    visible: Boolean,
    locked: Boolean,
    scrubbing: Boolean,
    scrubPositionMs: Long,
    actions: LocalVideoControlActions,
) {
    val showFull = visible && !locked
    val landscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    AnimatedVisibility(showFull, enter = fadeIn(), exit = fadeOut(), modifier = Modifier.align(Alignment.TopCenter)) {
        LocalVideoTopBar(state, landscape, actions.onBack, actions.onOpenCast, actions.onEnterPip) {
            actions.onOpenPanel(LocalPlayerPanel.More)
        }
    }
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = Modifier.align(Alignment.CenterStart).displayCutoutPadding().padding(start = 18.dp),
    ) {
        Box(
            modifier = Modifier.size(42.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.5f)).clickable(onClick = actions.onToggleLock),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = if (locked) teakIcons.Lock else teakIcons.Unlock,
                contentDescription = if (locked) "解锁屏幕" else "锁定屏幕",
                tint = Color.White,
                modifier = Modifier.size(20.dp),
            )
        }
    }
    AnimatedVisibility(showFull, enter = fadeIn(), exit = fadeOut(), modifier = Modifier.align(Alignment.BottomCenter)) {
        LocalVideoBottomBar(state, scrubbing, scrubPositionMs, actions.onTogglePlayPause, actions.onOpenPanel, actions.onToggleOrientation, actions.onScrubChange, actions.onSeekCommit)
    }
}

@Composable
private fun LocalVideoTopBar(
    state: LocalVideoPlaybackState,
    landscape: Boolean,
    onBack: () -> Unit,
    onOpenCast: () -> Unit,
    onEnterPip: () -> Unit,
    onOpenMore: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.72f), Color.Transparent)))
            .statusBarsPadding()
            .displayCutoutPadding()
            .padding(horizontal = 10.dp, vertical = 4.dp),
    ) {
        FullscreenStatusLine(
            modifier = Modifier.fillMaxWidth().padding(horizontal = if (landscape) 0.dp else 10.dp, vertical = 2.dp),
            alignStart = !landscape,
        )
        Row(modifier = Modifier.fillMaxWidth().height(42.dp), verticalAlignment = Alignment.CenterVertically) {
            LocalIconBtn(onBack) { Icon(teakIcons.ChevronBackward, "返回", Modifier.size(24.dp), Color.White) }
            Text(
                text = state.title,
                color = Color.White,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).padding(horizontal = 6.dp),
            )
            LocalIconBtn(onOpenCast) { CastGlyphSmall(Color.White, sizeDp = 21.dp) }
            LocalIconBtn(onEnterPip) { PipGlyphSmall(Color.White, sizeDp = 21.dp) }
            LocalIconBtn(onOpenMore) { Icon(teakIcons.More, "更多", Modifier.size(22.dp), Color.White) }
        }
    }
}

@Composable
private fun LocalVideoBottomBar(
    state: LocalVideoPlaybackState,
    scrubbing: Boolean,
    scrubPositionMs: Long,
    onTogglePlayPause: () -> Unit,
    onOpenPanel: (LocalPlayerPanel) -> Unit,
    onToggleOrientation: () -> Unit,
    onScrubChange: (Boolean, Long) -> Unit,
    onSeekCommit: (Long) -> Unit,
) {
    val displayPos = if (scrubbing) scrubPositionMs else state.positionMs
    val subtitleActive = !state.subtitlesDisabled && (state.subtitleTracks.any { it.selected } || state.externalSubtitleName != null)
    val speedLabel = if (abs(state.speed - 1f) < 0.01f) "倍速" else formatLocalSpeedLabel(state.speed)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.78f))))
            .navigationBarsPadding()
            .displayCutoutPadding()
            .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        LocalSeekBar(displayPos, state.durationMs, scrubbing, onScrubChange, onSeekCommit)
        Row(
            modifier = Modifier.fillMaxWidth().height(40.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            LocalIconBtn(onTogglePlayPause) {
                if (state.playing) PauseGlyph(Color.White)
                else PlayGlyph(TeakIcon.PlayerPlay, Color.White, size = 24.dp)
            }
            Text(
                text = "${formatLocalDurationMs(displayPos)} / ${formatLocalDurationMs(state.durationMs)}",
                color = Color.White,
                style = TextStyle(fontSize = 12.sp, fontFeatureSettings = "tnum"),
            )
            Spacer(Modifier.weight(1f))
            LocalTextAction("字幕", active = subtitleActive) { onOpenPanel(LocalPlayerPanel.Subtitles) }
            LocalTextAction(speedLabel, active = abs(state.speed - 1f) >= 0.01f) { onOpenPanel(LocalPlayerPanel.Speed) }
            if (state.audioTracks.size > 1) {
                LocalTextAction("音轨", active = false) { onOpenPanel(LocalPlayerPanel.Audio) }
            }
            LocalIconBtn(onToggleOrientation) { Icon(teakIcons.RotateLeft, "旋转屏幕", Modifier.size(20.dp), Color.White) }
        }
    }
}

@Composable
private fun LocalSeekBar(
    positionMs: Long,
    durationMs: Long,
    scrubbing: Boolean,
    onScrubChange: (Boolean, Long) -> Unit,
    onSeekCommit: (Long) -> Unit,
) {
    var widthPx by remember { mutableIntStateOf(1) }
    var dragRatio by remember { mutableFloatStateOf(0f) }
    val currentDur by rememberUpdatedState(durationMs)
    val currentPos by rememberUpdatedState(positionMs)
    val fraction = if (durationMs > 0L) (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(28.dp)
            .onSizeChanged { widthPx = it.width.coerceAtLeast(1) }
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    if (currentDur > 0L) onSeekCommit(((offset.x / widthPx.toFloat()).coerceIn(0f, 1f) * currentDur).toLong())
                }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { offset ->
                        if (currentDur > 0L) {
                            dragRatio = (offset.x / widthPx.toFloat()).coerceIn(0f, 1f)
                            onScrubChange(true, (dragRatio * currentDur).toLong())
                        }
                    },
                    onHorizontalDrag = { change, _ ->
                        if (currentDur > 0L) {
                            change.consume()
                            dragRatio = (change.position.x / widthPx.toFloat()).coerceIn(0f, 1f)
                            onScrubChange(true, (dragRatio * currentDur).toLong())
                        }
                    },
                    onDragEnd = {
                        if (currentDur > 0L) {
                            val target = (dragRatio * currentDur).toLong()
                            onScrubChange(false, target)
                            onSeekCommit(target)
                        }
                    },
                    onDragCancel = { onScrubChange(false, currentPos) },
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxWidth().height(16.dp)) {
            val cy = size.height / 2f
            val trackH = if (scrubbing) 5.dp.toPx() else 3.dp.toPx()
            val radius = CornerRadius(trackH / 2f, trackH / 2f)
            drawRoundRect(Color.White.copy(alpha = 0.28f), Offset(0f, cy - trackH / 2f), Size(size.width, trackH), radius)
            val activeW = size.width * fraction
            drawRoundRect(Color.White, Offset(0f, cy - trackH / 2f), Size(activeW, trackH), radius)
            val thumbR = if (scrubbing) 7.5.dp.toPx() else 5.5.dp.toPx()
            drawCircle(Color.White, radius = thumbR, center = Offset(activeW.coerceIn(0f, size.width), cy))
        }
    }
}

@Composable
private fun LocalIconBtn(onClick: () -> Unit, content: @Composable () -> Unit) {
    Box(modifier = Modifier.size(38.dp).clip(CircleShape).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        content()
    }
}

@Composable
private fun LocalTextAction(label: String, active: Boolean, onClick: () -> Unit) {
    Text(
        text = label,
        color = if (active) localOverlayAccent() else Color.White,
        fontSize = 13.sp,
        fontWeight = FontWeight.Medium,
        modifier = Modifier
            .clip(CircleShape)
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 4.dp),
    )
}

package com.aritxonly.bdfun.ui

import com.aritxonly.teakui.icons.AdaptiveTeakUIIcons.Companion.current as teakIcons
import com.aritxonly.teakui.icons.AppGlyph
import com.aritxonly.bdfun.core.domain.ListenPlayMode
import com.aritxonly.bdfun.design.PlayGlyph
import com.aritxonly.bdfun.design.PauseGlyph
import top.yukonga.miuix.kmp.basic.Icon

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aritxonly.bdfun.core.domain.AUDIO_QUICK_SEEK_STEP_MS
import com.aritxonly.bdfun.design.HyperCornerShape
import kotlinx.coroutines.delay

/** 半屏听视频的选集动作与播放模式：上一集 / 下一集及播放模式切换。 */
class HalfAudioEpisodes(
    val onPrevious: () -> Unit,
    val onNext: () -> Unit,
    val hasPrevious: Boolean,
    val hasNext: Boolean,
    val listenPlayMode: ListenPlayModeControl = ListenPlayModeControl(),
    val listenUi: AudioListenUi = AudioListenUi(),
)

@Composable
fun HalfScreenAudioMode(
    title: String,
    author: String,
    cover: String,
    playing: Boolean,
    positionMs: Long,
    durationMs: Long,
    onExit: () -> Unit,
    onPlayPause: () -> Unit,
    onSeek: (Long) -> Unit,
    episodes: HalfAudioEpisodes,
    appearance: InlinePlayerAppearance,
    coverImage: @Composable (String, Modifier) -> Unit,
) {
    val quickSeek = rememberAudioQuickSeekController(onSeek = onSeek)
    val (modeFeedback, notifyMode) = rememberListenModeFeedback()
    val onRewind = { quickSeek.step(positionMs, durationMs, -AUDIO_QUICK_SEEK_STEP_MS) }
    val onForward = { quickSeek.step(positionMs, durationMs, AUDIO_QUICK_SEEK_STEP_MS) }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .audioQuickSeekDoubleTap(onRewind, onPlayPause, onForward),
    ) {
        HalfAudioMetadata(title, author, cover, playing, episodes.listenUi, coverImage)
        HalfAudioTopStartActions(onExit, episodes.listenUi, appearance.accentColor)
        HalfAudioTopActions(episodes.listenPlayMode, appearance.accentColor, notifyMode)
        HalfAudioControls(playing, positionMs, durationMs, onPlayPause, onSeek, onRewind, onForward, episodes, appearance)
        val pillFeedback = modeFeedback ?: quickSeek.feedbackLabel
        if (pillFeedback != null) {
            AudioQuickSeekFeedbackPill(pillFeedback, Modifier.align(Alignment.Center))
        } else {
            LocalAudioRetryBanner.current?.let {
                AudioListenRetryPill(it, appearance.accentColor, Modifier.align(Alignment.Center))
            }
        }
    }
}

/**
 * 封面按完整比例居中放在第一行，下面是居中的标题和 UP 名。
 * 支持轻触封面在「标准圆角」与「黑胶旋转」之间切换。
 */
@Composable
private fun BoxScope.HalfAudioMetadata(
    title: String,
    author: String,
    cover: String,
    playing: Boolean,
    listenUi: AudioListenUi,
    coverImage: @Composable (String, Modifier) -> Unit,
) {
    Column(
        modifier = Modifier
            .align(Alignment.TopCenter)
            .fillMaxWidth()
            .padding(start = 56.dp, top = 10.dp, end = 56.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        AudioVinylDiscCover(
            cover = cover,
            style = listenUi.coverStyle,
            playing = playing,
            motion = listenUi.vinylMotion,
            coverSlot = coverImage,
            onToggleStyle = {
                val next = if (listenUi.coverStyle == AudioCoverStyle.Vinyl) AudioCoverStyle.Album else AudioCoverStyle.Vinyl
                listenUi.listenPorts.visuals.setCoverStyle(next)
            },
            discSize = 74.dp,
            albumWidth = 132.dp,
            albumHeight = 74.dp,
            albumCornerRadius = 8.dp,
            showTonearm = false,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = title,
            color = Color.White,
            fontSize = 13.sp,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(2.dp))
        val sub = if (listenUi.muxedOnlyFallback) {
            "当前稿件仅提供音画合流，已关闭画面渲染"
        } else {
            author.ifBlank { "UP 主" }
        }
        Text(
            text = sub,
            color = Color.White.copy(alpha = 0.6f),
            fontSize = 10.sp,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** 半屏听视频左上角操作区：退出、定时与播放队列，避开居中黑胶封面与右上角模式胶囊。 */
@Composable
private fun BoxScope.HalfAudioTopStartActions(
    onExit: () -> Unit,
    listenUi: AudioListenUi,
    accentColor: Color,
) {
    val timerActive = listenUi.sleepTimer.isActive()
    Row(
        modifier = Modifier.align(Alignment.TopStart).padding(top = 8.dp, start = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier.size(32.dp).clip(CircleShape)
                .clickable(interactionSource = null, indication = null, onClick = onExit),
            contentAlignment = Alignment.Center,
        ) {
            Icon(teakIcons.Close, "退出听视频", tint = Color.White.copy(alpha = 0.85f), modifier = Modifier.size(19.dp))
        }
        Box(
            modifier = Modifier.size(28.dp).clip(CircleShape)
                .background(Color.White.copy(alpha = if (timerActive) 0.18f else 0.11f))
                .clickable(interactionSource = null, indication = null) { listenUi.onSleepTimerSheetOpenChanged(true) },
            contentAlignment = Alignment.Center,
        ) {
            AppGlyph(teakIcons.drawables.Timer, if (timerActive) accentColor else Color.White.copy(alpha = 0.88f), size = 15.dp)
        }
        Box(
            modifier = Modifier.size(28.dp).clip(CircleShape)
                .background(Color.White.copy(alpha = 0.11f))
                .clickable(interactionSource = null, indication = null) { listenUi.onQueueDrawerOpenChanged(true) },
            contentAlignment = Alignment.Center,
        ) {
            AppGlyph(teakIcons.Playlist, Color.White.copy(alpha = 0.88f), size = 15.dp)
        }
    }
}

@Composable
private fun BoxScope.HalfAudioControls(
    playing: Boolean,
    positionMs: Long,
    durationMs: Long,
    onPlayPause: () -> Unit,
    onSeek: (Long) -> Unit,
    onRewind: () -> Unit,
    onForward: () -> Unit,
    episodes: HalfAudioEpisodes,
    appearance: InlinePlayerAppearance,
) {
    Column(
        modifier = Modifier
            .align(Alignment.BottomCenter)
            .fillMaxWidth()
            .padding(horizontal = 18.dp)
            .padding(bottom = 8.dp),
    ) {
        // 与视频播放器同款可拖动进度条，不再是纯展示的细线。
        FullscreenSeekBar(
            positionMs = positionMs,
            durationMs = durationMs,
            onSeek = onSeek,
            modifier = Modifier.fillMaxWidth(),
            accentColor = appearance.accentColor,
        )
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(text = formatPlayTime(positionMs), color = Color.White.copy(alpha = 0.62f), fontSize = 10.sp)
            Spacer(Modifier.weight(1f))
            Text(text = formatPlayTime(durationMs), color = Color.White.copy(alpha = 0.62f), fontSize = 10.sp)
        }
        Spacer(Modifier.height(2.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
        ) {
            HalfAudioStep(appearance.nextIcon, "上一集", episodes.hasPrevious, mirror = true, onClick = episodes.onPrevious)
            AudioQuickSeekButton(forward = false, buttonSize = 36.dp, iconSize = 24.dp, onClick = onRewind)
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clickable(interactionSource = null, indication = null, onClick = onPlayPause),
                contentAlignment = Alignment.Center,
            ) {
                // 暂停/播放只保留图标本身，不再套一圈圆形底。
                if (playing) PauseGlyph(Color.White) else PlayGlyph(appearance.playIcon, Color.White)
            }
            AudioQuickSeekButton(forward = true, buttonSize = 36.dp, iconSize = 24.dp, onClick = onForward)
            HalfAudioStep(appearance.nextIcon, "下一集", episodes.hasNext, mirror = false, onClick = episodes.onNext)
        }
    }
}

@Composable
private fun HalfAudioStep(
    iconRes: Int,
    description: String,
    enabled: Boolean,
    mirror: Boolean,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .clip(CircleShape)
            .clickable(interactionSource = null, indication = null, enabled = enabled, onClick = onClick)
            .padding(8.dp),
    ) {
        NextGlyph(iconRes, enabled = enabled, mirror = mirror, description = description)
    }
}

@Composable
private fun BoxScope.HalfAudioTopActions(
    control: ListenPlayModeControl,
    accentColor: Color,
    onToggled: (ListenPlayMode) -> Unit,
) {
    Box(modifier = Modifier.align(Alignment.TopEnd).padding(top = 10.dp, end = 10.dp)) {
        ListenPlayModeChip(control, accentColor, compact = true, onToggled = onToggled)
    }
}

@Composable
internal fun rememberListenModeFeedback(): Pair<String?, (ListenPlayMode) -> Unit> {
    var label by remember { mutableStateOf<String?>(null) }
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(tick) {
        if (tick > 0) {
            delay(1100L)
            label = null
        }
    }
    return label to { mode ->
        label = "已切换为${mode.label}"
        tick++
    }
}

@Composable
internal fun ListenPlayModeChip(
    control: ListenPlayModeControl,
    accentColor: Color,
    compact: Boolean,
    modifier: Modifier = Modifier,
    onToggled: (ListenPlayMode) -> Unit = {},
) {
    val active = control.mode != ListenPlayMode.Sequential
    val overlay = LocalAudioOverlayColors.current
    val tint = if (active) accentColor else overlay.textPrimary.copy(alpha = 0.88f)
    val displayLabel = if (control.mode == ListenPlayMode.ListLoop && !control.scopeLabel.isNullOrBlank()) {
        "${control.mode.label} · ${control.scopeLabel}"
    } else {
        control.mode.label
    }
    Row(
        modifier = modifier
            .widthIn(max = if (compact) 148.dp else 220.dp)
            .clip(HyperCornerShape(100.dp))
            .background(if (active) accentColor.copy(alpha = 0.16f) else overlay.chipSurface)
            .border(
                width = 1.dp,
                color = if (active) accentColor.copy(alpha = 0.55f) else overlay.chipBorder,
                shape = HyperCornerShape(100.dp),
            )
            .semantics { contentDescription = "播放模式：$displayLabel，点击切换" }
            .clickable(interactionSource = null, indication = null, role = Role.Button) {
                onToggled(control.onCycleMode())
            }
            .padding(
                horizontal = if (compact) 10.dp else 13.dp,
                vertical = if (compact) 5.dp else 7.dp,
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(if (compact) 5.dp else 6.dp),
    ) {
        ListenPlayModeGlyph(control.mode, tint, if (compact) 14.dp else 16.dp)
        Text(
            text = displayLabel,
            color = overlay.textPrimary.copy(alpha = 0.94f),
            fontSize = if (compact) 11.sp else 12.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun ListenPlayModeGlyph(
    mode: ListenPlayMode,
    tint: Color,
    size: androidx.compose.ui.unit.Dp,
) {
    Box(modifier = Modifier.size(size), contentAlignment = Alignment.Center) {
        when (mode) {
            ListenPlayMode.Sequential -> AppGlyph(teakIcons.Playlist, tint, size = size)
            ListenPlayMode.SinglePlay -> AppGlyph(teakIcons.drawables.CirclePlay, tint, size = size)
            ListenPlayMode.ListLoop -> AppGlyph(teakIcons.drawables.Repeat2, tint, size = size)
            ListenPlayMode.SingleLoop -> {
                AppGlyph(teakIcons.drawables.Repeat2, tint, size = size)
                Text(
                    text = "1",
                    color = tint,
                    fontSize = 7.sp,
                    fontWeight = FontWeight.Bold,
                    lineHeight = 7.sp,
                )
            }
        }
    }
}

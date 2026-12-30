package com.aritxonly.bdfun.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aritxonly.bdfun.core.domain.AUDIO_QUICK_SEEK_STEP_MS
import com.aritxonly.bdfun.core.domain.ListenPlayMode
import com.aritxonly.bdfun.design.HyperCornerShape
import com.aritxonly.bdfun.design.PauseGlyph
import com.aritxonly.bdfun.design.PlayGlyph
import com.aritxonly.teakui.icons.AdaptiveTeakUIIcons.Companion.current as teakIcons
import com.aritxonly.teakui.icons.AppGlyph
import top.yukonga.miuix.kmp.basic.Icon

@Composable
internal fun FullscreenAudioMode(
    info: FullscreenPlayerInfo,
    playback: FullscreenPlaybackState,
    onBack: () -> Unit,
    onPlayPause: () -> Unit,
    onSeek: (Long) -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    hasPrevious: Boolean,
    hasNext: Boolean,
    modifier: Modifier = Modifier,
    appearance: FullscreenAppearance,
    slots: FullscreenChromeSlots,
) {
    val quickSeek = rememberAudioQuickSeekController(onSeek = onSeek)
    val (modeFeedback, notifyMode) = rememberListenModeFeedback()
    val onRewind = { quickSeek.step(playback.positionMs, playback.durationMs, -AUDIO_QUICK_SEEK_STEP_MS) }
    val onForward = { quickSeek.step(playback.positionMs, playback.durationMs, AUDIO_QUICK_SEEK_STEP_MS) }
    BoxWithConstraints(
        modifier = modifier.fillMaxSize().audioQuickSeekDoubleTap(onRewind, onPlayPause, onForward),
    ) {
        val actions = FullscreenAudioActions(
            onBack, onPlayPause, onSeek, onRewind, onForward, onPrevious, onNext, hasPrevious, hasNext,
        )
        FullscreenAudioBody(info, playback, actions, appearance, slots, notifyMode)
        FullscreenAudioTopBar(info.title, onBack)
        FullscreenAudioStatus(appearance.showTime)
        val pillFeedback = modeFeedback ?: quickSeek.feedbackLabel
        val pillModifier = Modifier.align(Alignment.TopCenter).padding(top = 64.dp)
        if (pillFeedback != null) {
            AudioQuickSeekFeedbackPill(pillFeedback, pillModifier)
        } else {
            LocalAudioRetryBanner.current?.let { AudioListenRetryPill(it, appearance.accentColor, pillModifier) }
        }
    }
}

private class FullscreenAudioActions(
    val onBack: () -> Unit,
    val onPlayPause: () -> Unit,
    val onSeek: (Long) -> Unit,
    val onRewind: () -> Unit,
    val onForward: () -> Unit,
    val onPrevious: () -> Unit,
    val onNext: () -> Unit,
    val hasPrevious: Boolean,
    val hasNext: Boolean,
)

@Composable
private fun FullscreenAudioBody(
    info: FullscreenPlayerInfo,
    playback: FullscreenPlaybackState,
    actions: FullscreenAudioActions,
    appearance: FullscreenAppearance,
    slots: FullscreenChromeSlots,
    onModeToggled: (ListenPlayMode) -> Unit,
) {
    val listenUi = playback.listenUi
    Row(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 68.dp, vertical = 36.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AudioVinylDiscCover(
            cover = info.cover,
            style = listenUi.coverStyle,
            playing = playback.playing,
            motion = listenUi.vinylMotion,
            coverSlot = slots.cover,
            onToggleStyle = {
                val next = if (listenUi.coverStyle == AudioCoverStyle.Vinyl) AudioCoverStyle.Album else AudioCoverStyle.Vinyl
                listenUi.listenPorts.visuals.setCoverStyle(next)
            },
            discSize = 336.dp,
            albumCornerRadius = 26.dp,
            showTonearm = true,
        )
        Spacer(Modifier.width(64.dp))
        Column(modifier = Modifier.weight(1f)) {
            FullscreenAudioMetadata(info, listenUi)
            FullscreenAudioTimeline(playback, actions.onSeek, appearance.accentColor)
            val showShuffle = resolveAudioEffectiveScope(
                playback.listenPlayMode.modeInput, info, info.comments.bvid, listenUi.queueState, listenUi.explicitSelection,
            ) == com.aritxonly.bdfun.core.domain.ListenEffectiveScope.SourceQueue
            FullscreenAudioTransport(playback, actions, appearance, showShuffle, onModeToggled)
        }
    }
}

@Composable
private fun FullscreenAudioMetadata(info: FullscreenPlayerInfo, listenUi: AudioListenUi) {
    Text(
        text = info.title,
        color = Color.White,
        fontSize = 25.sp,
        fontWeight = FontWeight.Medium,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
    )
    Spacer(Modifier.height(8.dp))
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = info.author.ifBlank { "UP 主" },
            color = Color.White.copy(alpha = 0.68f),
            fontSize = 14.sp,
            maxLines = 1,
        )
        if (listenUi.muxedOnlyFallback) {
            Text(
                text = "当前稿件仅提供音画合流，已关闭画面渲染",
                color = Color.White.copy(alpha = 0.85f),
                fontSize = 10.5.sp,
                modifier = Modifier
                    .clip(HyperCornerShape(100.dp))
                    .background(Color.White.copy(alpha = 0.12f))
                    .padding(horizontal = 8.dp, vertical = 2.dp),
            )
        }
    }
    Spacer(Modifier.height(28.dp))
}

@Composable
private fun FullscreenAudioTimeline(
    playback: FullscreenPlaybackState, onSeek: (Long) -> Unit, accentColor: Color,
) {
    FullscreenSeekBar(
        positionMs = playback.positionMs,
        durationMs = playback.durationMs,
        bufferedMs = playback.bufferedMs,
        onSeek = onSeek,
        modifier = Modifier.fillMaxWidth(),
        externalPressed = playback.scrubbing,
        externalLook = playback.seekLook,
        accentColor = accentColor,
    )
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text = formatPlayTime(playback.positionMs), color = Color.White.copy(alpha = 0.6f), fontSize = 11.sp)
        Spacer(Modifier.weight(1f))
        Text(text = formatPlayTime(playback.durationMs), color = Color.White.copy(alpha = 0.6f), fontSize = 11.sp)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FullscreenAudioTransport(
    playback: FullscreenPlaybackState,
    actions: FullscreenAudioActions,
    appearance: FullscreenAppearance,
    showShuffle: Boolean,
    onModeToggled: (ListenPlayMode) -> Unit,
) {
    val listenUi = playback.listenUi
    Spacer(Modifier.height(22.dp))
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        AudioStepButton(appearance.icons.next, "上一曲", mirror = true, enabled = actions.hasPrevious, onClick = actions.onPrevious)
        AudioQuickSeekButton(forward = false, buttonSize = 44.dp, iconSize = 28.dp, onClick = actions.onRewind)
        Box(
            modifier = Modifier.size(58.dp).clickable(interactionSource = null, indication = null, onClick = actions.onPlayPause),
            contentAlignment = Alignment.Center,
        ) {
            if (playback.playing) PauseGlyph(Color.White) else PlayGlyph(appearance.icons.play, Color.White, 30.dp)
        }
        AudioQuickSeekButton(forward = true, buttonSize = 44.dp, iconSize = 28.dp, onClick = actions.onForward)
        AudioStepButton(appearance.icons.next, "下一曲", mirror = false, enabled = actions.hasNext, onClick = actions.onNext)
    }
    Spacer(Modifier.height(14.dp))
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        ListenPlayModeChip(
            control = playback.listenPlayMode,
            accentColor = appearance.accentColor,
            compact = false,
            onToggled = onModeToggled,
        )
        if (showShuffle) {
            AudioControlPill(
                drawable = teakIcons.drawables.ArrowLeftRight,
                label = if (listenUi.queueState.shuffleEnabled) "随机中" else "随机",
                active = listenUi.queueState.shuffleEnabled,
                accentColor = appearance.accentColor,
                onClick = { listenUi.listenPorts.queue.toggleShuffle() },
            )
        }
        AudioSleepTimerControlPill(
            sleepTimer = listenUi.sleepTimer,
            accentColor = appearance.accentColor,
            onClick = { listenUi.onSleepTimerSheetOpenChanged(true) },
        )
        AudioControlPill(
            vector = teakIcons.Playlist,
            label = "队列",
            active = false,
            accentColor = appearance.accentColor,
            onClick = { listenUi.onQueueDrawerOpenChanged(true) },
        )
        AudioCoverStyleTogglePill(
            style = listenUi.coverStyle,
            accentColor = appearance.accentColor,
            compact = false,
            onToggle = {
                val next = if (listenUi.coverStyle == AudioCoverStyle.Vinyl) AudioCoverStyle.Album else AudioCoverStyle.Vinyl
                listenUi.listenPorts.visuals.setCoverStyle(next)
            },
        )
    }
}

@Composable
internal fun AudioControlPill(
    label: String,
    active: Boolean,
    accentColor: Color,
    onClick: () -> Unit,
    drawable: Int = 0,
    vector: androidx.compose.ui.graphics.vector.ImageVector? = null,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.90f else 1f,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 550f),
        label = "audioControlPillScale",
    )
    val tint = if (active) accentColor else Color.White.copy(alpha = 0.90f)
    Row(
        modifier = Modifier
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(HyperCornerShape(100.dp))
            .background(Color.White.copy(alpha = if (active) 0.16f else 0.11f))
            .border(
                width = 1.dp,
                color = if (active) accentColor.copy(alpha = 0.55f) else Color.White.copy(alpha = 0.14f),
                shape = HyperCornerShape(100.dp),
            )
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        if (vector != null) {
            AppGlyph(vector, tint, size = 15.dp)
        } else if (drawable != 0) {
            AppGlyph(drawable, tint, size = 15.dp)
        }
        Text(
            text = label,
            color = if (active) accentColor else Color.White.copy(alpha = 0.94f),
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
        )
    }
}

/** 上一曲 / 下一曲：没有相邻曲目时变暗且不可点。 */
@Composable
private fun AudioStepButton(
    iconRes: Int,
    description: String,
    mirror: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(38.dp)
            .clip(CircleShape)
            .background(Color.White.copy(alpha = if (enabled) 0.13f else 0.06f))
            .clickable(interactionSource = null, indication = null, enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        NextGlyph(iconRes, enabled = enabled, mirror = mirror, description = description)
    }
}

@Composable
private fun BoxScope.FullscreenAudioTopBar(title: String, onBack: () -> Unit) {
    Row(
        modifier = Modifier
            .align(Alignment.TopStart)
            .fillMaxWidth()
            .padding(start = 28.dp, top = 18.dp, end = 42.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier.size(40.dp).clickable(interactionSource = null, indication = null) { onBack() },
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = teakIcons.Close,
                contentDescription = "退出听视频",
                tint = Color.White.copy(alpha = 0.9f),
                modifier = Modifier.size(20.dp),
            )
        }
        Spacer(Modifier.width(8.dp))
        Text(
            text = title,
            color = Color.White.copy(alpha = 0.85f),
            fontSize = 13.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun BoxScope.FullscreenAudioStatus(showTime: Boolean) {
    if (showTime) {
        FullscreenStatusLine(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .padding(horizontal = 42.dp, vertical = 3.dp),
        )
    }
}

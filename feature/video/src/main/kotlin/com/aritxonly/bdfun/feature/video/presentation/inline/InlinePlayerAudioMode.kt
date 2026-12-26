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
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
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
    BoxWithConstraints(
        modifier = Modifier.fillMaxSize().audioQuickSeekDoubleTap(onRewind, onPlayPause, onForward),
    ) {
        val coverHeight = (maxHeight - 158.dp).coerceIn(42.dp, 64.dp)
        Column(modifier = Modifier.fillMaxSize()) {
            HalfAudioTopBar(onExit, episodes.listenUi, episodes.listenPlayMode, appearance.accentColor, notifyMode)
            HalfAudioMetadata(
                title, author, cover, playing, coverHeight, episodes.listenUi, coverImage, Modifier.weight(1f),
            )
            HalfAudioControls(
                playing, positionMs, durationMs, onPlayPause, onSeek, onRewind, onForward, episodes, appearance,
            )
        }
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
 * 封面与标题/UP 名独立占满顶栏与进度条之间的弹性区域，避免进度条小电视拇指覆盖 UP 主名称。
 * 支持轻触封面在「标准圆角」与「黑胶旋转」之间切换。
 */
@Composable
private fun HalfAudioMetadata(
    title: String,
    author: String,
    cover: String,
    playing: Boolean,
    coverHeight: Dp,
    listenUi: AudioListenUi,
    coverImage: @Composable (String, Modifier) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp)
            .padding(top = 2.dp, bottom = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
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
            discSize = coverHeight,
            albumWidth = coverHeight * (16f / 9f),
            albumHeight = coverHeight,
            albumCornerRadius = 8.dp,
            showTonearm = false,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = title,
            color = Color.White,
            fontSize = 13.sp,
            lineHeight = 16.sp,
            fontWeight = FontWeight.Medium,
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
            color = Color.White.copy(alpha = 0.64f),
            fontSize = 10.5.sp,
            lineHeight = 13.sp,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** 半屏听视频顶栏：左侧退出/定时/队列，右侧无描边柔和底色播放模式胶囊。 */
@Composable
private fun HalfAudioTopBar(
    onExit: () -> Unit,
    listenUi: AudioListenUi,
    listenPlayMode: ListenPlayModeControl,
    accentColor: Color,
    onModeToggled: (ListenPlayMode) -> Unit,
) {
    val timerActive = listenUi.sleepTimer.isActive()
    Row(
        modifier = Modifier.fillMaxWidth().padding(start = 10.dp, top = 6.dp, end = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier.size(30.dp).clip(CircleShape)
                    .clickable(interactionSource = null, indication = null, onClick = onExit),
                contentAlignment = Alignment.Center,
            ) {
                Icon(teakIcons.Close, "退出听视频", tint = Color.White.copy(alpha = 0.85f), modifier = Modifier.size(18.dp))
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
        Spacer(Modifier.width(10.dp))
        Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
            ListenPlayModeChip(
                control = listenPlayMode,
                accentColor = accentColor,
                compact = true,
                bordered = false,
                maxChipWidth = 240.dp,
                onToggled = onModeToggled,
            )
        }
    }
}

@Composable
private fun HalfAudioControls(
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
            .fillMaxWidth()
            .padding(horizontal = 18.dp)
            .padding(bottom = 6.dp),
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
            Text(text = formatPlayTime(positionMs), color = Color.White.copy(alpha = 0.62f), fontSize = 10.sp, lineHeight = 12.sp)
            Spacer(Modifier.weight(1f))
            Text(text = formatPlayTime(durationMs), color = Color.White.copy(alpha = 0.62f), fontSize = 10.sp, lineHeight = 12.sp)
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
        ) {
            HalfAudioStep(appearance.nextIcon, "上一集", episodes.hasPrevious, mirror = true, onClick = episodes.onPrevious)
            AudioQuickSeekButton(forward = false, buttonSize = 34.dp, iconSize = 22.dp, onClick = onRewind)
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clickable(interactionSource = null, indication = null, onClick = onPlayPause),
                contentAlignment = Alignment.Center,
            ) {
                // 暂停/播放只保留图标本身，不再套一圈圆形底。
                if (playing) PauseGlyph(Color.White) else PlayGlyph(appearance.playIcon, Color.White)
            }
            AudioQuickSeekButton(forward = true, buttonSize = 34.dp, iconSize = 22.dp, onClick = onForward)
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
            .padding(7.dp),
    ) {
        NextGlyph(iconRes, enabled = enabled, mirror = mirror, description = description)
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
    bordered: Boolean = true,
    maxChipWidth: Dp = if (compact) 220.dp else 240.dp,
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
            .widthIn(max = maxChipWidth)
            .clip(HyperCornerShape(100.dp))
            .background(if (active) accentColor.copy(alpha = 0.18f) else overlay.chipSurface)
            .then(
                if (bordered) {
                    Modifier.border(
                        width = 1.dp,
                        color = if (active) accentColor.copy(alpha = 0.55f) else overlay.chipBorder,
                        shape = HyperCornerShape(100.dp),
                    )
                } else {
                    Modifier
                },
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
            color = if (active && !bordered) accentColor else overlay.textPrimary.copy(alpha = 0.94f),
            fontSize = if (compact) 11.5.sp else 12.sp,
            lineHeight = if (compact) 15.sp else 16.sp,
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

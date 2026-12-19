package com.aritxonly.bdfun.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.aritxonly.bdfun.core.model.video.SponsorSegment
import com.aritxonly.bdfun.core.model.video.VideoChapter
import com.aritxonly.bdfun.design.PauseGlyph
import com.aritxonly.bdfun.design.PlayGlyph
import com.aritxonly.teakui.icons.AppGlyph
import com.aritxonly.teakui.theme.LocalHapticsEnabled
import com.kyant.shapes.Capsule
import kotlinx.coroutines.delay
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.ExpandMore

internal data class HyperFreeformTransport(
    val playing: Boolean,
    val positionMs: Long,
    val durationMs: Long,
    val bufferedMs: Long,
)

/**
 * HyperOS 4 自由小窗 & 迷你小窗纯净无边框覆盖层：
 * - 单击切换极简悬浮控件（中心暂停/播放 + 底部极简进度条 + 右上角「返回全页」）；
 * - 迷你小窗隐藏多余文字与时间文本，仅保留核心操控。
 */
@Composable
internal fun HyperFreeformOverlay(
    freeform: HyperFreeformWindowState,
    transport: HyperFreeformTransport,
    accentColor: Color,
    playIcon: Int,
    chapters: List<VideoChapter>,
    sponsorSegments: List<SponsorSegment>,
    onPlayPause: () -> Unit,
    onSeek: (Long) -> Unit,
) {
    var visible by remember { mutableStateOf(true) }
    var interactionTick by remember { mutableIntStateOf(0) }
    var scrubbing by remember { mutableStateOf(false) }
    var scrubPreviewMs by remember { mutableStateOf(-1L) }
    val context = LocalContext.current
    val view = LocalView.current
    val hapticsEnabled = LocalHapticsEnabled.current
    val haptics = remember(context, hapticsEnabled, view) {
        VideoActionHaptics(context, hapticsEnabled, view)
    }

    LaunchedEffect(visible, transport.playing, interactionTick, scrubbing) {
        if (visible && transport.playing && !scrubbing) {
            delay(3_200L)
            visible = false
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .zIndex(20f)
            .pointerInput(Unit) {
                detectTapGestures(
                    onTap = {
                        visible = !visible
                        interactionTick++
                    },
                    onDoubleTap = {
                        haptics.tap()
                        onPlayPause()
                        interactionTick++
                    },
                )
            },
    ) {
        AnimatedVisibility(
            visible = visible || !transport.playing,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.fillMaxSize(),
        ) {
            FreeformControlContent(
                freeform = freeform,
                transport = transport,
                accentColor = accentColor,
                playIcon = playIcon,
                chapters = chapters,
                sponsorSegments = sponsorSegments,
                scrubbing = scrubbing,
                scrubPreviewMs = scrubPreviewMs,
                onPlayPause = {
                    haptics.tap()
                    interactionTick++
                    onPlayPause()
                },
                onSeek = {
                    interactionTick++
                    onSeek(it)
                },
                scrub = FullscreenScrubActions(
                    onScrubStart = { scrubbing = true; interactionTick++ },
                    onScrubEnd = { scrubbing = false; scrubPreviewMs = -1L; interactionTick++ },
                    onScrubLook = {},
                    onScrubPreview = { scrubPreviewMs = it },
                ),
            )
        }
    }
}

@Composable
private fun FreeformControlContent(
    freeform: HyperFreeformWindowState,
    transport: HyperFreeformTransport,
    accentColor: Color,
    playIcon: Int,
    chapters: List<VideoChapter>,
    sponsorSegments: List<SponsorSegment>,
    scrubbing: Boolean,
    scrubPreviewMs: Long,
    onPlayPause: () -> Unit,
    onSeek: (Long) -> Unit,
    scrub: FullscreenScrubActions,
) {
    val context = LocalContext.current
    val view = LocalView.current
    val hapticsEnabled = LocalHapticsEnabled.current
    val haptics = remember(context, hapticsEnabled, view) {
        VideoActionHaptics(context, hapticsEnabled, view)
    }
    Box(Modifier.fillMaxSize()) {
        FreeformRestoreChip(
            mini = freeform.isMini,
            onClick = {
                haptics.tap()
                freeform.onRestoreFullPage()
            },
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = 8.dp, end = 8.dp),
        )
        Box(
            modifier = Modifier
                .align(Alignment.Center)
                .size(if (freeform.isMini) 40.dp else 48.dp)
                .clip(CircleShape)
                .background(Color.Black.copy(alpha = 0.48f))
                .clickable(interactionSource = null, indication = null, onClick = onPlayPause),
            contentAlignment = Alignment.Center,
        ) {
            if (transport.playing) PauseGlyph() else PlayGlyph(playIcon, size = if (freeform.isMini) 20.dp else 24.dp)
        }
        FreeformBottomSeekRow(
            mini = freeform.isMini,
            transport = transport,
            scrubPreviewMs = scrubPreviewMs,
            scrubbing = scrubbing,
            chapters = chapters,
            sponsorSegments = sponsorSegments,
            accentColor = accentColor,
            onSeek = onSeek,
            scrub = scrub,
            modifier = Modifier.align(Alignment.BottomCenter),
        )
    }
}

@Composable
private fun FreeformRestoreChip(
    mini: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .clip(Capsule())
            .background(Color.Black.copy(alpha = 0.52f))
            .clickable(interactionSource = null, indication = null, onClick = onClick)
            .padding(horizontal = if (mini) 8.dp else 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        AppGlyph(MiuixIcons.Regular.ExpandMore, Color.White, size = 14.dp, contentDescription = "返回全页")
        if (!mini) {
            Text(text = "返回全页", color = Color.White, fontSize = 11.sp, maxLines = 1)
        }
    }
}

@Composable
private fun FreeformBottomSeekRow(
    mini: Boolean,
    transport: HyperFreeformTransport,
    scrubPreviewMs: Long,
    scrubbing: Boolean,
    chapters: List<VideoChapter>,
    sponsorSegments: List<SponsorSegment>,
    accentColor: Color,
    onSeek: (Long) -> Unit,
    scrub: FullscreenScrubActions,
    modifier: Modifier = Modifier,
) {
    val shownPos = if (scrubPreviewMs >= 0L) scrubPreviewMs else transport.positionMs
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.62f))))
            .padding(horizontal = if (mini) 8.dp else 12.dp, vertical = if (mini) 6.dp else 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FullscreenSeekBar(
            positionMs = shownPos,
            durationMs = transport.durationMs,
            bufferedMs = transport.bufferedMs,
            onSeek = onSeek,
            modifier = Modifier.weight(1f),
            externalPressed = scrubbing,
            scrub = scrub,
            chapters = chapters,
            accentColor = accentColor,
            sponsorSegments = sponsorSegments,
        )
        if (!mini) {
            Spacer(Modifier.width(8.dp))
            Text(
                text = "${formatPlayTime(shownPos)}/${formatPlayTime(transport.durationMs)}",
                color = Color.White.copy(alpha = 0.92f),
                fontSize = 10.5.sp,
                maxLines = 1,
            )
        }
    }
}

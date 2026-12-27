package com.aritxonly.bdfun.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.aritxonly.teakui.chrome.teakPageCapture

@Composable
internal fun LiveRoomRender.PortraitLiveLayout() {
    val density = LocalDensity.current
    val status = with(density) { WindowInsets.statusBars.getTop(density).toDp() }
    val nav = with(density) { WindowInsets.navigationBars.getBottom(density).toDp() }
    val ime = with(density) { WindowInsets.ime.getBottom(density).toDp() }
    val input = 58.dp + maxOf(ime, nav) + liveInputBottomRaise()
    val ratio = player?.aspectRatio?.collectAsState()?.value?.takeIf { it > 0f }
        ?: if (room.portrait) 9f / 16f else 16f / 9f
    val vertical = ratio < 1f
    val headerPx = remember { mutableIntStateOf(0) }
    BoxWithConstraints(Modifier.fillMaxSize().background(Color.Black)) {
        val header = maxOf(status + 82.dp, with(density) { headerPx.intValue.toDp() })
        val videoHeight = minOf(maxWidth / ratio, (maxHeight - header - nav - 126.dp).coerceAtLeast(0.dp))
        val start = (maxHeight * 0.22f).coerceIn(header, maxOf(header, maxHeight - videoHeight - nav - 158.dp))
        val chatTop = if (vertical) maxHeight * 0.62f else start + videoHeight
        if (!vertical) {
            Box(Modifier.fillMaxSize().teakPageCapture().roomGlow())
        }
        // 同一个视频输出跟随解码尺寸调整位置，切换清晰度不重建播放实例。
        val frame = if (vertical) Modifier.padding(top = status, bottom = nav).fillMaxSize()
            else Modifier.padding(top = start).fillMaxWidth().height(videoHeight)
        if (player != null || statusText != null) PortraitLivePlayer(frame, if (vertical) header - status + 4.dp else 0.dp,
            if (vertical) maxHeight - chatTop - nav else 0.dp)
        if (vertical) {
            Box(Modifier.fillMaxWidth().height(header + 40.dp).background(
                Brush.verticalGradient(listOf(Color(0xBF000000), Color.Transparent))))
            Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().fillMaxHeight(0.44f).background(
                Brush.verticalGradient(listOf(Color.Transparent, Color(0xA3000000)))))
        }
        RoomHeader(Modifier.onSizeChanged { headerPx.intValue = it.height })
        if (maxHeight > chatTop + input) {
            LiveChatList(messages = messages, enabled = danmakuEnabled, bubbles = true,
                muteState = ui.sessionMute,
                modifier = Modifier.padding(top = chatTop, bottom = input).fillMaxSize())
        }
        LiveInputBar(onSend, onLike, Modifier.align(Alignment.BottomCenter).fillMaxWidth(),
            liked = liked, onGifts = { ui.panel = LivePanel.Gifts })
    }
}

@Composable
private fun LiveRoomRender.PortraitLivePlayer(frame: Modifier, top: Dp, bottom: Dp) {
    Box(
        frame.background(Color.Black).onGloballyPositioned { coords ->
            val bounds = coords.boundsInWindow()
            val rect = android.graphics.Rect(
                bounds.left.toInt(), bounds.top.toInt(), bounds.right.toInt(), bounds.bottom.toInt(),
            )
            if (!rect.isEmpty) onPlayerBoundsChanged(rect)
        },
    ) {
        if (player != null) LivePlayerSurface(player, Modifier.fillMaxSize())
        else LiveVideoPlaceholder(room, statusText, Modifier.fillMaxSize())
        if (audioOnly) LiveAudioOnlyBackdrop(room, Modifier.fillMaxSize())
        val controls = Modifier.padding(top = top, bottom = bottom.coerceAtLeast(0.dp))
        LiveDanmakuOverlay(
            messages = messages, playing = isPlaying, enabled = danmakuEnabled && !roomOffline,
            fullscreen = false, roomEmotes = roomEmotes, sessionMuteFilter = ui.sessionMute::isMuted,
            modifier = controls.fillMaxSize(),
        )
        if (top == 0.dp) LivePlayerChrome(
            LiveChromeContent(
                landscape = false, playing = isPlaying, danmakuEnabled = danmakuEnabled,
                qualityLabel = qualities.firstOrNull { it.first == currentQuality }?.second ?: "清晰度",
                title = room.title, paused = settingsOpen,
            ),
            LiveChromeActions(
                onPlayPause = onTogglePlay, onReload = onReload, onToggleDanmaku = onToggleDanmaku,
                onOpenSettings = onOpenSettings, onOpenDanmakuSettings = onOpenDanmakuSettings,
                onToggleFullscreen = onToggleFullscreen, onBack = onBack, onOpenQuality = onOpenSettings,
            ),
            modifier = controls,
        )
        if (roomOffline) {
            LiveRoomOfflineCard(onReload = onReload, modifier = Modifier.align(Alignment.Center))
        } else if (audioOnly) {
            LiveAudioOnlyCapsule(onRestoreVideo = { onToggleAudioOnly(false) }, modifier = Modifier.align(Alignment.Center))
        }
    }
}

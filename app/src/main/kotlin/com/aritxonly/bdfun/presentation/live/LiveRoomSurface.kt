package com.aritxonly.bdfun.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.aritxonly.bdfun.core.model.live.LiveRoomInfo
import com.kyant.shapes.Capsule
import com.aritxonly.bdfun.design.HyperCornerShape

@Composable
internal fun LivePlayerSurface(
    player: com.aritxonly.bdfun.feature.live.presentation.LiveVideoOutput,
    modifier: Modifier = Modifier,
) {
    androidx.compose.ui.viewinterop.AndroidView(
        modifier = modifier.background(Color.Black),
        factory = { ctx -> player.createView(ctx) },
        update = { view -> player.bindView(view) },
        onRelease = { view -> player.releaseView(view) },
    )
}

/* ------------------------------------------------------------------ */
/* 播放器占位：接真实流之前，先用封面 + 渐变撑住画面                      */
/* ------------------------------------------------------------------ */


@Composable
internal fun LiveVideoPlaceholder(
    room: LiveRoomInfo,
    statusText: String? = null,
    modifier: Modifier = Modifier,
) {
    Box(modifier.background(Color.Black)) {
        Box(Modifier.fillMaxSize().roomGlow())
        // 画面上不再显示「直播中」角标，只在左下角保留分区文字
        if (room.areaText.isNotBlank()) {
            Text(
                text = room.areaText,
                color = Color.White.copy(alpha = 0.8f),
                fontSize = 13.2.sp,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = 14.dp, bottom = 12.dp),
            )
        }
        Text(
            text = statusText ?: "正在连接直播…",
            color = Color.White.copy(alpha = 0.55f),
            fontSize = 13.sp,
            modifier = Modifier
                .align(Alignment.Center)
                .padding(horizontal = 24.dp),
        )
    }
}

/** 直播间背景：和 BiliPai 的 LiveRoomBackground 完全一致——铺满裁切 + 60% 透明度，不叠渐变。 */

@Composable
internal fun BackdropGlow(room: LiveRoomInfo, modifier: Modifier = Modifier) {
    Box(modifier) {
        if (room.cover.isNotBlank()) {
            AsyncImage(
                model = room.cover,
                contentDescription = null,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = 0.6f },
                contentScale = androidx.compose.ui.layout.ContentScale.Crop,
            )
        }
    }
}

/* ------------------------------------------------------------------ */
/* 房间标题 + 关注                                                      */
/* ------------------------------------------------------------------ */


@Composable
internal fun FollowButton(
    following: Boolean,
    onClick: () -> Unit,
    compact: Boolean = false,
    mid: Long = 0L,
) {
    val longPress = if (mid > 0L) com.aritxonly.bdfun.design.LocalFollowMenu.current?.invoke(mid, following, onClick) else null
    val primary = top.yukonga.miuix.kmp.theme.MiuixTheme.colorScheme.primary
    val bg = if (following) Color.White.copy(alpha = 0.14f) else primary
    Box(
        modifier = Modifier
            .clip(Capsule())
            .background(bg)
            .combinedClickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onLongClick = longPress,
                onClick = onClick,
            )
            .padding(
                horizontal = if (compact) 11.dp else 16.dp,
                vertical = if (compact) 3.dp else 7.dp,
            ),
    ) {
        Text(
            text = if (following) "已关注" else "关注",
            color = if (following) Color.White.copy(alpha = 0.8f) else com.aritxonly.bdfun.design.contrastOnAccent(primary),
            fontSize = if (compact) 12.sp else 14.4.sp,
            fontWeight = FontWeight.Medium,
        )
    }
}

@Composable
internal fun LiveRoomRender.LiveVideoStageContent(
    fullscreen: Boolean,
    onChromeToggleFullscreen: () -> Unit,
    onChromeBack: () -> Unit,
    splitScreen: Boolean = false,
) {
    Box(
        Modifier
            .fillMaxSize()
            .onGloballyPositioned { coords ->
                val bounds = coords.boundsInWindow()
                val rect = android.graphics.Rect(
                    bounds.left.toInt(),
                    bounds.top.toInt(),
                    bounds.right.toInt(),
                    bounds.bottom.toInt(),
                )
                if (!rect.isEmpty) onPlayerBoundsChanged(rect)
            },
    ) {
        if (player != null) {
            LivePlayerSurface(player, Modifier.fillMaxSize())
        } else {
            LiveVideoPlaceholder(room, statusText, Modifier.fillMaxSize())
        }
        if (audioOnly) {
            LiveAudioOnlyBackdrop(room, Modifier.fillMaxSize())
        }
        LiveDanmakuOverlay(
            messages = messages,
            playing = isPlaying,
            enabled = danmakuEnabled && !roomOffline,
            fullscreen = fullscreen,
            roomEmotes = roomEmotes,
            sessionMuteFilter = ui.sessionMute::isMuted,
            modifier = Modifier.fillMaxSize(),
        )
        LivePlayerChrome(
            content = LiveChromeContent(
                fullscreen, isPlaying, danmakuEnabled,
                qualities.firstOrNull { it.first == currentQuality }?.second ?: "清晰度",
                room.title, settingsOpen, splitScreen = splitScreen,
            ),
            actions = LiveChromeActions(
                onTogglePlay, onReload, onToggleDanmaku, onOpenSettings,
                onOpenDanmakuSettings, onChromeToggleFullscreen, onChromeBack,
                onOpenQuality = onOpenSettings,
            ),
        )
        if (roomOffline) {
            LiveRoomOfflineCard(
                onReload = onReload,
                modifier = Modifier.align(Alignment.Center),
            )
        } else if (audioOnly) {
            LiveAudioOnlyCapsule(
                onRestoreVideo = { onToggleAudioOnly(false) },
                modifier = Modifier.align(Alignment.Center),
            )
        }
    }
}

@Composable
internal fun LiveAudioOnlyBackdrop(room: LiveRoomInfo, modifier: Modifier = Modifier) {
    val coverUrl = room.cover.ifBlank { room.face }
    Box(modifier.background(Color.Black)) {
        if (coverUrl.isNotBlank()) {
            AsyncImage(
                model = coverUrl,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = androidx.compose.ui.layout.ContentScale.Crop,
            )
        }
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.56f)))
    }
}

@Composable
internal fun LiveAudioOnlyCapsule(
    onRestoreVideo: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .clip(Capsule())
            .background(Color(0xFF1B1C22).copy(alpha = 0.88f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onRestoreVideo,
            )
            .padding(horizontal = 16.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(top.yukonga.miuix.kmp.theme.MiuixTheme.colorScheme.primary),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = "仅播声音省流中 · 点此恢复画面",
            color = Color.White,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
        )
    }
}

@Composable
internal fun LiveRoomOfflineCard(
    onReload: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .clip(HyperCornerShape(18.dp))
            .background(Color(0xFF1B1C22).copy(alpha = 0.90f))
            .padding(horizontal = 22.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = "主播已下播",
            color = Color.White,
            fontSize = 16.sp,
            fontWeight = FontWeight.SemiBold,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = "当前直播已结束，已停止后台省流",
            color = Color.White.copy(alpha = 0.68f),
            fontSize = 12.sp,
        )
        Spacer(Modifier.height(12.dp))
        val buttonBg = top.yukonga.miuix.kmp.theme.MiuixTheme.colorScheme.primary
        Box(
            modifier = Modifier
                .clip(Capsule())
                .background(buttonBg)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onReload,
                )
                .padding(horizontal = 16.dp, vertical = 7.dp),
        ) {
            Text(
                text = "刷新检查",
                color = com.aritxonly.bdfun.design.contrastOnAccent(buttonBg),
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
            )
        }
    }
}

/* ------------------------------------------------------------------ */
/* 弹幕列表                                                            */
/* ------------------------------------------------------------------ */

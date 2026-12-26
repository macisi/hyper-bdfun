package com.aritxonly.bdfun.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aritxonly.bdfun.core.application.PlaybackQueueState
import com.aritxonly.bdfun.core.common.formatDuration
import com.aritxonly.bdfun.core.domain.ListenCollectionLoadStatus
import com.aritxonly.bdfun.core.domain.ListenEffectiveScope
import com.aritxonly.bdfun.core.domain.ListenListSelection
import com.aritxonly.bdfun.core.domain.ListenTrackKey
import com.aritxonly.bdfun.core.model.video.VideoItem
import com.aritxonly.bdfun.design.HyperCornerShape
import com.aritxonly.teakui.icons.AppGlyph
import com.aritxonly.teakui.icons.AdaptiveTeakUIIcons.Companion.current as teakIcons
import top.yukonga.miuix.kmp.basic.Icon

@Composable
internal fun AudioCurrentQueueTab(
    state: AudioQueueDrawerStateHolder,
    info: FullscreenPlayerInfo,
    playback: FullscreenPlaybackState,
    queueState: PlaybackQueueState,
    accentColor: Color,
    coverSlot: @Composable (String, Modifier) -> Unit,
    drawerActions: AudioQueueDrawerActions,
    modifier: Modifier = Modifier,
) {
    val listenQueue = drawerActions.listen.queue
    val bvid = info.comments.bvid
    val meta = info.collectionMeta
    val hasCollection = meta.collectionId != null ||
        meta.collectionStatus == ListenCollectionLoadStatus.Loading ||
        meta.collectionStatus == ListenCollectionLoadStatus.Failed
    val hasCrossQueue = queueState.items.isNotEmpty()
    val effectiveScope = resolveAudioEffectiveScope(
        playback.toListenModeInput(), info, bvid, queueState, playback.listenUi.explicitSelection,
    )
    val viewingScope = when (val requested = state.viewingScope.value ?: effectiveScope) {
        ListenEffectiveScope.NativeCollection -> if (hasCollection) requested else effectiveScope
        ListenEffectiveScope.SourceQueue -> if (hasCrossQueue) requested else effectiveScope
        ListenEffectiveScope.CurrentVideoOnly -> requested
    }
    val collectionLabel = "合集 · ${meta.collectionTitle.ifBlank { "当前合集" }}"
    val queueLabel = queueState.sourceLabel.ifBlank { queueState.collectionTitle.ifBlank { "来源列表" } }
    val countText = when (viewingScope) {
        ListenEffectiveScope.NativeCollection -> "共 ${meta.episodes.size} 集"
        ListenEffectiveScope.SourceQueue -> "共 ${queueState.items.size} 首"
        ListenEffectiveScope.CurrentVideoOnly -> "共 ${info.pages.size} 集"
    }
    Column(modifier = modifier.fillMaxSize()) {
        if (hasCollection && hasCrossQueue) {
            AudioQueueScopeSwitcher(
                viewingScope = viewingScope,
                activeScope = effectiveScope,
                collectionLabel = collectionLabel,
                queueLabel = queueLabel,
                accentColor = accentColor,
                onSelectView = { state.viewingScope.value = it },
            )
        }
        AudioQueueModeHeader(
            playback = playback,
            showShuffle = viewingScope == ListenEffectiveScope.SourceQueue,
            shuffleEnabled = queueState.shuffleEnabled,
            countText = countText,
            accentColor = accentColor,
            onToggleShuffle = {
                val enabled = listenQueue.toggleShuffle()
                drawerActions.onToast(if (enabled) "已开启随机播放" else "已切回顺序序列")
            },
        )
        when (viewingScope) {
            ListenEffectiveScope.NativeCollection ->
                AudioCollectionQueueList(info, queueState, queueLabel, playback.playing, accentColor, drawerActions)
            ListenEffectiveScope.SourceQueue ->
                AudioCrossVideoQueueList(info, queueState, playback.playing, accentColor, coverSlot, drawerActions)
            ListenEffectiveScope.CurrentVideoOnly ->
                AudioPageFallbackQueueList(info, playback.playing, accentColor, drawerActions)
        }
    }
}

@Composable
private fun AudioQueueModeHeader(
    playback: FullscreenPlaybackState,
    showShuffle: Boolean,
    shuffleEnabled: Boolean,
    countText: String,
    accentColor: Color,
    onToggleShuffle: () -> Unit,
) {
    val overlay = LocalAudioOverlayColors.current
    Row(
        modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        ListenPlayModeChip(
            control = playback.listenPlayMode,
            accentColor = accentColor,
            compact = true,
        )
        if (showShuffle) {
            Row(
                modifier = Modifier
                    .clip(HyperCornerShape(100.dp))
                    .background(if (shuffleEnabled) accentColor.copy(alpha = 0.16f) else overlay.chipSurface)
                    .border(
                        width = 1.dp,
                        color = if (shuffleEnabled) accentColor.copy(alpha = 0.55f) else overlay.chipBorder,
                        shape = HyperCornerShape(100.dp),
                    )
                    .clickable(interactionSource = null, indication = null, onClick = onToggleShuffle)
                    .padding(horizontal = 10.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                AppGlyph(
                    teakIcons.drawables.ArrowLeftRight,
                    if (shuffleEnabled) accentColor else overlay.iconNormal,
                    size = 13.dp,
                )
                Text(
                    text = if (shuffleEnabled) "随机中" else "随机",
                    color = if (shuffleEnabled) accentColor else overlay.textPrimary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                )
            }
        }
        Spacer(Modifier.weight(1f))
        Text(text = countText, color = overlay.textMuted, fontSize = 11.sp)
    }
}

private class AudioQueueTrackRowActions(
    val onClick: () -> Unit,
    val onMoveUp: () -> Unit,
    val onMoveDown: () -> Unit,
    val onRemove: () -> Unit,
)

@Composable
private fun AudioCrossVideoQueueList(
    info: FullscreenPlayerInfo,
    queueState: PlaybackQueueState,
    playing: Boolean,
    accentColor: Color,
    coverSlot: @Composable (String, Modifier) -> Unit,
    drawerActions: AudioQueueDrawerActions,
) {
    val listenQueue = drawerActions.listen.queue
    val badgeLabel = queueState.sourceLabel.ifBlank { queueState.collectionTitle.ifBlank { "队列" } }
    val currentBvid = info.comments.bvid
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        itemsIndexed(queueState.items, key = { idx, item -> "q-${item.bvid}-$idx" }) { index, item ->
            AudioQueueTrackRow(
                index = index,
                item = item,
                active = index == queueState.index,
                playing = playing,
                badgeLabel = badgeLabel,
                accentColor = accentColor,
                canMoveUp = index > 0,
                canMoveDown = index < queueState.items.lastIndex,
                coverSlot = coverSlot,
                rowActions = AudioQueueTrackRowActions(
                    onClick = {
                        listenQueue.scope.selectScope(ListenListSelection.SourceQueue(queueState.generation))
                        val normalized = normalizeListenQueueVideo(item, audioOnly = true)
                        val trackKey = ListenTrackKey(normalized.bvid, normalized.cid)
                        if (normalized.bvid == currentBvid) {
                            listenQueue.commitTarget(trackKey, index)
                        } else if (drawerActions.onOpenVideo(normalized)) {
                            listenQueue.requestNextEntryAudioOnly()
                            listenQueue.commitTarget(trackKey, index)
                        }
                        drawerActions.onDismiss()
                    },
                    onMoveUp = { listenQueue.moveItem(index, index - 1) },
                    onMoveDown = { listenQueue.moveItem(index, index + 1) },
                    onRemove = { listenQueue.removeAt(index) },
                ),
            )
        }
    }
}

@Composable
private fun AudioQueueTrackRow(
    index: Int,
    item: VideoItem,
    active: Boolean,
    playing: Boolean,
    badgeLabel: String,
    accentColor: Color,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    coverSlot: @Composable (String, Modifier) -> Unit,
    rowActions: AudioQueueTrackRowActions,
) {
    val overlay = LocalAudioOverlayColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(HyperCornerShape(12.dp))
            .background(if (active) accentColor.copy(alpha = 0.18f) else overlay.rowSurface)
            .clickable(interactionSource = null, indication = null, onClick = rowActions.onClick)
            .padding(horizontal = 10.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "${index + 1}",
            color = if (active) accentColor else overlay.textMuted,
            fontSize = 11.sp,
            modifier = Modifier.width(24.dp),
        )
        coverSlot(
            item.cover,
            Modifier.size(width = 48.dp, height = 32.dp).clip(HyperCornerShape(6.dp))
                .background(overlay.thumbnailPlaceholder),
        )
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = item.title,
                color = if (active) accentColor else overlay.textPrimary,
                fontSize = 13.sp,
                fontWeight = if (active) FontWeight.Medium else FontWeight.Normal,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "${item.ownerName.ifBlank { "UP 主" }} · ${formatDuration(item.duration)}",
                    color = overlay.textSecondary,
                    fontSize = 10.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                AudioSourceBadge(badgeLabel)
            }
        }
        if (active) {
            CollectionPulse(accentColor, playing)
            Spacer(Modifier.width(4.dp))
        }
        AudioQueueIconAction(teakIcons.drawables.ArrowUpToLine, "上移", canMoveUp, rowActions.onMoveUp)
        AudioQueueIconAction(teakIcons.drawables.ArrowDownToLine, "下移", canMoveDown, rowActions.onMoveDown)
        AudioQueueVectorAction(teakIcons.Delete, "移除", rowActions.onRemove)
    }
}

@Composable
private fun AudioPageFallbackQueueList(
    info: FullscreenPlayerInfo,
    playing: Boolean,
    accentColor: Color,
    drawerActions: AudioQueueDrawerActions,
) {
    val overlay = LocalAudioOverlayColors.current
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        itemsIndexed(info.pages, key = { idx, page -> "p-${page.cid}-$idx" }) { index, page ->
            val active = page.cid == info.currentCid
            val isPart = index < info.partCount || info.collectionStartIndex < 0
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(HyperCornerShape(12.dp))
                    .background(if (active) accentColor.copy(alpha = 0.18f) else overlay.rowSurface)
                    .clickable(interactionSource = null, indication = null) {
                        if (!isPart) {
                            info.collectionMeta.collectionId?.let { colId ->
                                drawerActions.listen.queue.scope.selectScope(
                                    com.aritxonly.bdfun.core.domain.ListenListSelection.NativeCollection(
                                        colId, info.collectionMeta.collectionTitle,
                                    ),
                                )
                            }
                        }
                        drawerActions.onPageSelected(page)
                        drawerActions.onDismiss()
                    }
                    .padding(horizontal = 12.dp, vertical = 11.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "P${index + 1}",
                    color = if (active) accentColor else overlay.textMuted,
                    fontSize = 12.sp,
                    modifier = Modifier.width(34.dp),
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = page.part.ifBlank { "第 ${index + 1} 集" },
                        color = if (active) accentColor else overlay.textPrimary,
                        fontSize = 13.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(2.dp))
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(formatDuration(page.duration), color = overlay.textMuted, fontSize = 10.sp)
                        AudioSourceBadge(if (isPart) "分 P" else "合集")
                    }
                }
                if (active) CollectionPulse(accentColor, playing)
            }
        }
    }
}

@Composable
internal fun AudioSourceBadge(label: String, tint: Color = LocalAudioOverlayColors.current.textSecondary) {
    Text(
        text = label,
        color = tint,
        fontSize = 9.5.sp,
        fontWeight = FontWeight.Medium,
        modifier = Modifier
            .clip(HyperCornerShape(6.dp))
            .background(tint.copy(alpha = 0.14f))
            .padding(horizontal = 5.dp, vertical = 1.dp),
    )
}

@Composable
private fun AudioQueueIconAction(drawable: Int, description: String, enabled: Boolean, onClick: () -> Unit) {
    val overlay = LocalAudioOverlayColors.current
    Box(
        modifier = Modifier.size(28.dp).clip(CircleShape)
            .clickable(interactionSource = null, indication = null, enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        AppGlyph(drawable, if (enabled) overlay.iconNormal else overlay.iconDisabled, size = 15.dp)
    }
}

@Composable
private fun AudioQueueVectorAction(
    imageVector: androidx.compose.ui.graphics.vector.ImageVector,
    description: String,
    onClick: () -> Unit,
) {
    val overlay = LocalAudioOverlayColors.current
    Box(
        modifier = Modifier.size(28.dp).clip(CircleShape)
            .clickable(interactionSource = null, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = imageVector,
            contentDescription = description,
            tint = overlay.textSecondary,
            modifier = Modifier.size(15.dp),
        )
    }
}

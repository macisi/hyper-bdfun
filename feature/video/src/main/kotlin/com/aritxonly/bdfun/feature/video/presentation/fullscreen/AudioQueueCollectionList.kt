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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aritxonly.bdfun.core.application.PlaybackQueueState
import com.aritxonly.bdfun.core.common.formatDuration
import com.aritxonly.bdfun.core.domain.ListenCollectionLoadStatus
import com.aritxonly.bdfun.core.domain.ListenEffectiveScope
import com.aritxonly.bdfun.core.domain.ListenListSelection
import com.aritxonly.bdfun.core.domain.locateCurrentEpisodeIndex
import com.aritxonly.bdfun.core.model.video.VideoEpisode
import com.aritxonly.bdfun.design.HyperCornerShape

@Composable
internal fun AudioQueueScopeSwitcher(
    viewingScope: ListenEffectiveScope,
    activeScope: ListenEffectiveScope,
    collectionLabel: String,
    queueLabel: String,
    accentColor: Color,
    onSelectView: (ListenEffectiveScope) -> Unit,
) {
    val overlay = LocalAudioOverlayColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 10.dp)
            .clip(HyperCornerShape(12.dp))
            .background(overlay.segment.track)
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AudioScopeSegment(
            label = collectionLabel,
            selected = viewingScope == ListenEffectiveScope.NativeCollection,
            isActiveQueue = activeScope == ListenEffectiveScope.NativeCollection,
            accentColor = accentColor,
            onClick = { onSelectView(ListenEffectiveScope.NativeCollection) },
            modifier = Modifier.weight(1f),
        )
        AudioScopeSegment(
            label = queueLabel,
            selected = viewingScope == ListenEffectiveScope.SourceQueue,
            isActiveQueue = activeScope == ListenEffectiveScope.SourceQueue,
            accentColor = accentColor,
            onClick = { onSelectView(ListenEffectiveScope.SourceQueue) },
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun AudioScopeSegment(
    label: String,
    selected: Boolean,
    isActiveQueue: Boolean,
    accentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val overlay = LocalAudioOverlayColors.current
    val segmentColors = overlay.segment
    val segmentShape = HyperCornerShape(9.dp)
    val desc = if (isActiveQueue) "$label（当前播放队列）" else label
    Row(
        modifier = modifier
            .then(
                if (selected && segmentColors.shadowElevation > 0.dp) {
                    Modifier.shadow(
                        elevation = segmentColors.shadowElevation,
                        shape = RoundedCornerShape(9.dp),
                        clip = false,
                        ambientColor = Color.Black.copy(alpha = 0.14f),
                        spotColor = Color.Black.copy(alpha = 0.20f),
                    )
                } else {
                    Modifier
                },
            )
            .clip(segmentShape)
            .background(if (selected) segmentColors.active else Color.Transparent)
            .then(
                if (selected && segmentColors.activeBorder.alpha > 0f) {
                    Modifier.border(0.5.dp, segmentColors.activeBorder, segmentShape)
                } else {
                    Modifier
                },
            )
            .semantics { contentDescription = desc }
            .clickable(interactionSource = null, indication = null, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 7.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (isActiveQueue) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(accentColor),
            )
            Spacer(Modifier.width(6.dp))
        }
        Text(
            text = label,
            color = if (selected) overlay.textPrimary else overlay.textSecondary,
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
internal fun AudioCollectionQueueList(
    info: FullscreenPlayerInfo,
    queueState: PlaybackQueueState,
    queueLabel: String,
    playing: Boolean,
    accentColor: Color,
    drawerActions: AudioQueueDrawerActions,
) {
    val overlay = LocalAudioOverlayColors.current
    val meta = info.collectionMeta
    when (meta.collectionStatus) {
        ListenCollectionLoadStatus.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("正在加载合集分集信息…", color = overlay.textSecondary, fontSize = 13.sp)
        }
        ListenCollectionLoadStatus.Failed ->
            AudioCollectionFailedState(queueState, queueLabel, accentColor, drawerActions)
        else -> {
            val bvid = info.comments.bvid
            val activeIdx = locateCurrentEpisodeIndex(meta.episodes, bvid, info.currentCid)
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                itemsIndexed(meta.episodes, key = { idx, ep -> "col-${ep.bvid}-${ep.cid}-$idx" }) { index, ep ->
                    AudioCollectionEpisodeRow(
                        index = index,
                        episode = ep,
                        active = index == activeIdx,
                        playing = playing,
                        collectionId = meta.collectionId,
                        collectionTitle = meta.collectionTitle,
                        accentColor = accentColor,
                        drawerActions = drawerActions,
                    )
                }
            }
        }
    }
}

@Composable
private fun AudioCollectionFailedState(
    queueState: PlaybackQueueState,
    queueLabel: String,
    accentColor: Color,
    drawerActions: AudioQueueDrawerActions,
) {
    val overlay = LocalAudioOverlayColors.current
    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text("合集信息加载失败", color = overlay.textSecondary, fontSize = 13.sp)
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                text = "重试加载",
                color = accentColor,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.clip(HyperCornerShape(100.dp))
                    .background(accentColor.copy(alpha = 0.16f))
                    .clickable { drawerActions.onReloadDetail() }
                    .padding(horizontal = 14.dp, vertical = 7.dp),
            )
            if (queueState.items.isNotEmpty()) {
                Text(
                    text = "切到$queueLabel",
                    color = overlay.textPrimary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.clip(HyperCornerShape(100.dp))
                        .background(overlay.chipSurface)
                        .clickable {
                            drawerActions.listen.queue.scope.selectScope(
                                ListenListSelection.SourceQueue(queueState.generation),
                            )
                            drawerActions.onDismiss()
                        }
                        .padding(horizontal = 14.dp, vertical = 7.dp),
                )
            }
        }
    }
}

@Composable
private fun AudioCollectionEpisodeRow(
    index: Int,
    episode: VideoEpisode,
    active: Boolean,
    playing: Boolean,
    collectionId: String?,
    collectionTitle: String,
    accentColor: Color,
    drawerActions: AudioQueueDrawerActions,
) {
    val overlay = LocalAudioOverlayColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(HyperCornerShape(12.dp))
            .background(if (active) accentColor.copy(alpha = 0.14f) else Color.Transparent)
            .clickable(interactionSource = null, indication = null) {
                collectionId?.let { colId ->
                    drawerActions.listen.queue.scope.selectScope(
                        ListenListSelection.NativeCollection(colId, collectionTitle),
                    )
                }
                if (!active) {
                    drawerActions.onPageSelected(episode.toSwitchPage(index))
                }
                drawerActions.onDismiss()
            }
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "${index + 1}",
            color = if (active) accentColor else overlay.textMuted,
            fontSize = 12.sp,
            modifier = Modifier.width(30.dp),
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = episode.title.ifBlank { "第 ${index + 1} 集" },
                color = if (active) accentColor else overlay.textPrimary,
                fontSize = 13.5.sp,
                fontWeight = if (active) FontWeight.Medium else FontWeight.Normal,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            Text(formatDuration(episode.duration), color = overlay.textMuted, fontSize = 11.sp)
        }
        if (active) CollectionPulse(accentColor, playing)
    }
}

@Composable
internal fun AudioListenRetryPill(
    banner: ListenRetryBanner,
    accentColor: Color,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .clip(HyperCornerShape(100.dp))
            .background(Color.Black.copy(alpha = 0.68f))
            .border(1.dp, Color.White.copy(alpha = 0.16f), HyperCornerShape(100.dp))
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = banner.message,
            color = Color.White.copy(alpha = 0.92f),
            fontSize = 11.5.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = "重试",
            color = accentColor,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier
                .clip(HyperCornerShape(100.dp))
                .background(accentColor.copy(alpha = 0.18f))
                .clickable(interactionSource = null, indication = null, onClick = banner.onRetry)
                .padding(horizontal = 8.dp, vertical = 3.dp),
        )
        val fallbackLabel = banner.fallbackLabel
        val onFallback = banner.onFallback
        if (!fallbackLabel.isNullOrBlank() && onFallback != null) {
            Text(
                text = fallbackLabel,
                color = Color.White.copy(alpha = 0.88f),
                fontSize = 11.sp,
                modifier = Modifier
                    .clip(HyperCornerShape(100.dp))
                    .background(Color.White.copy(alpha = 0.12f))
                    .clickable(interactionSource = null, indication = null, onClick = onFallback)
                    .padding(horizontal = 8.dp, vertical = 3.dp),
            )
        }
    }
}

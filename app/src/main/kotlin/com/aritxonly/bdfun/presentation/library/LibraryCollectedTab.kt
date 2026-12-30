package com.aritxonly.bdfun.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.aritxonly.bdfun.core.model.library.CollectedFavoriteItem
import com.aritxonly.bdfun.core.model.library.CollectedFavoriteKind
import com.aritxonly.bdfun.core.model.video.VideoItem
import com.aritxonly.bdfun.design.HyperAlertDialog
import com.aritxonly.bdfun.design.HyperCornerShape
import com.aritxonly.bdfun.design.HyperDialogButton
import com.aritxonly.bdfun.feature.library.application.CollectedFavoritesUiState
import com.aritxonly.teakui.chrome.TeakLoadingArea
import com.aritxonly.teakui.teakContainerShape
import top.yukonga.miuix.kmp.theme.MiuixTheme

internal class LibraryCollectedActions(
    val onOpenDetail: (CollectedFavoriteItem) -> Unit = {},
    val onCloseDetail: () -> Unit = {},
    val onLoadMore: () -> Unit = {},
    val onLoadMoreDetail: () -> Unit = {},
    val onRetry: () -> Unit = {},
    val onUncollect: (CollectedFavoriteItem) -> Unit = {},
)

internal fun LazyGridScope.libraryCollectedItems(
    state: CollectedFavoritesUiState,
    actions: LibraryCollectedActions,
    onOpenVideo: (VideoItem) -> Unit,
    onPrepareCollection: (List<VideoItem>, String, String) -> Unit,
    switchItem: Modifier,
) {
    val active = state.detail.activeItem
    if (active != null) {
        libraryCollectedDetailItems(active, state, actions, onOpenVideo, onPrepareCollection, switchItem)
    } else {
        libraryCollectedOverviewItems(state, actions, switchItem)
    }
}

private fun LazyGridScope.libraryCollectedOverviewItems(
    state: CollectedFavoritesUiState,
    actions: LibraryCollectedActions,
    switchItem: Modifier,
) {
    if (state.loading && state.items.isEmpty()) {
        item(key = "collected-loading", span = { GridItemSpan(maxLineSpan) }) { TeakLoadingArea() }
        return
    }
    if (state.items.isEmpty()) {
        item(key = "collected-empty", span = { GridItemSpan(maxLineSpan) }) {
            CollectedStatusMessage(
                text = state.error ?: "还没有订阅的合集或收藏夹",
                retryLabel = if (state.error != null) "重试" else null,
                onRetry = actions.onRetry,
            )
        }
        return
    }
    itemsIndexed(state.items, key = { _, item -> "collected-${item.type}-${item.id}" }) { _, item ->
        CollectedFavoriteCard(item, switchItem) { actions.onOpenDetail(item) }
    }
    if (state.hasMore && state.error == null) {
        item(key = "collected-load-more", span = { GridItemSpan(maxLineSpan) }) {
            LaunchedEffect(state.items.size) { actions.onLoadMore() }
            Spacer(Modifier.height(8.dp))
        }
    }
    if (state.error != null) {
        item(key = "collected-error", span = { GridItemSpan(maxLineSpan) }) {
            CollectedStatusMessage(state.error, "重试", actions.onRetry)
        }
    }
}

private fun LazyGridScope.libraryCollectedDetailItems(
    active: CollectedFavoriteItem,
    state: CollectedFavoritesUiState,
    actions: LibraryCollectedActions,
    onOpenVideo: (VideoItem) -> Unit,
    onPrepareCollection: (List<VideoItem>, String, String) -> Unit,
    switchItem: Modifier,
) {
    item(key = "collected-detail-header", span = { GridItemSpan(maxLineSpan) }) {
        LibraryCollectedDetailHeader(active, state.detail.uncollecting) { actions.onUncollect(active) }
    }
    val detail = state.detail
    if (detail.loading && detail.videos.isEmpty()) {
        item(key = "collected-detail-loading", span = { GridItemSpan(maxLineSpan) }) { TeakLoadingArea() }
        return
    }
    if (detail.videos.isEmpty()) {
        item(key = "collected-detail-empty", span = { GridItemSpan(maxLineSpan) }) {
            CollectedStatusMessage(
                text = detail.error ?: "该合集暂时没有视频",
                retryLabel = if (detail.error != null) "重试" else null,
                onRetry = { actions.onOpenDetail(active) },
            )
        }
        return
    }
    videoResultRows(
        videos = detail.videos,
        keyPrefix = "collected-v-",
        onBeforeOpen = { video -> onPrepareCollection(detail.videos, video.bvid, active.title) },
        onOpenVideo = onOpenVideo,
        onVideoMenu = null,
        selectedIds = null,
        enableOneTake = true,
        itemModifier = switchItem,
    )
    if (detail.hasMore && detail.error == null) {
        item(key = "collected-detail-more", span = { GridItemSpan(maxLineSpan) }) {
            LaunchedEffect(detail.videos.size) { actions.onLoadMoreDetail() }
            Spacer(Modifier.height(8.dp))
        }
    }
    if (detail.error != null) {
        item(key = "collected-detail-error", span = { GridItemSpan(maxLineSpan) }) {
            CollectedStatusMessage(detail.error, "重试", actions.onLoadMoreDetail)
        }
    }
}

@Composable
private fun CollectedFavoriteCard(
    item: CollectedFavoriteItem,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val colors = MiuixTheme.colorScheme
    val typeLabel = if (item.kind == CollectedFavoriteKind.UgcSeason) "合集" else "收藏夹"
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .clip(teakContainerShape(16.dp))
            .background(colors.surfaceContainer)
            .clickable(onClick = onClick)
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AsyncImage(
            model = item.cover.ifBlank { null },
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .width(116.dp)
                .aspectRatio(16f / 10f)
                .clip(HyperCornerShape(10.dp))
                .background(colors.surfaceVariant),
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text(item.title, color = colors.onSurface, fontSize = 14.sp, fontWeight = FontWeight.Medium,
                maxLines = 2, overflow = TextOverflow.Ellipsis)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = typeLabel,
                    color = colors.primary,
                    fontSize = 10.sp,
                    modifier = Modifier
                        .clip(HyperCornerShape(5.dp))
                        .background(colors.primary.copy(alpha = 0.12f))
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                )
                if (item.upperName.isNotBlank()) {
                    Text(item.upperName, color = colors.onBackgroundVariant, fontSize = 11.5.sp,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            Text("${item.count} 个视频", color = colors.outline, fontSize = 11.sp)
        }
    }
}

@Composable
private fun LibraryCollectedDetailHeader(
    item: CollectedFavoriteItem,
    uncollecting: Boolean,
    onConfirmUncollect: () -> Unit,
) {
    val colors = MiuixTheme.colorScheme
    var confirmOpen by remember { mutableStateOf(false) }
    val actionLabel = if (item.kind == CollectedFavoriteKind.UgcSeason) "取消订阅" else "取消收藏"
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 10.dp)
            .clip(teakContainerShape(18.dp))
            .background(colors.surfaceContainer)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(item.title, color = colors.onSurface, fontSize = 17.sp, fontWeight = FontWeight.SemiBold,
                    maxLines = 2, overflow = TextOverflow.Ellipsis)
                val meta = listOfNotNull(
                    if (item.kind == CollectedFavoriteKind.UgcSeason) "订阅合集" else "订阅收藏夹",
                    item.upperName.takeIf { it.isNotBlank() },
                    "${item.count} 个视频",
                ).joinToString(" · ")
                Text(meta, color = colors.onBackgroundVariant, fontSize = 12.sp)
            }
            Text(
                text = if (uncollecting) "处理中…" else actionLabel,
                color = if (uncollecting) colors.outline else colors.error,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier
                    .clip(HyperCornerShape(10.dp))
                    .background(colors.error.copy(alpha = 0.1f))
                    .clickable(enabled = !uncollecting) { confirmOpen = true }
                    .padding(horizontal = 10.dp, vertical = 6.dp),
            )
        }
        if (item.intro.isNotBlank()) {
            Text(item.intro, color = colors.onBackgroundVariant, fontSize = 12.sp, maxLines = 3,
                overflow = TextOverflow.Ellipsis)
        }
    }
    HyperAlertDialog(
        show = confirmOpen,
        onDismissRequest = { confirmOpen = false },
        miuixTitle = actionLabel,
        miuixSummary = "确定要${actionLabel}「${item.title}」吗？",
        confirmButton = {
            HyperDialogButton(
                text = actionLabel,
                onClick = { confirmOpen = false; onConfirmUncollect() },
                destructive = true,
            )
        },
        dismissButton = {
            HyperDialogButton(
                text = "取消",
                onClick = { confirmOpen = false },
            )
        },
    )
}

@Composable
private fun CollectedStatusMessage(text: String, retryLabel: String? = null, onRetry: () -> Unit = {}) {
    val colors = MiuixTheme.colorScheme
    Column(
        modifier = Modifier.fillMaxWidth().padding(vertical = 72.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(text, color = colors.onBackgroundVariant, fontSize = 13.sp)
        if (retryLabel != null) {
            Text(
                text = retryLabel,
                color = colors.primary,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier
                    .clip(HyperCornerShape(8.dp))
                    .clickable(onClick = onRetry)
                    .padding(horizontal = 12.dp, vertical = 6.dp),
            )
        }
    }
}

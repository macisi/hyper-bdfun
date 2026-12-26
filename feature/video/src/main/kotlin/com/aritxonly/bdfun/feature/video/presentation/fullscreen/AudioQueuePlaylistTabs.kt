package com.aritxonly.bdfun.ui

import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aritxonly.bdfun.core.common.Outcome
import com.aritxonly.bdfun.core.common.formatDuration
import com.aritxonly.bdfun.core.model.library.FavoriteFolder
import com.aritxonly.bdfun.design.HyperCornerShape
import com.aritxonly.teakui.icons.AppGlyph
import com.aritxonly.teakui.icons.AdaptiveTeakUIIcons.Companion.current as teakIcons
import kotlinx.coroutines.launch

@Composable
internal fun AudioPartsSearchTab(
    state: AudioQueueDrawerStateHolder,
    info: FullscreenPlayerInfo,
    playing: Boolean,
    accentColor: Color,
    drawerActions: AudioQueueDrawerActions,
    modifier: Modifier = Modifier,
) {
    val filtered = state.filterPages(info.pages)
    val overlay = LocalAudioOverlayColors.current
    Column(modifier = modifier.fillMaxSize()) {
        AudioSearchInputBar(
            state = state.searchFieldState,
            placeholder = "搜索分 P / 合集关键词…",
        )
        Spacer(Modifier.height(10.dp))
        if (filtered.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("没有匹配的分 P 或合集条目", color = overlay.textSecondary, fontSize = 13.sp)
            }
            return@Column
        }
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            items(filtered, key = { "search-${it.index}-${it.value.cid}" }) { (index, page) ->
                val active = page.cid == info.currentCid
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(HyperCornerShape(12.dp))
                        .background(if (active) accentColor.copy(alpha = 0.18f) else overlay.rowSurface)
                        .clickable(interactionSource = null, indication = null) {
                            val isCollectionItem = info.collectionStartIndex >= 0 &&
                                (index >= info.partCount || info.partCount <= 1)
                            if (isCollectionItem) {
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
                        Text(formatDuration(page.duration), color = overlay.textMuted, fontSize = 10.sp)
                    }
                    if (active) CollectionPulse(accentColor, playing)
                }
            }
        }
    }
}

@Composable
internal fun AudioFavoritePlaylistsTab(
    state: AudioQueueDrawerStateHolder,
    pinnedIds: Set<Long>,
    accentColor: Color,
    coverSlot: @Composable (String, Modifier) -> Unit,
    drawerActions: AudioQueueDrawerActions,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val listenQueue = drawerActions.listen.queue
    val favorites = listenQueue.favorites
    val sorted = state.sortedFolders(pinnedIds)
    val overlay = LocalAudioOverlayColors.current
    Box(modifier = modifier.fillMaxSize()) {
        when {
            state.foldersLoading.value -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("正在读取收藏夹歌单…", color = overlay.textSecondary, fontSize = 13.sp)
            }
            state.unauthenticated.value -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("登录后可使用收藏夹歌单", color = overlay.textSecondary, fontSize = 13.sp)
            }
            state.foldersError.value != null -> Column(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Text(state.foldersError.value.orEmpty(), color = overlay.textSecondary, fontSize = 13.sp)
                Spacer(Modifier.height(10.dp))
                Text(
                    text = "重新加载",
                    color = accentColor,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.clip(HyperCornerShape(100.dp))
                        .background(accentColor.copy(alpha = 0.16f))
                        .clickable { scope.launch { state.ensureFoldersLoaded(favorites.loadFavoriteFolders, force = true) } }
                        .padding(horizontal = 14.dp, vertical = 6.dp),
                )
            }
            sorted.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("暂无收藏夹", color = overlay.textSecondary, fontSize = 13.sp)
            }
            else -> LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                items(sorted, key = { it.id }) { folder ->
                    AudioFavoriteFolderRow(
                        folder = folder,
                        pinned = folder.id in pinnedIds,
                        launching = state.launchingFolderId.value == folder.id,
                        accentColor = accentColor,
                        coverSlot = coverSlot,
                        onPinToggle = { favorites.togglePinFolder(folder.id) },
                        onLaunch = {
                            if (state.launchingFolderId.value != null) return@AudioFavoriteFolderRow
                            scope.launch {
                                state.launchingFolderId.value = folder.id
                                when (val result = favorites.loadFolderVideos(folder.id, 1)) {
                                    is Outcome.Success -> {
                                        val videos = result.value.first
                                        val first = favorites.launchFolderPlaylist(folder, videos)
                                        if (first != null) {
                                            listenQueue.requestNextEntryAudioOnly()
                                            drawerActions.onOpenVideo(first)
                                            drawerActions.onDismiss()
                                        } else {
                                            drawerActions.onToast("收藏夹「${folder.title}」暂无可播稿件")
                                        }
                                    }
                                    is Outcome.Failure -> drawerActions.onToast("读取收藏夹失败，请重试")
                                }
                                state.launchingFolderId.value = null
                            }
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun AudioFavoriteFolderRow(
    folder: FavoriteFolder,
    pinned: Boolean,
    launching: Boolean,
    accentColor: Color,
    coverSlot: @Composable (String, Modifier) -> Unit,
    onPinToggle: () -> Unit,
    onLaunch: () -> Unit,
) {
    val overlay = LocalAudioOverlayColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(HyperCornerShape(14.dp))
            .background(if (pinned) overlay.rowSurfaceElevated else overlay.rowSurface)
            .clickable(interactionSource = null, indication = null, onClick = onLaunch)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        coverSlot(
            folder.cover,
            Modifier.size(44.dp).clip(HyperCornerShape(10.dp)).background(overlay.thumbnailPlaceholder),
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = folder.title,
                    color = overlay.textPrimary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (pinned) AudioSourceBadge("我的歌单", accentColor)
            }
            Spacer(Modifier.height(2.dp))
            Text(
                text = if (launching) "正在准备纯音频队列…" else "${folder.count} 个稿件 · 一键替换队列并纯音频开播",
                color = overlay.textSecondary,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .clickable(interactionSource = null, indication = null, onClick = onPinToggle),
            contentAlignment = Alignment.Center,
        ) {
            AppGlyph(
                if (pinned) teakIcons.drawables.StarFilled else teakIcons.drawables.Star,
                if (pinned) accentColor else overlay.iconNormal,
                size = 18.dp,
            )
        }
    }
}

@Composable
private fun AudioSearchInputBar(state: TextFieldState, placeholder: String) {
    val overlay = LocalAudioOverlayColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(HyperCornerShape(12.dp))
            .background(overlay.searchSurface)
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AppGlyph(teakIcons.Search, overlay.iconNormal, size = 16.dp)
        Spacer(Modifier.width(8.dp))
        Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (state.text.isEmpty()) {
                Text(placeholder, color = overlay.textMuted, fontSize = 13.sp)
            }
            BasicTextField(
                state = state,
                lineLimits = TextFieldLineLimits.SingleLine,
                textStyle = TextStyle(color = overlay.textPrimary, fontSize = 13.sp),
                cursorBrush = SolidColor(overlay.textPrimary),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (state.text.isNotEmpty()) {
            Box(
                modifier = Modifier.size(22.dp).clip(CircleShape).clickable { state.clearText() },
                contentAlignment = Alignment.Center,
            ) {
                AppGlyph(teakIcons.Close, overlay.iconNormal, size = 14.dp)
            }
        }
    }
}

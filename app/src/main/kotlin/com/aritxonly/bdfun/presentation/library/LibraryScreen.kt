package com.aritxonly.bdfun.ui

import androidx.activity.compose.BackHandler
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aritxonly.bdfun.ui.ReconcileVideoPager as ReconcilePager
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import kotlinx.coroutines.flow.filterNot
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.aritxonly.bdfun.core.domain.PlaybackQueueLaunchMode
import com.aritxonly.bdfun.core.domain.PlaybackQueueOrigin
import com.aritxonly.bdfun.feature.library.application.*

@Composable
internal fun LibraryScreen(
    request: LibraryScreenRequest, navigation: LibraryNavigation, dependencies: LibraryDependencies,
    searchOverlayHost: LibrarySearchOverlayHost? = null,
) {
    val runtime = rememberLibraryRuntime(request, navigation, dependencies)
    LibraryEffects(runtime, searchOverlayHost)
    if (!request.loggedIn) { LibraryGuest(navigation.onNeedLogin); return }
    LibraryContent(runtime, searchOverlayHost)
}

@Composable
private fun LibraryContent(runtime: LibraryRuntime, searchOverlayHost: LibrarySearchOverlayHost? = null) {
    // 批量操作时保留当前画面，避免每批成功后把下一页补到视口里再播放动画。
    val data by androidx.compose.runtime.key(runtime.data) {
        val rows = remember(runtime.data) { runtime.data.state.filterNot { it.busy } }
        rows.collectAsStateWithLifecycle(initialValue = LibraryUiState())
    }
    val interaction by androidx.compose.runtime.key(runtime.interaction) { runtime.interaction.state.collectAsStateWithLifecycle() }
    val pagerState = runtime.pager
    val progress = remember { derivedStateOf { pagerState.currentPage + pagerState.currentPageOffsetFraction } }
    if (searchOverlayHost != null) {
        // 搜索页挂在 Activity 的 overlay 槽里：这里只交付运行时和展开状态，
        // 数据由搜索页自己 collect，避免闭包残留。
        androidx.compose.runtime.SideEffect {
            searchOverlayHost.runtime = runtime
            searchOverlayHost.searching = interaction.searching
        }
        androidx.compose.runtime.DisposableEffect(searchOverlayHost) {
            onDispose {
                searchOverlayHost.searching = false
                searchOverlayHost.runtime = null
                searchOverlayHost.resetFavoritesChrome()
            }
        }
    }
    Box(modifier = Modifier.fillMaxSize()) {
        ReconcilePager(pagerState)
        HorizontalPager(state = pagerState, modifier = Modifier.fillMaxSize(),
                userScrollEnabled = runtime.request.fixedMode == null,
                beyondViewportPageCount = 0, overscrollEffect = null, pageSpacing = 12.dp) { page ->
            LibraryPagerPage(runtime, data, interaction, progress, runtime.request.fixedMode ?: page, searchOverlayHost)
        }

        LibraryTransferSheet(runtime, data, interaction)
    }
}

@Composable
internal fun LibraryPagerPage(
    runtime: LibraryRuntime, data: LibraryUiState, interaction: LibraryInteractionState, progress: State<Float>, mode: Int,
    searchOverlayHost: LibrarySearchOverlayHost? = null,
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val allowTransfer = mode == 0
    val favoriteState = rememberFavoritePageState(runtime)
    val collectedState by runtime.collected.state.collectAsStateWithLifecycle()
    val detailFolder = favoriteState.detailFolderId?.let { id -> data.favorites.folders.firstOrNull { it.id == id } }
    LaunchedEffect(data.favorites.folders, data.favorites.ready) { if (mode == 0) favoriteState.syncWithFolders() }
    LaunchedEffect(mode, favoriteState.tab) {
        if (mode == 0 && favoriteState.tab == FavoriteViewTab.Subscriptions) runtime.collected.loadIfNeeded()
    }
    if (mode == 0) {
        BackHandler(enabled = runtime.currentMode == 0) {
            if (searchOverlayHost?.dismissTopMenu?.invoke() == true) return@BackHandler
            if (!favoriteState.back()) runtime.navigation.onBack()
        }
        SyncFavoriteChrome(searchOverlayHost, runtime, detailFolder, favoriteState)
    }
    val morphMenu = rememberLibraryCardMorphMenu(
        allowTransfer = allowTransfer,
        readOnlyCollection = mode == 0 && favoriteState.tab == FavoriteViewTab.Subscriptions,
        context = context,
        scope = scope,
        runtime = runtime,
    )
    val modeContent = remember(runtime.interaction, data, interaction, mode, favoriteState.tab, favoriteState.detailFolderId, collectedState) {
        libraryModeContent(runtime.interaction, data, interaction, mode, favoriteState.tab, favoriteState.detailFolderId, collectedState)
    }
    androidx.compose.runtime.CompositionLocalProvider(LocalVideoCardMorphMenu provides morphMenu) {
        LibraryModePage(
            content = modeContent,
            layout = LibraryModeLayout(mode, runtime.request.title, runtime.request.fixedMode == null,
                mode == runtime.currentMode, progress, runtime.presentation.scrollTopTick,
                removal = data.removalSeq.takeIf { it > 0 }?.let { LibraryRemoval(it, data.removedKeys) }),
            actions = LibraryModeActions(
                runtime.data, runtime::selectMode, runtime.interaction::toggleSelected,
                runtime::selectFolder,
                onOpenVideo = { video ->
                    val nonVideo = if (mode == 1) findNonVideoHistory(data.history.entries, video) else null
                    if (nonVideo != null) openNonVideoHistory(context, nonVideo)
                    else runtime.navigation.onOpenVideo(video)
                },
                { runtime.loadMore(mode) },
                { items, bvid, title ->
                    val (origin, launchMode, sourceLabel) = when (mode) {
                        1 -> Triple(PlaybackQueueOrigin.History, PlaybackQueueLaunchMode.HistorySingleItem, "历史记录")
                        2 -> Triple(PlaybackQueueOrigin.WatchLater, PlaybackQueueLaunchMode.Default, "稍后再看")
                        else -> Triple(PlaybackQueueOrigin.Favorites, PlaybackQueueLaunchMode.Default, "收藏夹")
                    }
                    runtime.dependencies.localCollection.clear()
                    runtime.dependencies.playbackQueue.set(
                        items, bvid, title, libraryAutoContinue(context, mode),
                        sourceLabel, origin, launchMode,
                    )
                },
                onHistoryCategory = runtime.interaction::setHistoryCategory,
                onPrepareCollection = { items, bvid, title ->
                    val (origin, sourceLabel) = if (mode == 0) {
                        PlaybackQueueOrigin.Favorites to "收藏夹"
                    } else {
                        PlaybackQueueOrigin.WatchLater to "稍后再看"
                    }
                    runtime.dependencies.playbackQueue.set(
                        items, bvid, title, libraryAutoContinue(context, mode),
                        sourceLabel, origin, PlaybackQueueLaunchMode.Default,
                    )
                    runtime.dependencies.localCollection.set(bvid, items, title)
                    if (mode == 0) runtime.completeFavoritePlaylist(
                        bvid, title, data.favorites.folders.getOrNull(data.favorites.index)?.id,
                    )
                },
                favorite = libraryFavoriteActions(runtime, favoriteState),
            ),
        )
    }
    if (mode == 0) LibraryFavoriteEditorHost(runtime, data, favoriteState)
}

/** 视频卡片的保存封面 / 删除 / 移动复制菜单项；首页/空间/媒体库共用同一套形变菜单。 */
@Composable
private fun rememberLibraryCardMorphMenu(
    allowTransfer: Boolean,
    readOnlyCollection: Boolean,
    context: android.content.Context,
    scope: kotlinx.coroutines.CoroutineScope,
    runtime: LibraryRuntime,
) = rememberVideoCardMorphMenuHandler { video ->
    buildList {
        add(com.aritxonly.teakui.navigation.TeakMorphMenuItem("保存封面", enabled = video.cover.isNotBlank()) {
            saveVideoCover(context, scope, video.cover)
        })
        if (!readOnlyCollection) {
            add(com.aritxonly.teakui.navigation.TeakMorphMenuItem("删除", danger = true) {
                runtime.sheetAction("delete", video)
            })
        }
        if (allowTransfer) {
            if (!readOnlyCollection) {
                add(com.aritxonly.teakui.navigation.TeakMorphMenuItem("移动到收藏夹") {
                    runtime.sheetAction("move", video)
                })
            }
            add(com.aritxonly.teakui.navigation.TeakMorphMenuItem("复制到收藏夹") {
                runtime.sheetAction("copy", video)
            })
        }
    }
}

internal fun libraryModeContent(
    interaction: LibraryInteractionStateHolder, data: LibraryUiState, ui: LibraryInteractionState, mode: Int,
    favoriteTab: FavoriteViewTab = FavoriteViewTab.Videos, detailFolderId: Long? = null,
    collected: CollectedFavoritesUiState = CollectedFavoritesUiState(),
) = LibraryModeContent(
    favorite = FavoriteContentState(
        folders = data.favorites.folders,
        foldersReady = data.favorites.ready,
        folderIndex = data.favorites.index,
        folderVideos = interaction.visibleVideos(data.favorites.videos),
        favoriteTab = favoriteTab,
        detailFolderId = detailFolderId,
        folderPreviews = data.favorites.folderPreviews,
        previewLoadingIds = data.favorites.previewLoadingIds,
        previewFailedIds = data.favorites.previewFailedIds,
        collected = collected,
    ),
    historyEntries = interaction.visibleEntries(data.history.entries),
    watchLaterEntries = interaction.visibleEntries(data.watchLater).take(ui.watchLaterVisibleCount),
    loading = data.loading[mode] == true,
    error = data.errors[mode],
    batchMode = ui.batchMode,
    selected = ui.selected,
    canLoadMore = when (mode) {
        0 -> data.favorites.hasMore
        1 -> data.history.hasMore
        else -> ui.watchLaterVisibleCount < data.watchLater.size
    },
    allWatchLater = data.watchLater.map { it.toVideoItem() },
)

@Composable
internal fun LibrarySearchOverlay(
    runtime: LibraryRuntime, data: LibraryUiState, ui: LibraryInteractionState,
    title: String = runtime.request.title,
    windowAlpha: Float, maskAlpha: Float, contentAlpha: Float, rise: Float,
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val interaction = runtime.interaction
    val mode = runtime.currentMode
    // 搜索页在动画期间每帧都会重组：按数据/关键词缓存过滤结果，
    // 避免每帧对整页收藏/历史做一遍 filter + map。
    val results = remember(
        mode, ui.query, ui.watchLaterVisibleCount,
        data.favorites.videos, data.history.entries, data.watchLater,
    ) {
        when (mode) {
            0 -> interaction.visibleVideos(data.favorites.videos)
            1 -> interaction.visibleEntries(data.history.entries).map { it.toVideoItem() }
            else -> interaction.visibleEntries(data.watchLater).take(ui.watchLaterVisibleCount).map { it.toVideoItem() }
        }
    }
    val historyEntries = remember(mode, data.history.entries) {
        if (mode == 1) data.history.entries.associateBy { it.bvid to it.cid } else emptyMap()
    }
    LibrarySearchPage(
        LibrarySearchContent(
            title, ui.searchHistory, results, data.loading[mode] == true, data.errors[mode],
            historyEntries,
        ),
        // 搜索结果里点开的视频同样先准备队列，否则播完没有下一集可连。
        LibrarySearchActions(interaction::clearSearchHistory, interaction::submitQuery, interaction::closeSearch) { video ->
            if (mode == 1) {
                val nonVideo = historyEntries[video.bvid to video.cid]?.takeIf { !it.isVideoPlayable }
                if (nonVideo != null) {
                    openNonVideoHistory(context, nonVideo)
                    return@LibrarySearchActions
                }
            }
            val folderTitle = when (mode) { 0 -> data.favorites.folders.getOrNull(data.favorites.index)?.title ?: "收藏"; 2 -> "稍后再看"; else -> "" }
            val queue = when (mode) {
                0 -> data.favorites.videos
                2 -> data.watchLater.map { it.toVideoItem() }
                else -> results.filter { item -> historyEntries[item.bvid to item.cid]?.isVideoPlayable != false }
            }
            val (origin, launchMode, sourceLabel) = when (mode) {
                0 -> Triple(PlaybackQueueOrigin.Favorites, PlaybackQueueLaunchMode.Default, "收藏夹")
                1 -> Triple(PlaybackQueueOrigin.History, PlaybackQueueLaunchMode.HistorySingleItem, "历史记录")
                else -> Triple(PlaybackQueueOrigin.WatchLater, PlaybackQueueLaunchMode.Default, "稍后再看")
            }
            runtime.dependencies.playbackQueue.set(
                queue, video.bvid, folderTitle, libraryAutoContinue(context, mode),
                sourceLabel, origin, launchMode,
            )
            if (folderTitle.isNotEmpty()) runtime.dependencies.localCollection.set(video.bvid, queue, folderTitle)
            else runtime.dependencies.localCollection.clear()
            if (mode == 0) runtime.completeFavoritePlaylist(
                video.bvid, folderTitle, data.favorites.folders.getOrNull(data.favorites.index)?.id,
            )
            runtime.navigation.onOpenVideo(video)
        },
        windowAlpha = windowAlpha,
        maskAlpha = maskAlpha,
        contentAlpha = contentAlpha,
        rise = rise,
    )
}

@Composable
internal fun LibraryTransferSheet(runtime: LibraryRuntime, data: LibraryUiState, ui: LibraryInteractionState) {
    val folders = data.favorites.folders
    val folderIndex = data.favorites.index
    // 移动 / 复制：与视频页点「收藏」后弹出的收藏夹菜单同一套底部面板。
    val activeTransfer = ui.transferMode
    val collectedDetailActive = runtime.collected.state.collectAsStateWithLifecycle().value.detail.activeItem != null
    val copyFromCollected = activeTransfer == 2 && collectedDetailActive
    val sourceId = if (copyFromCollected) null else folders.getOrNull(folderIndex)?.id
    val targets = androidx.compose.runtime.remember(folders, sourceId) {
        if (sourceId == null) folders else folders.filter { it.id != sourceId }
    }
    val folderOptions = androidx.compose.runtime.remember(targets) {
        targets.map { folder ->
            com.aritxonly.bdfun.feature.library.presentation.FavoriteFolderOption(
                folder.id, folder.title, folder.count,
            )
        }
    }
    com.aritxonly.bdfun.feature.library.presentation.FavoriteFolderSheet(
        show = activeTransfer != null,
        state = com.aritxonly.bdfun.feature.library.presentation.FavoriteFolderSheetUiState(
            title = if (activeTransfer == 1) "移动到收藏夹" else "复制到收藏夹",
            description = "点按收藏夹即可${if (activeTransfer == 1) "移动" else "复制"} · 已选择 ${ui.selected.size} 个视频",
            folders = folderOptions,
            singleChoice = true,
            creatingFolder = data.favorites.creatingFolder,
            createdFolderId = data.favorites.createdFolderId,
            emptyMessage = "没有其他可用的收藏夹",
        ),
        onDismiss = runtime.interaction::dismissTransfer,
        onSelect = { id -> targets.firstOrNull { it.id == id }?.let { runtime.transfer(activeTransfer ?: 2, it) } },
        onCreateFolder = { title, isPublic ->
            val kind = activeTransfer ?: 2
            runtime.createFolder(title, isPublic) { folder ->
                // 面板已关闭时只保留新收藏夹，不再顺手移动/复制。
                if (runtime.interaction.state.value.transferMode == kind) runtime.transfer(kind, folder)
            }
        },
    )
}

private fun findNonVideoHistory(
    entries: List<com.aritxonly.bdfun.core.model.library.HistoryItem>,
    video: com.aritxonly.bdfun.core.model.video.VideoItem,
) = entries.firstOrNull { it.bvid == video.bvid && it.cid == video.cid && !it.isVideoPlayable }

private fun openNonVideoHistory(context: android.content.Context, entry: com.aritxonly.bdfun.core.model.library.HistoryItem) {
    when {
        entry.business.equals("live", ignoreCase = true) && entry.aid > 0L ->
            com.aritxonly.bdfun.navigateToLiveRoom(context, entry.aid)
        else -> {
            val url = entry.externalWebUrl()
            if (url != null) com.aritxonly.bdfun.openInAppWebPage(context, url)
            else context.showToast("暂不支持打开该类型记录")
        }
    }
}

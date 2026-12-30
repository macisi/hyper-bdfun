package com.aritxonly.bdfun.ui

import com.aritxonly.bdfun.presentation.common.PageClickSpec
import com.aritxonly.bdfun.ui.ReconcileVideoPager as ReconcilePager
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.aritxonly.bdfun.core.model.library.FavoriteFolder
import com.aritxonly.bdfun.feature.library.application.CollectedFavoritesUiState
import com.aritxonly.bdfun.feature.library.application.FavoriteViewTab
import com.aritxonly.bdfun.feature.library.application.LibraryInteractionState
import com.aritxonly.bdfun.feature.library.application.LibraryInteractionStateHolder
import com.aritxonly.bdfun.feature.library.application.LibrarySession
import com.aritxonly.bdfun.feature.library.application.LibrarySessionState
import com.aritxonly.bdfun.feature.library.application.LibraryUiState
import com.aritxonly.bdfun.feature.library.application.closeCollectedDetail
import com.aritxonly.bdfun.feature.library.application.confirmDeleteFolder
import com.aritxonly.bdfun.feature.library.application.createFolder
import com.aritxonly.bdfun.feature.library.application.editFolder
import com.aritxonly.bdfun.feature.library.application.loadMoreCollected
import com.aritxonly.bdfun.feature.library.application.loadMoreCollectedDetail
import com.aritxonly.bdfun.feature.library.application.openCollectedDetail
import com.aritxonly.bdfun.feature.library.application.openPreviewVideo
import com.aritxonly.bdfun.feature.library.application.openSearchVideo
import com.aritxonly.bdfun.feature.library.application.openVideo
import com.aritxonly.bdfun.feature.library.application.prepareCollection
import com.aritxonly.bdfun.feature.library.application.prepareQueue
import com.aritxonly.bdfun.feature.library.application.retryCollected
import com.aritxonly.bdfun.feature.library.application.sheetAction
import com.aritxonly.bdfun.feature.library.application.toVideoItem
import com.aritxonly.bdfun.feature.library.application.transfer
import com.aritxonly.bdfun.feature.library.application.uncollectCollected
import com.aritxonly.bdfun.feature.library.presentation.FavoriteFolderDeleteDialog
import com.aritxonly.bdfun.feature.library.presentation.FavoriteFolderEditorSheet
import com.aritxonly.bdfun.feature.library.presentation.FavoriteFolderOption
import com.aritxonly.bdfun.feature.library.presentation.FavoriteFolderSheet
import com.aritxonly.bdfun.feature.library.presentation.FavoriteFolderSheetUiState
import com.aritxonly.teakui.navigation.TeakMorphMenuItem
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

@Composable
internal fun LibraryScreen(
    session: LibrarySession,
    state: LibrarySessionState,
    loggedIn: Boolean,
    fixedMode: Int?,
    title: String,
    onNeedLogin: () -> Unit,
) {
    if (!loggedIn) {
        LibraryGuest(onNeedLogin)
        return
    }
    LibraryContent(session, state, fixedMode, title)
}

@Composable
private fun LibraryContent(
    session: LibrarySession,
    state: LibrarySessionState,
    fixedMode: Int?,
    title: String,
) {
    // 批量操作时保留当前画面，避免每批成功后把下一页补到视口里再播放动画。
    var stableData by remember(session) { mutableStateOf(state.data) }
    if (!state.data.busy) stableData = state.data
    val data = stableData
    val pagerCount = if (fixedMode == null) MODES.size else 1
    val pagerState = rememberPagerState(pageCount = { pagerCount })
    val progress = remember { derivedStateOf { pagerState.currentPage + pagerState.currentPageOffsetFraction } }
    val pagerScope = rememberCoroutineScope()
    LaunchedEffect(session, pagerState.currentPage, fixedMode) {
        session.onPageChanged(fixedMode ?: pagerState.currentPage)
    }
    Box(modifier = Modifier.fillMaxSize()) {
        ReconcilePager(pagerState)
        HorizontalPager(
            state = pagerState,
            modifier = Modifier.fillMaxSize(),
            userScrollEnabled = fixedMode == null,
            beyondViewportPageCount = 0,
            overscrollEffect = null,
            pageSpacing = 12.dp,
        ) { page ->
            LibraryPagerPage(
                session = session,
                state = state,
                data = data,
                title = title,
                fixedMode = fixedMode,
                progress = progress,
                mode = fixedMode ?: page,
                onSelectMode = { target ->
                    pagerScope.launch { pagerState.animateScrollToPage(target, animationSpec = PageClickSpec) }
                },
            )
        }
        LibraryTransferSheet(session, data, state.interaction, state.collected)
        if (state.mode == 0) {
            LibraryFavoriteEditorHost(session, state)
        }
    }
}

@Composable
private fun LibraryPagerPage(
    session: LibrarySession,
    state: LibrarySessionState,
    data: LibraryUiState,
    title: String,
    fixedMode: Int?,
    progress: State<Float>,
    mode: Int,
    onSelectMode: (Int) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val favoritesView = state.favoritesView
    val allowTransfer = mode == 0
    val readOnlyCollection = mode == 0 && favoritesView.tab == FavoriteViewTab.Subscriptions
    val morphMenu = rememberLibraryCardMorphMenu(allowTransfer, readOnlyCollection, context, scope, session)
    val modeContent = remember(
        session.interactionHolder,
        data,
        state.interaction,
        mode,
        favoritesView.tab,
        favoritesView.detailFolderId,
        state.collected,
    ) {
        libraryModeContent(
            session.interactionHolder,
            data,
            state.interaction,
            mode,
            favoritesView.tab,
            favoritesView.detailFolderId,
            state.collected,
        )
    }
    val favoriteActions = remember(session) { libraryFavoriteActions(session) }
    CompositionLocalProvider(LocalVideoCardMorphMenu provides morphMenu) {
        LibraryModePage(
            content = modeContent,
            layout = LibraryModeLayout(
                mode = mode,
                title = title,
                showModeTabs = fixedMode == null,
                isActive = mode == state.mode,
                modeProgress = progress,
                scrollTopTick = state.scrollTopTick,
                removal = data.removalSeq.takeIf { it > 0 }?.let { LibraryRemoval(it, data.removedKeys) },
            ),
            actions = LibraryModeActions(
                owner = session.dataHolder,
                onSelectMode = onSelectMode,
                onToggleSelected = session::toggleSelected,
                onFolderSelect = session::selectFolder,
                onOpenVideo = { video -> session.openVideo(mode, video) },
                onLoadMore = { session.loadMore(mode) },
                onPrepareQueue = { items, bvid, itemTitle -> session.prepareQueue(mode, items, bvid, itemTitle) },
                onPrepareCollection = { items, bvid, itemTitle ->
                    session.prepareCollection(mode, items, bvid, itemTitle)
                },
                onHistoryCategory = session::setHistoryCategory,
                favorite = favoriteActions,
            ),
        )
    }
}

private fun libraryFavoriteActions(session: LibrarySession): LibraryFavoriteActions = LibraryFavoriteActions(
    onSelectTab = session::selectFavoriteTab,
    onOpenFolderDetail = session::openFolderDetail,
    onLoadFolderPreview = session::loadFolderPreview,
    onOpenPreviewVideo = session::openPreviewVideo,
    onOpenCreateFolder = session::openCreateFolder,
    onOpenEditFolder = session::openEditFolder,
    onRequestDeleteFolder = { folder -> session.requestDeleteFolder(folder.id) },
    collected = LibraryCollectedActions(
        onOpenDetail = session::openCollectedDetail,
        onCloseDetail = session::closeCollectedDetail,
        onLoadMore = session::loadMoreCollected,
        onLoadMoreDetail = session::loadMoreCollectedDetail,
        onRetry = session::retryCollected,
        onUncollect = session::uncollectCollected,
    ),
)

@Composable
private fun LibraryFavoriteEditorHost(session: LibrarySession, state: LibrarySessionState) {
    val favoritesView = state.favoritesView
    val busy = state.folderBusy
    FavoriteFolderEditorSheet(
        show = favoritesView.editorTarget != null,
        target = favoritesView.editorTarget,
        session = favoritesView.editorSession,
        busy = busy,
        onDismiss = session::dismissEditor,
        onCreate = { title, intro, isPublic -> session.createFolder(title, isPublic, intro) },
        onEdit = { folder, title, intro, isPublic -> session.editFolder(folder.id, title, isPublic, intro) },
        onRequestDelete = { folder -> session.requestDeleteFolder(folder.id) },
    )
    val deletingFolder = state.confirmDeleteFolder
    FavoriteFolderDeleteDialog(
        show = deletingFolder != null,
        folder = deletingFolder,
        busy = busy,
        onDismiss = session::clearDeleteRequest,
        onConfirm = session::confirmDeleteFolder,
    )
}

/** 视频卡片的保存封面 / 删除 / 移动复制菜单项；首页/空间/媒体库共用同一套形变菜单。 */
@Composable
private fun rememberLibraryCardMorphMenu(
    allowTransfer: Boolean,
    readOnlyCollection: Boolean,
    context: android.content.Context,
    scope: CoroutineScope,
    session: LibrarySession,
) = rememberVideoCardMorphMenuHandler { video ->
    buildList {
        add(TeakMorphMenuItem("保存封面", enabled = video.cover.isNotBlank()) {
            saveVideoCover(context, scope, video.cover)
        })
        if (!readOnlyCollection) {
            add(TeakMorphMenuItem("删除", danger = true) {
                session.sheetAction("delete", video)
            })
        }
        if (allowTransfer) {
            if (!readOnlyCollection) {
                add(TeakMorphMenuItem("移动到收藏夹") {
                    session.sheetAction("move", video)
                })
            }
            add(TeakMorphMenuItem("复制到收藏夹") {
                session.sheetAction("copy", video)
            })
        }
    }
}

internal fun libraryModeContent(
    interaction: LibraryInteractionStateHolder,
    data: LibraryUiState,
    ui: LibraryInteractionState,
    mode: Int,
    favoriteTab: FavoriteViewTab = FavoriteViewTab.Videos,
    detailFolderId: Long? = null,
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
    session: LibrarySession,
    state: LibrarySessionState,
    title: String,
    windowAlpha: Float,
    maskAlpha: Float,
    contentAlpha: Float,
    rise: Float,
) {
    val data = state.data
    val ui = state.interaction
    val mode = state.mode
    val interaction = session.interactionHolder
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
        content = LibrarySearchContent(
            title = title,
            history = ui.searchHistory,
            results = results,
            loading = data.loading[mode] == true,
            error = data.errors[mode],
            historyEntries = historyEntries,
        ),
        state = state.search,
        actions = LibrarySearchActions(
            onDraftChange = session::changeSearchDraft,
            onSubmit = session::submitSearch,
            onChooseHistory = session::chooseSearchHistory,
            onClearInput = session::clearSearchInput,
            onClearHistory = session::clearSearchHistory,
            onBack = session::closeSearch,
            onOpenVideo = session::openSearchVideo,
        ),
        windowAlpha = windowAlpha,
        maskAlpha = maskAlpha,
        contentAlpha = contentAlpha,
        rise = rise,
    )
}

@Composable
internal fun LibraryTransferSheet(
    session: LibrarySession,
    data: LibraryUiState,
    ui: LibraryInteractionState,
    collected: CollectedFavoritesUiState,
) {
    val folders = data.favorites.folders
    val folderIndex = data.favorites.index
    val activeTransfer = ui.transferMode
    val copyFromCollected = activeTransfer == 2 && collected.detail.activeItem != null
    val sourceId = if (copyFromCollected) null else folders.getOrNull(folderIndex)?.id
    val targets: List<FavoriteFolder> = remember(folders, sourceId) {
        if (sourceId == null) folders else folders.filter { it.id != sourceId }
    }
    val folderOptions = remember(targets) {
        targets.map { folder -> FavoriteFolderOption(folder.id, folder.title, folder.count) }
    }
    FavoriteFolderSheet(
        show = activeTransfer != null,
        state = FavoriteFolderSheetUiState(
            title = if (activeTransfer == 1) "移动到收藏夹" else "复制到收藏夹",
            description = "点按收藏夹即可${if (activeTransfer == 1) "移动" else "复制"} · 已选择 ${ui.selected.size} 个视频",
            folders = folderOptions,
            singleChoice = true,
            creatingFolder = data.favorites.creatingFolder,
            createdFolderId = data.favorites.createdFolderId,
            emptyMessage = "没有其他可用的收藏夹",
        ),
        onDismiss = session::dismissTransfer,
        onSelect = { id -> targets.firstOrNull { it.id == id }?.let { session.transfer(activeTransfer ?: 2, it) } },
        onCreateFolder = { title, isPublic ->
            session.createFolder(title, isPublic, transferAfterKind = activeTransfer ?: 2)
        },
    )
}

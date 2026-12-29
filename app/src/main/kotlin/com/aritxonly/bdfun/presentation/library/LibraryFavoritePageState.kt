package com.aritxonly.bdfun.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.aritxonly.bdfun.core.domain.resolveDefaultFavoriteFolderIndex
import com.aritxonly.bdfun.core.model.library.FavoriteFolder
import com.aritxonly.bdfun.feature.library.application.LibraryUiState
import com.aritxonly.bdfun.feature.library.presentation.FavoriteFolderDeleteDialog
import com.aritxonly.bdfun.feature.library.presentation.FavoriteFolderEditorSheet
import kotlinx.coroutines.launch

/**
 * 收藏页（mode == 0）的二级视图状态：主层「视频 / 收藏夹」、收藏夹详情与编辑/删除入口。
 * 状态集中在这里，返回键、顶栏按钮和页面内按钮共用同一份迁移规则。
 */
@Stable
internal class FavoritePageState(
    private val runtime: LibraryRuntime,
    initialTab: FavoriteViewTab = FavoriteViewTab.Videos,
    initialDetailFolderId: Long? = null,
) {
    var tab by mutableStateOf(initialTab)
        private set
    var detailFolderId by mutableStateOf(initialDetailFolderId)
        private set
    var editorTarget by mutableStateOf<FavoriteEditorTarget?>(null)
        private set
    var editorSession by mutableIntStateOf(0)
        private set
    var confirmDeleteFolderId by mutableStateOf<Long?>(null)
        private set
    /** 宿主顶栏状态：切换标签或详情时同步更新，避免等 SideEffect 滞后一帧。 */
    var chromeHost: LibrarySearchOverlayHost? = null
    private val busy get() = runtime.data.state.value.favorites.let { it.creatingFolder || it.folderMutating }

    private fun syncTopBarNow(detailTitle: String? = null) {
        val host = chromeHost ?: return
        if (runtime.currentMode != 0) return
        host.titleOverride = detailTitle
        host.topBarMode = when {
            detailTitle != null -> LibraryTopBarMode.FolderDetail
            tab == FavoriteViewTab.Folders -> LibraryTopBarMode.FoldersOverview
            else -> LibraryTopBarMode.Standard
        }
    }

    /** 点标签或左右滑：退出批量管理并回到主层；切回「视频」时始终展示默认收藏夹。 */
    fun selectTab(next: FavoriteViewTab) {
        val interaction = runtime.interaction
        if (interaction.state.value.batchMode) interaction.pageChanged()
        if (next != FavoriteViewTab.Subscriptions) runtime.collected.closeDetail()
        tab = next
        detailFolderId = null
        syncTopBarNow(null)
        when (next) {
            FavoriteViewTab.Videos -> {
                val favorites = runtime.data.state.value.favorites
                val defaultIndex = resolveDefaultFavoriteFolderIndex(favorites.folders)
                if (defaultIndex >= 0 && favorites.index != defaultIndex) runtime.selectFolder(defaultIndex)
            }
            FavoriteViewTab.Subscriptions -> {
                runtime.scope.launch { runtime.collected.loadIfNeeded() }
            }
            FavoriteViewTab.Folders -> Unit
        }
    }

    /** 进入收藏夹详情：加载该夹的视频（若还不是当前加载的夹）。 */
    fun openFolderDetail(folder: FavoriteFolder) {
        val favorites = runtime.data.state.value.favorites
        val targetIndex = favorites.folders.indexOfFirst { it.id == folder.id }
        if (targetIndex < 0) return
        detailFolderId = folder.id
        syncTopBarNow(folder.title)
        if (favorites.index != targetIndex) runtime.selectFolder(targetIndex)
    }

    fun openEditor(target: FavoriteEditorTarget) {
        editorSession++
        editorTarget = target
    }

    fun dismissEditor() {
        if (!busy) editorTarget = null
    }

    fun requestDelete(folderId: Long) { confirmDeleteFolderId = folderId }

    fun clearDeleteRequest() {
        if (!busy) confirmDeleteFolderId = null
    }

    /**
     * 顶栏返回与系统返回键共用的拦截顺序：
     * 删除确认 -> 编辑表单 -> 搜索/批量/移动复制 -> 收藏夹详情；都没命中才退出页面。
     */
    fun back(): Boolean = when {
        confirmDeleteFolderId != null -> { if (!busy) confirmDeleteFolderId = null; true }
        editorTarget != null -> { if (!busy) editorTarget = null; true }
        !runtime.interaction.back() -> true
        runtime.collected.state.value.detail.activeItem != null -> {
            runtime.collected.closeDetail(); syncTopBarNow(null); true
        }
        detailFolderId != null -> { detailFolderId = null; syncTopBarNow(null); true }
        else -> false
    }

    /** 收藏夹列表刷新后清掉已失效的详情/编辑目标；重建恢复详情态时若当前夹不匹配则补拉该夹视频。 */
    fun syncWithFolders() {
        val favorites = runtime.data.state.value.favorites
        val folders = favorites.folders
        if (!favorites.ready && folders.isEmpty()) return
        val detailId = detailFolderId
        if (detailId != null) {
            val targetIndex = folders.indexOfFirst { it.id == detailId }
            if (targetIndex < 0) {
                detailFolderId = null
            } else if (favorites.index != targetIndex) {
                runtime.selectFolder(targetIndex)
            }
        }
        val editing = editorTarget as? FavoriteEditorTarget.Edit
        if (editing != null && folders.none { it.id == editing.folder.id }) editorTarget = null
    }

    fun onFolderDeleted(folderId: Long) {
        if (detailFolderId == folderId) detailFolderId = null
        if ((editorTarget as? FavoriteEditorTarget.Edit)?.folder?.id == folderId) editorTarget = null
        if (confirmDeleteFolderId == folderId) confirmDeleteFolderId = null
    }
}

/** 只持久化视图标签与详情收藏夹 id；编辑弹层属于瞬时状态，不跨进程恢复。 */
internal fun favoritePageStateSaver(runtime: LibraryRuntime) =
    Saver<FavoritePageState, List<Any>>(
        save = { listOf(it.tab.name, it.detailFolderId ?: -1L) },
        restore = { saved ->
            val tab = runCatching { FavoriteViewTab.valueOf(saved[0] as String) }
                .getOrDefault(FavoriteViewTab.Videos)
            val detail = (saved[1] as? Long)?.takeIf { it >= 0L }
            FavoritePageState(runtime, tab, detail)
        },
    )

@Composable
internal fun rememberFavoritePageState(runtime: LibraryRuntime): FavoritePageState =
    rememberSaveable(runtime, saver = favoritePageStateSaver(runtime)) { FavoritePageState(runtime) }

internal fun libraryFavoriteActions(
    runtime: LibraryRuntime,
    state: FavoritePageState,
): LibraryFavoriteActions = LibraryFavoriteActions(
    onSelectTab = state::selectTab,
    onOpenFolderDetail = state::openFolderDetail,
    onLoadFolderPreview = runtime::loadFolderPreview,
    onOpenPreviewVideo = { folder, previews, video ->
        runtime.dependencies.playbackQueue.set(
            previews, video.bvid, folder.title, libraryAutoContinue(runtime.context, 0),
            "收藏夹", com.aritxonly.bdfun.core.domain.PlaybackQueueOrigin.Favorites,
            com.aritxonly.bdfun.core.domain.PlaybackQueueLaunchMode.Default,
        )
        runtime.dependencies.localCollection.set(video.bvid, previews, folder.title)
        runtime.completeFavoritePlaylist(video.bvid, folder.title, folder.id)
        runtime.navigation.onOpenVideo(video)
    },
    onOpenCreateFolder = { state.openEditor(FavoriteEditorTarget.Create) },
    onOpenEditFolder = { folder -> state.openEditor(FavoriteEditorTarget.Edit(folder)) },
    onRequestDeleteFolder = { folder -> if (!folder.isDefault) state.requestDelete(folder.id) },
    collected = LibraryCollectedActions(
        onOpenDetail = { item -> runtime.scope.launch { runtime.collected.openDetail(item) } },
        onCloseDetail = { runtime.collected.closeDetail() },
        onLoadMore = { runtime.scope.launch { runtime.collected.loadMore() } },
        onLoadMoreDetail = { runtime.scope.launch { runtime.collected.loadMoreDetail() } },
        onRetry = { runtime.scope.launch { runtime.collected.refresh() } },
        onUncollect = { item ->
            runtime.scope.launch {
                runtime.collected.uncollect(item)?.let { runtime.context.showToast(it) }
                    ?: runtime.context.showToast("已取消订阅")
            }
        },
    ),
)

/** 把收藏页的视图/详情状态投影给页面外壳，驱动标题、顶栏按钮与返回行为。 */
@Composable
internal fun SyncFavoriteChrome(
    host: LibrarySearchOverlayHost?,
    runtime: LibraryRuntime,
    detailFolder: FavoriteFolder?,
    state: FavoritePageState,
) {
    // 在组合期读取标签，SideEffect 只负责写宿主：否则标签变化不会让本函数重组，顶栏投影会停在旧值。
    val tab = state.tab
    state.chromeHost = host
    androidx.compose.runtime.DisposableEffect(state, host) {
        onDispose { if (state.chromeHost === host) state.chromeHost = null }
    }
    SideEffect {
        host ?: return@SideEffect
        if (runtime.currentMode != 0) {
            host.resetFavoritesChrome()
            return@SideEffect
        }
        host.titleOverride = detailFolder?.title
        host.topBarMode = when {
            detailFolder != null -> LibraryTopBarMode.FolderDetail
            tab == FavoriteViewTab.Folders -> LibraryTopBarMode.FoldersOverview
            else -> LibraryTopBarMode.Standard
        }
        host.detailCanDelete = detailFolder?.let { !it.isDefault } == true
        host.onNavigateBack = { state.back() }
        host.onCreateFolder = { state.openEditor(FavoriteEditorTarget.Create) }
        host.onEditDetailFolder = { detailFolder?.let { state.openEditor(FavoriteEditorTarget.Edit(it)) } }
        host.onDeleteDetailFolder = {
            detailFolder?.let { folder -> if (!folder.isDefault) state.requestDelete(folder.id) }
        }
    }
}

/** 收藏页的新建/编辑收藏夹表单与删除确认宿主：只包一层运行时协程接线。 */
@Composable
internal fun LibraryFavoriteEditorHost(runtime: LibraryRuntime, data: LibraryUiState, state: FavoritePageState) {
    val favorites = data.favorites
    val busy = favorites.creatingFolder || favorites.folderMutating
    FavoriteFolderEditorSheet(
        show = state.editorTarget != null,
        target = state.editorTarget,
        session = state.editorSession,
        busy = busy,
        onDismiss = state::dismissEditor,
        onCreate = { title, intro, isPublic ->
            runtime.createFolder(title, isPublic, intro) { state.dismissEditor() }
        },
        onEdit = { folder, title, intro, isPublic ->
            runtime.editFolder(folder.id, title, isPublic, intro) { state.dismissEditor() }
        },
        onDelete = { folder ->
            runtime.deleteFolder(folder.id) {
                state.dismissEditor()
                state.onFolderDeleted(folder.id)
            }
        },
    )
    val deletingFolder = state.confirmDeleteFolderId?.let { id -> favorites.folders.firstOrNull { it.id == id } }
    FavoriteFolderDeleteDialog(
        show = state.confirmDeleteFolderId != null && deletingFolder != null,
        folder = deletingFolder,
        busy = busy,
        onDismiss = state::clearDeleteRequest,
        onConfirm = {
            deletingFolder?.let { folder ->
                runtime.deleteFolder(folder.id) {
                    state.clearDeleteRequest()
                    state.onFolderDeleted(folder.id)
                }
            }
        },
    )
}

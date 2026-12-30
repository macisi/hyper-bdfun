package com.aritxonly.bdfun.feature.library.application

import com.aritxonly.bdfun.core.domain.resolveDefaultFavoriteFolderIndex
import com.aritxonly.bdfun.core.model.library.FavoriteFolder
import com.aritxonly.bdfun.core.model.library.HistoryItem
import com.aritxonly.bdfun.core.model.video.VideoItem
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * 媒体库统一会话模块：将收藏/历史/稍后再看的数据加载、搜索与批量操作、收藏夹二级视图、
 * 编辑与单套删夹确认、顶栏动态投影及返回键优先级收敛到单一纯 Kotlin 接缝。
 */
internal class LibrarySession(
    internal val deps: LibrarySessionDependencies,
    parentScope: CoroutineScope,
    initialMode: Int = 0,
) {
    internal val dataHolder: LibraryStateHolder get() = deps.data
    internal val interactionHolder: LibraryInteractionStateHolder get() = deps.interaction
    internal val collectedHolder: LibraryCollectedStateHolder get() = deps.collected
    internal val searchHolder = LibrarySearchStateHolder()

    internal val sessionScope = CoroutineScope(
        parentScope.coroutineContext + SupervisorJob(parentScope.coroutineContext[Job]),
    )

    internal val mutableMode = MutableStateFlow(initialMode)
    internal val mutableFavoritesView = MutableStateFlow(LibraryFavoritesViewState())
    internal val mutableScrollTopTick = MutableStateFlow(0)
    internal val effectsChannel = MutableSharedFlow<LibrarySessionEffect>(extraBufferCapacity = 32)

    private val mutableState = MutableStateFlow(
        projectSessionState(
            mode = initialMode,
            data = dataHolder.state.value,
            interaction = interactionHolder.state.value,
            collected = collectedHolder.state.value,
            search = searchHolder.state.value,
            favoritesView = mutableFavoritesView.value,
            scrollTopTick = 0,
        ),
    )

    /** 统一只读会话状态。 */
    val state: StateFlow<LibrarySessionState> = mutableState.asStateFlow()

    /** 一次性 UI 副作用事件流（提示、导航、桌面组件快照同步）。 */
    val effects: SharedFlow<LibrarySessionEffect> = effectsChannel.asSharedFlow()

    val currentMode: Int get() = mutableMode.value
    val isActive: Boolean get() = dataHolder.isActive

    private var started = false
    private var lastWatchLater: List<HistoryItem>? = null
    private var lastHistory: List<HistoryItem>? = null
    private val isFolderBusy: Boolean
        get() = dataHolder.state.value.favorites.let { it.creatingFolder || it.folderMutating }

    init {
        observeState()
    }

    /** 启动首屏数据加载（已登录时按 fixedMode 或全部分栏拉取）；同会话幂等。 */
    fun start(loggedIn: Boolean, fixedMode: Int?) {
        if (started || !loggedIn || !isActive) return
        started = true
        when (fixedMode) {
            0 -> sessionScope.launch { dataHolder.loadFavorites() }
            1 -> sessionScope.launch { dataHolder.loadHistory() }
            2 -> sessionScope.launch { loadWatchLaterInternal() }
            else -> {
                sessionScope.launch { dataHolder.loadFavorites() }
                sessionScope.launch { dataHolder.loadHistory() }
                sessionScope.launch { loadWatchLaterInternal() }
            }
        }
    }

    /** 恢复 `rememberSaveable` 保存的收藏页二级标签与详情收藏夹 ID。 */
    fun restoreView(tab: FavoriteViewTab, detailFolderId: Long?) {
        val prev = mutableFavoritesView.value
        if (prev.tab == tab && prev.detailFolderId == detailFolderId) return
        mutableFavoritesView.update { it.copy(tab = tab, detailFolderId = detailFolderId) }
        if (tab == FavoriteViewTab.Subscriptions) {
            sessionScope.launch { collectedHolder.loadIfNeeded() }
        }
        syncWithFolders()
    }

    /** 分栏切换时更新当前模式并重置未提交的批量勾选。 */
    fun onPageChanged(mode: Int) {
        if (mutableMode.value != mode) mutableMode.value = mode
        interactionHolder.pageChanged()
    }

    /** 触发当前可见分栏滚回顶部。 */
    fun requestScrollTop() {
        mutableScrollTopTick.update { it + 1 }
    }

    /** 开关批量管理模式。 */
    fun toggleBatch() = interactionHolder.toggleBatch()

    /** 开关搜索层；收起时同步清空搜索输入草稿。 */
    fun toggleSearch() {
        interactionHolder.toggleSearch()
        if (!interactionHolder.state.value.searching) searchHolder.clearInput()
    }

    /** 关闭搜索层并清空输入草稿。 */
    fun closeSearch() {
        interactionHolder.closeSearch()
        searchHolder.clearInput()
    }

    fun changeSearchDraft(value: String) = searchHolder.changeDraft(value)

    fun submitSearch() {
        searchHolder.submit()?.let(interactionHolder::submitQuery)
    }

    fun chooseSearchHistory(word: String) {
        interactionHolder.submitQuery(searchHolder.chooseHistory(word))
    }

    fun clearSearchInput() = searchHolder.clearInput()

    fun clearSearchHistory() {
        interactionHolder.clearSearchHistory()
        searchHolder.clearHistoryDraft()
    }

    /**
     * 顶栏与系统返回键共用的统一返回顺序：
     * 1. 顶栏形变菜单 -> 2. 删夹确认弹窗 -> 3. 新建/编辑弹窗 ->
     * 4. 移动复制面板 / 搜索层 / 批量管理 -> 5a. 订阅合集详情 -> 5b. 收藏夹详情；均未命中才退页。
     */
    fun onBack(topMenuOpen: Boolean): LibraryBackOutcome {
        if (topMenuOpen) return LibraryBackOutcome.Consumed
        val view = mutableFavoritesView.value
        val folderBusy = isFolderBusy
        if (view.confirmDeleteFolderId != null) {
            if (!folderBusy) mutableFavoritesView.update { it.copy(confirmDeleteFolderId = null) }
            return LibraryBackOutcome.Consumed
        }
        if (view.editorTarget != null) {
            if (!folderBusy) mutableFavoritesView.update { it.copy(editorTarget = null) }
            return LibraryBackOutcome.Consumed
        }
        if (!interactionHolder.back()) {
            if (!interactionHolder.state.value.searching) searchHolder.clearInput()
            return LibraryBackOutcome.Consumed
        }
        if (mutableMode.value == 0) {
            if (collectedHolder.state.value.detail.activeItem != null) {
                collectedHolder.closeDetail()
                return LibraryBackOutcome.Consumed
            }
            if (view.detailFolderId != null) {
                mutableFavoritesView.update { it.copy(detailFolderId = null) }
                return LibraryBackOutcome.Consumed
            }
        }
        return LibraryBackOutcome.ExitPage
    }

    /** 切换收藏页主标签；退出批量模式，切回「视频」时恢复默认收藏夹。 */
    fun selectFavoriteTab(next: FavoriteViewTab) {
        if (interactionHolder.state.value.batchMode) interactionHolder.pageChanged()
        if (next != FavoriteViewTab.Subscriptions) collectedHolder.closeDetail()
        mutableFavoritesView.update { it.copy(tab = next, detailFolderId = null) }
        when (next) {
            FavoriteViewTab.Videos -> {
                val favorites = dataHolder.state.value.favorites
                val defaultIndex = resolveDefaultFavoriteFolderIndex(favorites.folders)
                if (defaultIndex >= 0 && favorites.index != defaultIndex) selectFolder(defaultIndex)
            }
            FavoriteViewTab.Subscriptions -> sessionScope.launch { collectedHolder.loadIfNeeded() }
            FavoriteViewTab.Folders -> Unit
        }
    }

    fun selectFolder(index: Int) {
        interactionHolder.selectFolder()
        sessionScope.launch { dataHolder.loadFolder(index) }
    }

    fun openFolderDetail(folder: FavoriteFolder) {
        val favorites = dataHolder.state.value.favorites
        val targetIndex = favorites.folders.indexOfFirst { it.id == folder.id }
        if (targetIndex < 0) return
        mutableFavoritesView.update { it.copy(detailFolderId = folder.id) }
        if (favorites.index != targetIndex) selectFolder(targetIndex)
    }

    fun loadFolderPreview(folderId: Long) {
        sessionScope.launch { dataHolder.loadFolderPreview(folderId) }
    }

    fun openCreateFolder() = openEditor(FavoriteEditorTarget.Create)

    fun openEditFolder(folder: FavoriteFolder) = openEditor(FavoriteEditorTarget.Edit(folder))

    fun dismissEditor() {
        if (!isFolderBusy) mutableFavoritesView.update { it.copy(editorTarget = null) }
    }

    fun requestDeleteFolder(folderId: Long) {
        val folder = dataHolder.state.value.favorites.folders.firstOrNull { it.id == folderId } ?: return
        if (!folder.isDefault) mutableFavoritesView.update { it.copy(confirmDeleteFolderId = folderId) }
    }

    fun clearDeleteRequest() {
        if (!isFolderBusy) mutableFavoritesView.update { it.copy(confirmDeleteFolderId = null) }
    }

    fun loadMore(mode: Int) {
        when (mode) {
            0 -> sessionScope.launch { dataHolder.loadMoreFolders() }
            1 -> sessionScope.launch { dataHolder.loadMoreHistory() }
            2 -> interactionHolder.showMoreWatchLater(dataHolder.state.value.watchLater.size)
        }
    }

    fun setHistoryCategory(category: HistoryCategory) = interactionHolder.setHistoryCategory(category)

    fun toggleSelected(id: String) = interactionHolder.toggleSelected(id)

    fun dismissTransfer() = interactionHolder.dismissTransfer()

    /** 释放媒体库会话持有的全部子状态与协程任务。 */
    fun close() {
        dataHolder.close()
        interactionHolder.close()
        sessionScope.cancel()
    }

    private fun openEditor(target: FavoriteEditorTarget) {
        mutableFavoritesView.update { it.copy(editorSession = it.editorSession + 1, editorTarget = target) }
    }

    internal suspend fun loadWatchLaterInternal() {
        dataHolder.loadWatchLater()
        interactionHolder.resetWatchLaterCount()
    }

    internal fun syncWithFolders() {
        val favorites = dataHolder.state.value.favorites
        val folders = favorites.folders
        if (!favorites.ready && folders.isEmpty()) return
        val view = mutableFavoritesView.value
        val detailId = view.detailFolderId
        var nextDetail = detailId
        if (detailId != null) {
            val targetIndex = folders.indexOfFirst { it.id == detailId }
            if (targetIndex < 0) nextDetail = null else if (favorites.index != targetIndex) selectFolder(targetIndex)
        }
        val editing = view.editorTarget as? FavoriteEditorTarget.Edit
        val nextEditor = if (editing != null && folders.none { it.id == editing.folder.id }) null else view.editorTarget
        val nextConfirm = view.confirmDeleteFolderId?.takeIf { id -> folders.any { it.id == id && !it.isDefault } }
        if (nextDetail != view.detailFolderId || nextEditor != view.editorTarget || nextConfirm != view.confirmDeleteFolderId) {
            mutableFavoritesView.update {
                it.copy(detailFolderId = nextDetail, editorTarget = nextEditor, confirmDeleteFolderId = nextConfirm)
            }
        }
    }

    private fun observeState() {
        sessionScope.launch {
            val dataAndUi = combine(dataHolder.state, interactionHolder.state, collectedHolder.state, ::Triple)
            val viewAndSearch = combine(mutableMode, mutableFavoritesView, searchHolder.state, mutableScrollTopTick) { m, v, s, t ->
                LibraryUiTuple(m, v, s, t)
            }
            combine(dataAndUi, viewAndSearch) { (data, ui, collected), tuple ->
                projectSessionState(tuple.mode, data, ui, collected, tuple.search, tuple.view, tuple.scrollTopTick)
            }.collect { projected ->
                mutableState.value = projected
                if (projected.mode == 0) syncWithFolders()
                emitSnapshotEffects(projected.data)
            }
        }
    }

    private fun emitSnapshotEffects(data: LibraryUiState) {
        if (data.watchLater.isNotEmpty() && data.watchLater != lastWatchLater) {
            lastWatchLater = data.watchLater
            effectsChannel.tryEmit(LibrarySessionEffect.WatchLaterLoaded(data.watchLater))
        }
        if (data.history.entries.isNotEmpty() && data.history.entries != lastHistory) {
            lastHistory = data.history.entries
            effectsChannel.tryEmit(LibrarySessionEffect.HistoryLoaded(data.history.entries))
        }
    }

    internal fun emitToast(message: String) {
        effectsChannel.tryEmit(LibrarySessionEffect.ShowToast(message))
    }

    internal fun emitEffect(effect: LibrarySessionEffect) {
        effectsChannel.tryEmit(effect)
    }
}

private data class LibraryUiTuple(
    val mode: Int,
    val view: LibraryFavoritesViewState,
    val search: LibrarySearchState,
    val scrollTopTick: Int,
)

private fun projectSessionState(
    mode: Int,
    data: LibraryUiState,
    interaction: LibraryInteractionState,
    collected: CollectedFavoritesUiState,
    search: LibrarySearchState,
    favoritesView: LibraryFavoritesViewState,
    scrollTopTick: Int,
): LibrarySessionState {
    val detailFolder = if (mode == 0) {
        favoritesView.detailFolderId?.let { id -> data.favorites.folders.firstOrNull { it.id == id } }
    } else null
    val topBar = when {
        mode != 0 -> LibraryTopBarProjection()
        detailFolder != null -> LibraryTopBarProjection(
            titleOverride = detailFolder.title,
            mode = LibraryTopBarMode.FolderDetail,
            detailCanDelete = !detailFolder.isDefault,
        )
        favoritesView.tab == FavoriteViewTab.Folders -> LibraryTopBarProjection(mode = LibraryTopBarMode.FoldersOverview)
        else -> LibraryTopBarProjection()
    }
    return LibrarySessionState(
        mode = mode,
        data = data,
        interaction = interaction,
        collected = collected,
        search = search,
        favoritesView = favoritesView,
        topBar = topBar,
        scrollTopTick = scrollTopTick,
    )
}

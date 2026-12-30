package com.aritxonly.bdfun.feature.library.application

import com.aritxonly.bdfun.core.domain.PlaybackQueueLaunchMode
import com.aritxonly.bdfun.core.domain.PlaybackQueueOrigin
import com.aritxonly.bdfun.core.model.library.FavoriteFolder
import com.aritxonly.bdfun.core.model.library.HistoryItem
import com.aritxonly.bdfun.core.model.video.VideoItem

/** 收藏页二级视图：视频 / 收藏夹 / 订阅合集（他人合集与收藏的他人收藏夹）。 */
internal enum class FavoriteViewTab(val label: String) {
    Videos("视频"),
    Folders("收藏夹"),
    Subscriptions("订阅合集"),
}

/** 收藏夹新建或编辑表单目标。 */
internal sealed interface FavoriteEditorTarget {
    data object Create : FavoriteEditorTarget
    data class Edit(val folder: FavoriteFolder) : FavoriteEditorTarget
}

/** 媒体库顶栏投影模式；历史 / 稍后再看固定为 [Standard]。 */
internal enum class LibraryTopBarMode {
    Standard,
    FoldersOverview,
    FolderDetail,
}

/** 媒体库顶栏只读投影状态。 */
internal data class LibraryTopBarProjection(
    val titleOverride: String? = null,
    val mode: LibraryTopBarMode = LibraryTopBarMode.Standard,
    val detailCanDelete: Boolean = false,
)

/** 收藏页二级视图与弹层状态（已收敛单套删夹确认）。 */
internal data class LibraryFavoritesViewState(
    val tab: FavoriteViewTab = FavoriteViewTab.Videos,
    val detailFolderId: Long? = null,
    val editorTarget: FavoriteEditorTarget? = null,
    val editorSession: Int = 0,
    val confirmDeleteFolderId: Long? = null,
)

/** 媒体库统一只读会话快照。 */
internal data class LibrarySessionState(
    val mode: Int = 0,
    val data: LibraryUiState = LibraryUiState(),
    val interaction: LibraryInteractionState = LibraryInteractionState(emptyList()),
    val collected: CollectedFavoritesUiState = CollectedFavoritesUiState(),
    val search: LibrarySearchState = LibrarySearchState(),
    val favoritesView: LibraryFavoritesViewState = LibraryFavoritesViewState(),
    val topBar: LibraryTopBarProjection = LibraryTopBarProjection(),
    val scrollTopTick: Int = 0,
) {
    val detailFolder: FavoriteFolder?
        get() = favoritesView.detailFolderId?.let { id -> data.favorites.folders.firstOrNull { it.id == id } }

    val confirmDeleteFolder: FavoriteFolder?
        get() = favoritesView.confirmDeleteFolderId?.let { id -> data.favorites.folders.firstOrNull { it.id == id } }

    val folderBusy: Boolean
        get() = data.favorites.creatingFolder || data.favorites.folderMutating
}

/** 媒体库返回键处理结果。 */
internal enum class LibraryBackOutcome {
    Consumed,
    ExitPage,
}

/** 媒体库播放队列与本地合集写入端口，隔离核心应用层持有的共享队列实现。 */
internal interface LibraryPlaybackQueuePort {
    fun generation(): Long
    fun set(
        items: List<VideoItem>,
        currentBvid: String,
        title: String,
        autoContinue: Boolean,
        sourceLabel: String,
        origin: PlaybackQueueOrigin,
        launchMode: PlaybackQueueLaunchMode,
    )

    fun replaceItems(generation: Long, items: List<VideoItem>): Boolean
    fun setLoadingMore(generation: Long, loading: Boolean)
    fun setLocalCollection(bvid: String, items: List<VideoItem>, title: String)
    fun clearLocalCollection()
}

/** 媒体库会话向 UI 宿主发出的一次性副作用事件。 */
internal sealed interface LibrarySessionEffect {
    data class ShowToast(val message: String) : LibrarySessionEffect
    data class OpenVideo(val video: VideoItem) : LibrarySessionEffect
    data class OpenLiveRoom(val roomId: Long) : LibrarySessionEffect
    data class OpenExternalWeb(val url: String) : LibrarySessionEffect
    data class WatchLaterLoaded(val items: List<HistoryItem>) : LibrarySessionEffect
    data class HistoryLoaded(val items: List<HistoryItem>) : LibrarySessionEffect
}

/** 媒体库会话跨边界依赖包。 */
internal class LibrarySessionDependencies(
    val data: LibraryStateHolder,
    val interaction: LibraryInteractionStateHolder,
    val collected: LibraryCollectedStateHolder,
    val playbackQueue: LibraryPlaybackQueuePort,
    val autoContinue: (mode: Int) -> Boolean,
)

package com.aritxonly.bdfun.ui

import androidx.compose.runtime.State
import com.aritxonly.bdfun.core.model.library.FavoriteFolder
import com.aritxonly.bdfun.core.model.library.HistoryItem
import com.aritxonly.bdfun.core.model.video.VideoItem
import com.aritxonly.bdfun.feature.library.application.*

internal val MODES = listOf("收藏", "历史", "稍后再看")
internal data class LibraryScreenRequest(val loggedIn: Boolean, val owner: Long?, val fixedMode: Int? = null, val title: String = "收藏", val sessionRevision: Long = 0)
internal class LibraryNavigation(val onNeedLogin: () -> Unit, val onBack: () -> Unit, val onOpenVideo: (VideoItem) -> Unit)
internal class LibraryDependencies(
    val createData: () -> LibraryStateHolder,
    val createInteraction: (kotlinx.coroutines.CoroutineScope, String) -> LibraryInteractionStateHolder,
    val playbackQueue: com.aritxonly.bdfun.core.application.PlaybackQueueStateHolder,
    val localCollection: com.aritxonly.bdfun.core.application.LocalVideoCollectionStateHolder,
    val createCollected: () -> LibraryCollectedStateHolder = {
        LibraryCollectedStateHolder(
            object : com.aritxonly.bdfun.core.domain.LibraryRepository {
                override suspend fun folders() = com.aritxonly.bdfun.core.common.Outcome.Success(emptyList<FavoriteFolder>())
                override suspend fun videos(folderId: Long, page: Int) =
                    com.aritxonly.bdfun.core.common.Outcome.Success(emptyList<VideoItem>() to false)
                override suspend fun history(max: Long, viewAt: Long, business: String) =
                    com.aritxonly.bdfun.core.common.Outcome.Success(com.aritxonly.bdfun.core.model.library.HistoryPage(emptyList(), 0, 0, "", false))
                override suspend fun enrich(items: List<HistoryItem>) = com.aritxonly.bdfun.core.common.Outcome.Success(items)
                override suspend fun watchLater() = com.aritxonly.bdfun.core.common.Outcome.Success(emptyList<HistoryItem>())
                override suspend fun removeFavorite(aid: Long, folderId: Long) = com.aritxonly.bdfun.core.common.Outcome.Success(false)
                override suspend fun addFavorite(aid: Long, folderId: Long) = com.aritxonly.bdfun.core.common.Outcome.Success(false)
                override suspend fun deleteHistory(aid: Long) = com.aritxonly.bdfun.core.common.Outcome.Success(false)
                override suspend fun deleteWatchLater(aid: Long) = com.aritxonly.bdfun.core.common.Outcome.Success(false)
            },
            { false },
        )
    },
)

/** 收藏页二级视图：视频 / 收藏夹 / 订阅合集（他人合集与收藏的他人收藏夹）。 */
internal enum class FavoriteViewTab(val label: String) {
    Videos("视频"),
    Folders("收藏夹"),
    Subscriptions("订阅合集"),
}

internal sealed interface FavoriteEditorTarget {
    data object Create : FavoriteEditorTarget
    data class Edit(val folder: FavoriteFolder) : FavoriteEditorTarget
}

/** 收藏页专用交互回调，打包为单对象避免 LibraryModeActions 突破 12 参数限制。 */
internal class LibraryFavoriteActions(
    val onSelectTab: (FavoriteViewTab) -> Unit = {},
    val onOpenFolderDetail: (FavoriteFolder) -> Unit = {},
    val onLoadFolderPreview: (Long) -> Unit = {},
    val onOpenPreviewVideo: (FavoriteFolder, List<VideoItem>, VideoItem) -> Unit = { _, _, _ -> },
    val onOpenCreateFolder: () -> Unit = {},
    val onOpenEditFolder: (FavoriteFolder) -> Unit = {},
    val onRequestDeleteFolder: (FavoriteFolder) -> Unit = {},
    val collected: LibraryCollectedActions = LibraryCollectedActions(),
)

/** 收藏页内容：视图/详情/预览打包，避免 LibraryModeContent 突破 12 参数限制。 */
internal data class FavoriteContentState(
    val folders: List<FavoriteFolder> = emptyList(),
    val foldersReady: Boolean = false,
    val folderIndex: Int = 0,
    val folderVideos: List<VideoItem> = emptyList(),
    val favoriteTab: FavoriteViewTab = FavoriteViewTab.Videos,
    val detailFolderId: Long? = null,
    val folderPreviews: Map<Long, List<VideoItem>> = emptyMap(),
    val previewLoadingIds: Set<Long> = emptySet(),
    val previewFailedIds: Set<Long> = emptySet(),
    val collected: CollectedFavoritesUiState = CollectedFavoritesUiState(),
)

internal data class LibraryModeContent(
    val favorite: FavoriteContentState = FavoriteContentState(),
    val historyEntries: List<HistoryItem>, val watchLaterEntries: List<HistoryItem>,
    val loading: Boolean, val error: String?, val batchMode: Boolean, val selected: Set<String>, val canLoadMore: Boolean,
    /** 稍后再看的完整列表：进视频时整页加入播放队列，连播不会只覆盖当前已加载的前 20 条。 */
    val allWatchLater: List<VideoItem> = emptyList(),
) {
    val folders: List<FavoriteFolder> get() = favorite.folders
    val foldersReady: Boolean get() = favorite.foldersReady
    val folderIndex: Int get() = favorite.folderIndex
    val folderVideos: List<VideoItem> get() = favorite.folderVideos
    val favoriteTab: FavoriteViewTab get() = favorite.favoriteTab
    val detailFolderId: Long? get() = favorite.detailFolderId
    val folderPreviews: Map<Long, List<VideoItem>> get() = favorite.folderPreviews
    val previewLoadingIds: Set<Long> get() = favorite.previewLoadingIds
    val previewFailedIds: Set<Long> get() = favorite.previewFailedIds
}

/** 用户手动删除的 key 与序号：只用来触发删除粒子，换页/刷新时不带。 */
internal data class LibraryRemoval(val seq: Int, val keys: Set<String>)
internal data class LibraryModeLayout(
    val mode: Int, val title: String, val showModeTabs: Boolean, val isActive: Boolean,
    val modeProgress: State<Float>, val scrollTopTick: Int,
    val removal: LibraryRemoval? = null,
)
internal class LibraryModeActions(
    val owner: Any, val onSelectMode: (Int) -> Unit, val onToggleSelected: (String) -> Unit,
    val onFolderSelect: (Int) -> Unit, val onOpenVideo: (VideoItem) -> Unit, val onLoadMore: () -> Unit,
    val onPrepareQueue: (List<VideoItem>, String, String) -> Unit,
    /** 稍后再看等入口：整页作为本地合集。 */
    val onPrepareCollection: (List<VideoItem>, String, String) -> Unit,
    /** 长按视频：弹出和首页同款的锚定下拉菜单（选项取批量管理的功能）。 */
    val onLongPressVideo: (VideoItem) -> Unit = {},
    /** 省略号与长按共用同一菜单；坐标用于锚定。 */
    val onVideoMenu: (VideoItem, androidx.compose.ui.geometry.Rect) -> Unit = { _, _ -> },
    val onHistoryCategory: (HistoryCategory) -> Unit = {},
    /** 收藏页专用交互（视图切换、详情、预览、编辑/删除），打包避免参数超限。 */
    val favorite: LibraryFavoriteActions = LibraryFavoriteActions(),
)

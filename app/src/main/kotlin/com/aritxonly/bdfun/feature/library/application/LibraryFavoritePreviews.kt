package com.aritxonly.bdfun.feature.library.application

import com.aritxonly.bdfun.core.common.Outcome
import com.aritxonly.bdfun.core.model.library.FavoriteFolder
import com.aritxonly.bdfun.core.model.video.VideoItem
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.withPermit

/** 把已加载的收藏夹视频前 3 条同步进预览缓存；空夹不保留缓存。 */
internal fun FavoriteUiState.withLoadedFolderPreview(folderId: Long, videos: List<VideoItem>): FavoriteUiState {
    val top = videos.take(3)
    return copy(preview = preview.copy(
        folderPreviews = if (top.isEmpty()) folderPreviews - folderId else folderPreviews + (folderId to top),
        previewFailedIds = previewFailedIds - folderId,
    ))
}

/** 收藏夹列表刷新后裁掉已不存在或已变空的预览缓存，避免旧封面残留。 */
internal fun FavoriteUiState.withPrunedFolderPreviews(folders: List<FavoriteFolder>): FavoriteUiState {
    val alive = folders.filter { it.count > 0 }.mapTo(HashSet()) { it.id }
    return copy(preview = preview.copy(
        folderPreviews = folderPreviews.filterKeys { it in alive },
        previewFailedIds = previewFailedIds.filterTo(mutableSetOf()) { it in alive },
    ))
}

/** 目标夹被写入后让预览失效，下次曝光时重新拉取最新 3 条。 */
internal fun FavoriteUiState.withInvalidatedFolderPreview(folderId: Long): FavoriteUiState = copy(preview = preview.copy(
    folderPreviews = folderPreviews - folderId,
    previewFailedIds = previewFailedIds - folderId,
))
/** 删除收藏夹后清掉它的预览缓存与加载标记。 */
internal fun FavoriteUiState.withRemovedFolderPreview(folderId: Long): FavoriteUiState = copy(preview = preview.copy(
    folderPreviews = folderPreviews - folderId,
    previewLoadingIds = previewLoadingIds - folderId,
    previewFailedIds = previewFailedIds - folderId,
))

/**
 * 收藏夹卡片进入视口时按需拉取前 3 条视频预览：
 * - 空夹（count <= 0）、已缓存、正在加载或已失败过的夹直接跳过；
 * - 全页共享 Semaphore(3) 限制并发，避免大量收藏夹同时进屏触发限流。
 */
internal suspend fun LibraryStateHolder.loadFolderPreview(folderId: Long) {
    if (!isActive) return
    val snap = mutable.value.favorites
    val folder = snap.folders.firstOrNull { it.id == folderId } ?: return
    if (folder.count <= 0) return
    if (folderId in snap.folderPreviews || folderId in snap.previewLoadingIds || folderId in snap.previewFailedIds) return

    var claimed = false
    mutable.update { state ->
        val fav = state.favorites
        if (!isActive || folderId in fav.folderPreviews || folderId in fav.previewLoadingIds || folderId in fav.previewFailedIds) {
            state
        } else {
            claimed = true
            state.copy(favorites = fav.copy(preview = fav.preview.copy(previewLoadingIds = fav.previewLoadingIds + folderId)))
        }
    }
    if (!claimed) return

    try {
        val result = previewLimiter.withPermit {
            request { repository.videos(folderId, 1) }
        }
        when (result) {
            is Outcome.Success -> {
                val top3 = result.value.first.take(3)
                mutable.update { state ->
                    if (!isActive) state else state.copy(favorites = state.favorites.copy(preview =
                        state.favorites.preview.copy(
                            folderPreviews = state.favorites.folderPreviews + (folderId to top3),
                            previewFailedIds = state.favorites.previewFailedIds - folderId,
                        ),
                    ))
                }
            }
            is Outcome.Failure -> {
                mutable.update { state ->
                    if (!isActive) state else state.copy(favorites = state.favorites.copy(preview =
                        state.favorites.preview.copy(previewFailedIds = state.favorites.previewFailedIds + folderId),
                    ))
                }
            }
        }
    } finally {
        // 取消后也要清掉加载标记，否则该收藏夹本次会话再也拉不到预览。
        mutable.update { state ->
            state.copy(favorites = state.favorites.copy(preview =
                state.favorites.preview.copy(previewLoadingIds = state.favorites.previewLoadingIds - folderId),
            ))
        }
    }
}

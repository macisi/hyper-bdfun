package com.aritxonly.bdfun.feature.library.application

import com.aritxonly.bdfun.core.common.Outcome
import com.aritxonly.bdfun.core.common.messageOr
import com.aritxonly.bdfun.core.domain.PlaybackCollectionSource
import com.aritxonly.bdfun.core.domain.PlaybackQueueLaunchMode
import com.aritxonly.bdfun.core.domain.PlaybackQueueOrigin
import com.aritxonly.bdfun.core.domain.supportsAutoContinue
import com.aritxonly.bdfun.core.model.library.CollectedFavoriteItem
import com.aritxonly.bdfun.core.model.library.FavoriteFolder
import com.aritxonly.bdfun.core.model.video.VideoItem
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** 新建收藏夹；若 [transferAfterKind] 非空且面板仍停留在该模式，则顺手把选中视频转入新夹。 */
internal fun LibrarySession.createFolder(
    title: String,
    isPublic: Boolean,
    intro: String = "",
    transferAfterKind: Int? = null,
) {
    sessionScope.launch {
        when (val result = dataHolder.createFolder(title, isPublic, intro)) {
            is Outcome.Success -> {
                emitToast("已创建「${result.value.title}」")
                mutableFavoritesView.update { view ->
                    if (view.editorTarget === FavoriteEditorTarget.Create) view.copy(editorTarget = null) else view
                }
                if (transferAfterKind != null && interactionHolder.state.value.transferMode == transferAfterKind) {
                    transfer(transferAfterKind, result.value)
                }
            }
            is Outcome.Failure -> emitToast(result.error.messageOr("新建收藏夹失败"))
        }
    }
}

/** 保存收藏夹编辑；成功后收起编辑表单，失败保留用户输入便于重试。 */
internal fun LibrarySession.editFolder(
    folderId: Long,
    title: String,
    isPublic: Boolean,
    intro: String? = null,
) {
    sessionScope.launch {
        when (val result = dataHolder.editFolder(folderId, title, isPublic, intro)) {
            is Outcome.Success -> {
                emitToast("已保存收藏夹")
                mutableFavoritesView.update { it.copy(editorTarget = null) }
            }
            is Outcome.Failure -> emitToast(result.error.messageOr("保存收藏夹失败"))
        }
    }
}

/** 执行确认删夹并同步清理详情、编辑表单与删除确认状态。 */
internal fun LibrarySession.confirmDeleteFolder() {
    val folderId = mutableFavoritesView.value.confirmDeleteFolderId ?: return
    sessionScope.launch {
        when (val result = dataHolder.deleteFolder(folderId)) {
            is Outcome.Success -> {
                emitToast("已删除收藏夹")
                mutableFavoritesView.update { view ->
                    view.copy(
                        detailFolderId = if (view.detailFolderId == folderId) null else view.detailFolderId,
                        editorTarget = if ((view.editorTarget as? FavoriteEditorTarget.Edit)?.folder?.id == folderId) null else view.editorTarget,
                        confirmDeleteFolderId = if (view.confirmDeleteFolderId == folderId) null else view.confirmDeleteFolderId,
                    )
                }
            }
            is Outcome.Failure -> emitToast(result.error.messageOr("删除收藏夹失败"))
        }
    }
}

/** 批量管理栏操作：全选 / 删除 / 移动 / 复制 / 取消；部分删除失败时恢复未删项勾选。 */
internal fun LibrarySession.batchAction(key: String) {
    val mode = currentMode
    if (key == "all") {
        interactionHolder.batchAction("all", mode, dataHolder.state.value)
        return
    }
    val selected = interactionHolder.batchAction(key, mode, dataHolder.state.value) ?: return
    val folderId = dataHolder.state.value.favorites.let { it.folders.getOrNull(it.index)?.id }
    sessionScope.launch {
        val message = dataHolder.deleteSelected(selected.mode, selected.ids)
        message?.let(::emitToast)
        val snapshot = dataHolder.state.value
        val sameFolder = selected.mode != 0 ||
            snapshot.favorites.folders.getOrNull(snapshot.favorites.index)?.id == folderId
        if (message != null && currentMode == selected.mode && sameFolder) {
            val remaining = when (selected.mode) {
                0 -> snapshot.favorites.videos.map { it.bvid }
                1 -> snapshot.history.entries.map { it.bvid }
                else -> snapshot.watchLater.map { it.bvid }
            }.toSet()
            interactionHolder.restoreFailedSelection(selected.ids intersect remaining)
        }
        dataHolder.refreshFolderCounts()
    }
}

/** 卡片菜单单项快捷动作：只勾选该视频并复用批量删除 / 移动 / 复制。 */
internal fun LibrarySession.sheetAction(kind: String, video: VideoItem) {
    interactionHolder.selectOnly(video.bvid)
    batchAction(kind)
}

/** 执行移动或复制到目标收藏夹（支持从订阅合集详情复制），并在结束后刷新收藏夹数量。 */
internal fun LibrarySession.transfer(kind: Int, target: FavoriteFolder) {
    val selected = interactionHolder.beginTransfer(kind) ?: return
    val collectedDetail = collectedHolder.state.value.detail
    val externalVideos = if (!selected.moving && collectedDetail.activeItem != null) {
        collectedDetail.videos
    } else {
        emptyList()
    }
    sessionScope.launch {
        dataHolder.transferSelected(selected.moving, target, selected.ids, externalVideos)?.let(::emitToast)
        dataHolder.refreshFolderCounts()
    }
}

/** 打开视频或非视频历史条目（直播间 / 外部网页 / 不支持提示）。 */
internal fun LibrarySession.openVideo(mode: Int, video: VideoItem) {
    if (mode == 1) {
        val nonVideo = findNonVideoHistory(video)
        if (nonVideo != null) {
            emitNonVideoHistoryEffect(nonVideo)
            return
        }
    }
    emitEffect(LibrarySessionEffect.OpenVideo(video))
}

/** 为普通单条或历史列表准备播放队列（清掉本地合集上下文）。 */
internal fun LibrarySession.prepareQueue(mode: Int, items: List<VideoItem>, bvid: String, title: String) {
    val (origin, launchMode, sourceLabel) = libraryQueueSpec(mode)
    deps.playbackQueue.clearLocalCollection()
    val autoContinue = if (libraryPlaybackSource(mode).supportsAutoContinue()) deps.autoContinue(mode) else false
    deps.playbackQueue.set(items, bvid, title, autoContinue, sourceLabel, origin, launchMode)
}

/** 为收藏夹或稍后再看整页合集准备播放队列，并触发收藏夹剩余分页的后台补全。 */
internal fun LibrarySession.prepareCollection(mode: Int, items: List<VideoItem>, bvid: String, title: String) {
    val (origin, sourceLabel) = if (mode == 0) {
        PlaybackQueueOrigin.Favorites to "收藏夹"
    } else {
        PlaybackQueueOrigin.WatchLater to "稍后再看"
    }
    deps.playbackQueue.set(
        items, bvid, title, deps.autoContinue(mode), sourceLabel, origin, PlaybackQueueLaunchMode.Default,
    )
    deps.playbackQueue.setLocalCollection(bvid, items, title)
    if (mode == 0) {
        val folderId = dataHolder.state.value.favorites.let { it.folders.getOrNull(it.index)?.id }
        completeFavoritePlaylist(bvid, title, folderId)
    }
}

/** 收藏夹总览点击预览视频：按前 3 条先建队列与合集再后台补全并打开视频。 */
internal fun LibrarySession.openPreviewVideo(folder: FavoriteFolder, previews: List<VideoItem>, video: VideoItem) {
    deps.playbackQueue.set(
        previews, video.bvid, folder.title, deps.autoContinue(0), "收藏夹",
        PlaybackQueueOrigin.Favorites, PlaybackQueueLaunchMode.Default,
    )
    deps.playbackQueue.setLocalCollection(video.bvid, previews, folder.title)
    completeFavoritePlaylist(video.bvid, folder.title, folder.id)
    emitEffect(LibrarySessionEffect.OpenVideo(video))
}

/** 搜索结果点击条目：统一先走非视频历史识别，否则准备队列/合集后打开视频。 */
internal fun LibrarySession.openSearchVideo(video: VideoItem) {
    val mode = currentMode
    if (mode == 1) {
        val nonVideo = findNonVideoHistory(video)
        if (nonVideo != null) {
            emitNonVideoHistoryEffect(nonVideo)
            return
        }
    }
    val data = dataHolder.state.value
    val folderTitle = when (mode) {
        0 -> data.favorites.folders.getOrNull(data.favorites.index)?.title ?: "收藏"
        2 -> "稍后再看"
        else -> ""
    }
    val queue = when (mode) {
        0 -> data.favorites.videos
        2 -> data.watchLater.map { it.toVideoItem() }
        else -> interactionHolder.visibleEntries(data.history.entries)
            .filter { it.isVideoPlayable }
            .map { it.toVideoItem() }
    }
    val (origin, launchMode, sourceLabel) = libraryQueueSpec(mode)
    val autoContinue = if (libraryPlaybackSource(mode).supportsAutoContinue()) deps.autoContinue(mode) else false
    deps.playbackQueue.set(queue, video.bvid, folderTitle, autoContinue, sourceLabel, origin, launchMode)
    if (folderTitle.isNotEmpty()) deps.playbackQueue.setLocalCollection(video.bvid, queue, folderTitle)
    else deps.playbackQueue.clearLocalCollection()
    if (mode == 0) {
        completeFavoritePlaylist(video.bvid, folderTitle, data.favorites.folders.getOrNull(data.favorites.index)?.id)
    }
    emitEffect(LibrarySessionEffect.OpenVideo(video))
}

private fun LibrarySession.findNonVideoHistory(video: VideoItem) =
    dataHolder.state.value.history.entries.firstOrNull {
        it.bvid == video.bvid && it.cid == video.cid && !it.isVideoPlayable
    }

private fun LibrarySession.emitNonVideoHistoryEffect(entry: com.aritxonly.bdfun.core.model.library.HistoryItem) {
    when {
        entry.business.equals("live", ignoreCase = true) && entry.aid > 0L ->
            emitEffect(LibrarySessionEffect.OpenLiveRoom(entry.aid))
        else -> {
            val url = entry.externalWebUrl()
            if (url != null) emitEffect(LibrarySessionEffect.OpenExternalWeb(url))
            else emitToast("暂不支持打开该类型记录")
        }
    }
}

internal fun libraryPlaybackSource(mode: Int): PlaybackCollectionSource = when (mode) {
    0 -> PlaybackCollectionSource.Favorites
    1 -> PlaybackCollectionSource.History
    else -> PlaybackCollectionSource.WatchLater
}

private fun libraryQueueSpec(mode: Int): Triple<PlaybackQueueOrigin, PlaybackQueueLaunchMode, String> = when (mode) {
    1 -> Triple(PlaybackQueueOrigin.History, PlaybackQueueLaunchMode.HistorySingleItem, "历史记录")
    2 -> Triple(PlaybackQueueOrigin.WatchLater, PlaybackQueueLaunchMode.Default, "稍后再看")
    else -> Triple(PlaybackQueueOrigin.Favorites, PlaybackQueueLaunchMode.Default, "收藏夹")
}

internal fun LibrarySession.completeFavoritePlaylist(bvid: String, title: String, folderId: Long? = null) {
    val snapshot = dataHolder.state.value.favorites
    val folder = snapshot.folders.getOrNull(snapshot.index)
    if (folder == null || (folderId != null && folder.id != folderId) ||
        (folderId == null && folder.title != title) || snapshot.videos.none { it.bvid == bvid }
    ) return
    val queue = deps.playbackQueue
    val generation = queue.generation()
    val revision = snapshot.revision
    queue.setLoadingMore(generation, snapshot.hasMore)
    val job = sessionScope.launch {
        dataHolder.completeFavoritePlaylist(revision) { items ->
            if (!queue.replaceItems(generation, items)) false
            else {
                queue.setLocalCollection(bvid, items, title)
                true
            }
        }
    }
    job.invokeOnCompletion { queue.setLoadingMore(generation, false) }
}

internal fun LibrarySession.openCollectedDetail(item: CollectedFavoriteItem) {
    sessionScope.launch { collectedHolder.openDetail(item) }
}

internal fun LibrarySession.closeCollectedDetail() = collectedHolder.closeDetail()

internal fun LibrarySession.loadMoreCollected() {
    sessionScope.launch { collectedHolder.loadMore() }
}

internal fun LibrarySession.loadMoreCollectedDetail() {
    sessionScope.launch { collectedHolder.loadMoreDetail() }
}

internal fun LibrarySession.retryCollected() {
    sessionScope.launch { collectedHolder.refresh() }
}

internal fun LibrarySession.uncollectCollected(item: CollectedFavoriteItem) {
    sessionScope.launch {
        emitToast(collectedHolder.uncollect(item) ?: "已取消订阅")
    }
}

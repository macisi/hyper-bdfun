package com.aritxonly.bdfun.feature.library.application

import com.aritxonly.bdfun.core.common.AppError
import com.aritxonly.bdfun.core.common.Outcome
import com.aritxonly.bdfun.core.domain.FavoriteFolderIntroPolicy
import com.aritxonly.bdfun.core.domain.FavoriteFolderTitleError
import com.aritxonly.bdfun.core.domain.FavoriteFolderTitlePolicy
import com.aritxonly.bdfun.core.model.library.FavoriteFolder
import kotlinx.coroutines.flow.update

private fun LibraryStateHolder.normalizeFolderTitle(title: String): Outcome<String> {
    val name = FavoriteFolderTitlePolicy.normalize(title)
    return when (FavoriteFolderTitlePolicy.validate(name)) {
        FavoriteFolderTitleError.Empty -> Outcome.Failure(AppError.Unknown("收藏夹名称不能为空"))
        FavoriteFolderTitleError.TooLong -> Outcome.Failure(
            AppError.Unknown("收藏夹名称最多 ${FavoriteFolderTitlePolicy.MAX_LENGTH} 个字"),
        )
        null -> Outcome.Success(name)
    }
}

/** 新建收藏夹后放到列表最前；[createdFolderId] 供选择面板收起表单并自动选中新夹。 */
internal suspend fun LibraryStateHolder.createFolder(
    title: String, isPublic: Boolean, intro: String = "",
): Outcome<FavoriteFolder> {
    if (!isActive) return Outcome.Failure(AppError.Unknown("媒体库页面已关闭"))
    val name = when (val normalized = normalizeFolderTitle(title)) {
        is Outcome.Failure -> return normalized
        is Outcome.Success -> normalized.value
    }
    val normalizedIntro = FavoriteFolderIntroPolicy.normalize(intro)
    val state = mutable.value
    if (state.busy || state.favorites.creatingFolder || state.favorites.folderMutating) {
        return Outcome.Failure(AppError.Unknown("正在处理，请稍后再试"))
    }
    mutable.update { it.copy(favorites = it.favorites.copy(creatingFolder = true)) }
    try {
        val result = request { repository.createFolder(name, if (isPublic) 0 else 1, normalizedIntro) }
        if (result is Outcome.Success) {
            // 老接口可能不回显 intro，用刚提交的归一化结果兜底。
            val folder = result.value.copy(intro = result.value.intro.ifBlank { normalizedIntro })
            mutable.update { state ->
                if (!isActive) state else {
                    val folders = state.favorites.folders
                    val inserted = folders.none { it.id == folder.id }
                    val current = state.favorites
                    state.copy(favorites = state.favorites.copy(
                        folders = if (inserted) listOf(folder) + folders else folders,
                        // 插到最前后当前筛选仍指向原来的收藏夹；新收藏夹由总览列表直接展示。
                        index = if (inserted && folders.isNotEmpty()) current.index + 1 else current.index,
                        createdFolderId = folder.id,
                    ))
                }
            }
            return Outcome.Success(folder)
        }
        return result
    } finally {
        mutable.update { if (isActive) it.copy(favorites = it.favorites.copy(creatingFolder = false)) else it }
    }
}

/** 编辑收藏夹：简介传 null 时沿用旧值，传空串表示用户明确清空；封面与数量保持不变。 */
internal suspend fun LibraryStateHolder.editFolder(
    folderId: Long, title: String, isPublic: Boolean, intro: String? = null,
): Outcome<FavoriteFolder> {
    if (!isActive) return Outcome.Failure(AppError.Unknown("媒体库页面已关闭"))
    val name = when (val normalized = normalizeFolderTitle(title)) {
        is Outcome.Failure -> return normalized
        is Outcome.Success -> normalized.value
    }
    val state = mutable.value
    val old = state.favorites.folders.firstOrNull { it.id == folderId }
        ?: return Outcome.Failure(AppError.Unknown("收藏夹不存在或已删除"))
    if (state.busy || state.favorites.creatingFolder || state.favorites.folderMutating) {
        return Outcome.Failure(AppError.Unknown("正在处理，请稍后再试"))
    }
    val nextIntro = if (intro == null) old.intro else FavoriteFolderIntroPolicy.normalize(intro)
    mutable.update { it.copy(favorites = it.favorites.copy(folderMutating = true)) }
    try {
        return when (val result = request {
            repository.editFolder(
                folderId, name, nextIntro, if (isPublic) 0 else 1,
                old.sourceCover.ifBlank { old.cover },
            )
        }) {
            is Outcome.Failure -> result
            is Outcome.Success -> {
                val baseAttr = old.attr
                val attr = result.value.attr ?: when (baseAttr) {
                    // 旧响应缺 attr 时保留“可删除的自建夹”语义，避免保存后被误判成默认夹。
                    null -> (if (isPublic) 0 else 1) or 2
                    else -> if (isPublic) baseAttr and 1.inv() else baseAttr or 1
                }
                val updated = old.copy(
                    title = name,
                    attr = attr,
                    intro = nextIntro,
                    cover = old.cover,
                    count = old.count,
                )
                mutable.update { current ->
                    if (!isActive) current else current.copy(
                        favorites = current.favorites.copy(
                            folders = current.favorites.folders.map { if (it.id == folderId) updated else it },
                        ),
                    )
                }
                Outcome.Success(updated)
            }
        }
    } finally {
        mutable.update {
            if (isActive) it.copy(favorites = it.favorites.copy(folderMutating = false)) else it
        }
    }
}

/** 删除收藏夹后保持当前筛选的收藏夹不变；删掉当前夹时自动切到同位置的下一夹。 */
internal suspend fun LibraryStateHolder.deleteFolder(folderId: Long): Outcome<Unit> {
    if (!isActive) return Outcome.Failure(AppError.Unknown("媒体库页面已关闭"))
    val state = mutable.value
    val oldIndex = state.favorites.folders.indexOfFirst { it.id == folderId }
    val folder = state.favorites.folders.getOrNull(oldIndex)
        ?: return Outcome.Failure(AppError.Unknown("收藏夹不存在或已删除"))
    if (folder.isDefault) return Outcome.Failure(AppError.Unknown("默认收藏夹不能删除"))
    if (state.busy || state.favorites.creatingFolder || state.favorites.folderMutating) {
        return Outcome.Failure(AppError.Unknown("正在处理，请稍后再试"))
    }
    mutable.update { it.copy(favorites = it.favorites.copy(folderMutating = true)) }
    try {
        when (val result = request { repository.deleteFolder(folderId) }) {
            is Outcome.Failure -> return result
            is Outcome.Success -> Unit
        }
        val after = mutable.value.favorites
        val removedIndex = after.folders.indexOfFirst { it.id == folderId }
        if (removedIndex < 0) return Outcome.Success(Unit)
        val remaining = after.folders.filterNot { it.id == folderId }
        val wasSelected = after.index == removedIndex
        val newIndex = when {
            remaining.isEmpty() -> 0
            wasSelected -> removedIndex.coerceAtMost(remaining.lastIndex)
            removedIndex < after.index -> after.index - 1
            else -> after.index
        }
        mutable.update { current ->
            val favorites = current.favorites
            current.copy(
                favorites = favorites.copy(
                    folders = remaining,
                    index = newIndex,
                    videos = if (wasSelected) emptyList() else favorites.videos,
                    page = if (wasSelected) 1 else favorites.page,
                    hasMore = if (wasSelected) false else favorites.hasMore,
                    ready = if (wasSelected) remaining.isEmpty() else favorites.ready,
                    loadingMore = false,
                    revision = if (wasSelected) favorites.revision + 1 else favorites.revision,
                    createdFolderId = favorites.createdFolderId?.takeIf { it != folderId },
                ).withRemovedFolderPreview(folderId),
                errors = if (wasSelected && remaining.isEmpty()) current.errors + (0 to "还没有收藏夹")
                else current.errors,
            )
        }
        if (wasSelected && remaining.isNotEmpty()) loadFolder(newIndex)
        return Outcome.Success(Unit)
    } finally {
        mutable.update {
            if (isActive) it.copy(favorites = it.favorites.copy(folderMutating = false)) else it
        }
    }
}

/** 多选批量删除单条收藏夹：复用 LibraryRepository 单一写入口，默认收藏夹在此拦截。 */
internal suspend fun LibraryStateHolder.deleteFolderRemote(folderId: Long): Outcome<Unit> {
    if (!isActive) return Outcome.Failure(AppError.Unknown("媒体库页面已关闭"))
    val folder = mutable.value.favorites.folders.firstOrNull { it.id == folderId }
        ?: return Outcome.Failure(AppError.Unknown("收藏夹不存在或已删除"))
    if (!folder.canDelete || folder.id <= 0L) {
        return Outcome.Failure(AppError.Unknown("默认收藏夹不可删除"))
    }
    return request { repository.deleteFolder(folderId) }
}

/** 多选批量删除收藏夹后的同步：保留当前打开的夹，只有它被删才回落到第一个。 */
internal suspend fun LibraryStateHolder.foldersDeleted(ids: Set<Long>) {
    if (!isActive || ids.isEmpty()) return
    val current = mutable.value.favorites
    val remaining = current.folders.filterNot { it.canDelete && it.id in ids }
    if (remaining.size == current.folders.size) return
    val index = remaining.indexOfFirst { it.id == current.folders.getOrNull(current.index)?.id }
    val next = if (index >= 0) {
        current.copy(folders = remaining, index = index).withPrunedFolderPreviews(remaining)
    } else {
        FavoriteUiState(folders = remaining, ready = true, revision = current.revision + 1)
            .withPrunedFolderPreviews(remaining)
    }
    mutable.update { it.copy(favorites = next) }
    if (index < 0 && remaining.isNotEmpty()) loadFolder(0)
}

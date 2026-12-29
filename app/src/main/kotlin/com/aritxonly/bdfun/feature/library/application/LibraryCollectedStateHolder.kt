package com.aritxonly.bdfun.feature.library.application

import com.aritxonly.bdfun.core.common.Outcome
import com.aritxonly.bdfun.core.common.messageOr
import com.aritxonly.bdfun.core.domain.LibraryRepository
import com.aritxonly.bdfun.core.model.library.CollectedFavoriteItem
import com.aritxonly.bdfun.core.model.library.CollectedFavoriteKind
import com.aritxonly.bdfun.core.model.video.VideoItem
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class CollectedDetailState(
    val activeItem: CollectedFavoriteItem? = null,
    val videos: List<VideoItem> = emptyList(),
    val page: Int = 0,
    val hasMore: Boolean = false,
    val loading: Boolean = false,
    val loadingMore: Boolean = false,
    val error: String? = null,
    val uncollecting: Boolean = false,
)

data class CollectedFavoritesUiState(
    val items: List<CollectedFavoriteItem> = emptyList(),
    val page: Int = 0,
    val hasMore: Boolean = false,
    val loaded: Boolean = false,
    val loading: Boolean = false,
    val loadingMore: Boolean = false,
    val error: String? = null,
    val detail: CollectedDetailState = CollectedDetailState(),
)

/** 订阅的他人合集（type=21）与收藏夹（type=11）只读状态，与自建收藏夹严格隔离。 */
class LibraryCollectedStateHolder(
    private val repository: LibraryRepository,
    private val currentOwner: () -> Boolean,
) {
    private val mutable = MutableStateFlow(CollectedFavoritesUiState())
    val state = mutable.asStateFlow()
    private var listToken = 0
    private var detailToken = 0

    suspend fun loadIfNeeded() {
        val current = mutable.value
        if (current.loaded || current.loading) return
        loadListPage(page = 1, append = false)
    }

    suspend fun refresh() {
        loadListPage(page = 1, append = false)
    }

    suspend fun loadMore() {
        val current = mutable.value
        if (!current.hasMore || current.loading || current.loadingMore) return
        loadListPage(page = current.page + 1, append = true)
    }

    suspend fun openDetail(item: CollectedFavoriteItem) {
        val token = ++detailToken
        mutable.update {
            it.copy(detail = CollectedDetailState(activeItem = item, loading = true))
        }
        loadDetailPage(item, page = 1, append = false, token = token)
    }

    fun closeDetail() {
        detailToken++
        mutable.update { it.copy(detail = CollectedDetailState()) }
    }

    suspend fun loadMoreDetail() {
        val detail = mutable.value.detail
        val active = detail.activeItem ?: return
        if (!detail.hasMore || detail.loading || detail.loadingMore) return
        loadDetailPage(active, page = detail.page + 1, append = true, token = detailToken)
    }

    suspend fun uncollect(item: CollectedFavoriteItem): String? {
        if (!currentOwner()) return "登录状态已失效"
        mutable.update { it.copy(detail = it.detail.copy(uncollecting = true)) }
        var finished = false
        try {
            val result = when (item.kind) {
                CollectedFavoriteKind.UgcSeason -> repository.uncollectSeason(item.id)
                CollectedFavoriteKind.CollectedFolder -> repository.uncollectFolder(item.id)
            }
            if (!currentOwner()) return null
            return when (result) {
                is Outcome.Success -> {
                    finished = true
                    mutable.update { current ->
                        val nextDetail = if (current.detail.activeItem?.id == item.id) {
                            CollectedDetailState()
                        } else {
                            current.detail.copy(uncollecting = false)
                        }
                        current.copy(
                            items = current.items.filterNot { it.id == item.id && it.type == item.type },
                            detail = nextDetail,
                        )
                    }
                    null
                }
                is Outcome.Failure -> result.error.messageOr("取消订阅失败")
            }
        } finally {
            if (!finished) {
                mutable.update { it.copy(detail = it.detail.copy(uncollecting = false)) }
            }
        }
    }

    private suspend fun loadListPage(page: Int, append: Boolean) {
        if (!currentOwner()) return
        val token = ++listToken
        mutable.update {
            it.copy(
                loading = !append,
                loadingMore = append,
                error = if (append) it.error else null,
            )
        }
        try {
            val result = repository.collectedFolders(page)
            if (!currentOwner() || token != listToken) return
            when (result) {
                is Outcome.Success -> mutable.update { current ->
                    val merged = if (append) {
                        (current.items + result.value.items).distinctBy { it.id to it.type }
                    } else {
                        result.value.items
                    }
                    current.copy(
                        items = merged,
                        page = page,
                        hasMore = result.value.hasMore,
                        loaded = true,
                        loading = false,
                        loadingMore = false,
                        error = null,
                    )
                }
                is Outcome.Failure -> mutable.update {
                    it.copy(
                        loading = false,
                        loadingMore = false,
                        error = result.error.messageOr("订阅合集加载失败"),
                    )
                }
            }
        } finally {
            // 切走 Tab 取消协程时必须复位加载态，避免回到「订阅合集」永久转圈。
            if (token == listToken) {
                mutable.update { it.copy(loading = false, loadingMore = false) }
            }
        }
    }

    private suspend fun loadDetailPage(
        item: CollectedFavoriteItem,
        page: Int,
        append: Boolean,
        token: Int,
    ) {
        if (!currentOwner()) return
        mutable.update {
            it.copy(
                detail = it.detail.copy(
                    loading = !append,
                    loadingMore = append,
                    error = if (append) it.detail.error else null,
                ),
            )
        }
        try {
            val result = when (item.kind) {
                CollectedFavoriteKind.UgcSeason -> repository.seasonVideos(item.id, page)
                CollectedFavoriteKind.CollectedFolder -> repository.videos(item.id, page)
            }
            if (!currentOwner() || token != detailToken) return
            when (result) {
                is Outcome.Success -> mutable.update { current ->
                    val (videos, hasMore) = result.value
                    val merged = if (append) {
                        (current.detail.videos + videos).distinctBy { it.bvid to it.cid }
                    } else {
                        videos
                    }
                    current.copy(
                        detail = current.detail.copy(
                            videos = merged,
                            page = page,
                            hasMore = hasMore,
                            loading = false,
                            loadingMore = false,
                            error = null,
                        ),
                    )
                }
                is Outcome.Failure -> mutable.update {
                    it.copy(
                        detail = it.detail.copy(
                            loading = false,
                            loadingMore = false,
                            error = result.error.messageOr("合集视频加载失败"),
                        ),
                    )
                }
            }
        } finally {
            if (token == detailToken) {
                mutable.update { it.copy(detail = it.detail.copy(loading = false, loadingMore = false)) }
            }
        }
    }
}

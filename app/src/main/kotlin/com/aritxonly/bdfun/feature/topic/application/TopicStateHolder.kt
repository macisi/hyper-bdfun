package com.aritxonly.bdfun.feature.topic.application

import com.aritxonly.bdfun.core.application.PagedLoadGuard
import com.aritxonly.bdfun.core.common.Outcome
import com.aritxonly.bdfun.core.common.messageOr
import com.aritxonly.bdfun.core.domain.DynamicReportReason
import com.aritxonly.bdfun.core.domain.FeedPageRepository
import com.aritxonly.bdfun.core.domain.TopicRepository
import com.aritxonly.bdfun.core.model.feed.FeedItem
import com.aritxonly.bdfun.core.model.topic.RelatedTopicItem
import com.aritxonly.bdfun.core.model.topic.TopicDetail
import com.aritxonly.bdfun.core.model.topic.TopicSortOption
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

internal data class TopicFeedState(
    val items: List<FeedItem> = emptyList(),
    val loading: Boolean = false,
    val loadingMore: Boolean = false,
    val error: String? = null,
    val loadMoreError: String? = null,
    val hasMore: Boolean = false,
    val offset: String = "",
)

internal data class TopicUiState(
    val topicId: Long,
    val initialName: String = "",
    val detail: TopicDetail? = null,
    val detailLoading: Boolean = false,
    val detailError: String? = null,
    val sortOptions: List<TopicSortOption> = emptyList(),
    val selectedSortBy: Int = 2,
    val relatedTopics: List<RelatedTopicItem> = emptyList(),
    val feed: TopicFeedState = TopicFeedState(),
) {
    val items get() = feed.items
    val loading get() = feed.loading
    val loadingMore get() = feed.loadingMore
    val error get() = feed.error
    val loadMoreError get() = feed.loadMoreError
    val hasMore get() = feed.hasMore
    val offset get() = feed.offset

    val displayTitle: String
        get() = detail?.name?.takeIf { it.isNotBlank() } ?: initialName.ifBlank { "话题" }
}

/**
 * 话题详情页状态持有者：管理顶部详情、动态排序切换与四态分页；
 * 点赞与举报复用 [FeedPageRepository]，并使用 [PagedLoadGuard] 防止切换排序时旧响应回写。
 */
internal class TopicStateHolder(
    private val topicId: Long,
    private val initialName: String,
    private val topicRepository: TopicRepository,
    private val feedRepository: FeedPageRepository,
    private val isLoggedIn: () -> Boolean,
    private val isOwnerValid: () -> Boolean = { true },
) {
    private val mutableState = MutableStateFlow(TopicUiState(topicId = topicId, initialName = initialName))
    val state = mutableState.asStateFlow()

    private val feedGuard = PagedLoadGuard<String>()
    private var detailGeneration = 0L
    private val pendingLikes = mutableSetOf<String>()
    private var topicLikePending = false
    private var topicFavPending = false

    suspend fun loadDetail() {
        if (!isOwnerValid() || topicId <= 0L) return
        val gen = ++detailGeneration
        mutableState.update { it.copy(detailLoading = true, detailError = null) }
        try {
            when (val result = topicRepository.topDetails(topicId)) {
                is Outcome.Success -> if (isOwnerValid() && gen == detailGeneration) {
                    mutableState.update { it.copy(detail = result.value, detailError = null) }
                }
                is Outcome.Failure -> if (isOwnerValid() && gen == detailGeneration) {
                    mutableState.update { it.copy(detailError = result.error.messageOr("话题信息加载失败")) }
                }
            }
        } finally {
            if (isOwnerValid() && gen == detailGeneration) mutableState.update { it.copy(detailLoading = false) }
        }
    }

    suspend fun refreshFeed() {
        val sortBy = mutableState.value.selectedSortBy
        feedGuard.run(
            key = "feed",
            isOwnerValid = isOwnerValid,
            onStart = {
                mutableState.update {
                    it.copy(feed = it.feed.copy(loading = true, loadingMore = false, error = null, loadMoreError = null))
                }
            },
            fetch = { topicRepository.feed(topicId, sortBy = sortBy, offset = "") },
            onSuccess = { page ->
                mutableState.update { current ->
                    val nextOptions = page.sortOptions.ifEmpty { current.sortOptions }
                    val validSort = if (nextOptions.isNotEmpty() && nextOptions.none { it.sortBy == current.selectedSortBy }) {
                        nextOptions.firstOrNull { it.sortBy == page.defaultSortBy }?.sortBy ?: nextOptions.first().sortBy
                    } else current.selectedSortBy
                    current.copy(
                        sortOptions = nextOptions,
                        selectedSortBy = validSort,
                        relatedTopics = page.relatedTopics.ifEmpty { current.relatedTopics },
                        feed = current.feed.copy(
                            items = page.items.distinctBy { it.id },
                            hasMore = page.hasMore && page.offset.isNotBlank(),
                            offset = page.offset,
                            error = null,
                            loadMoreError = null,
                        ),
                    )
                }
            },
            onFailure = { error ->
                mutableState.update { it.copy(feed = it.feed.copy(error = error.messageOr("话题动态加载失败"))) }
            },
            onFinish = {
                mutableState.update { it.copy(feed = it.feed.copy(loading = false)) }
            },
        )
    }

    suspend fun loadMore() {
        val snapshot = mutableState.value
        if (snapshot.loading || snapshot.loadingMore || !snapshot.hasMore || snapshot.offset.isBlank()) return
        val currentOffset = snapshot.offset
        val sortBy = snapshot.selectedSortBy
        feedGuard.run(
            key = "feed",
            isOwnerValid = isOwnerValid,
            onStart = {
                mutableState.update { it.copy(feed = it.feed.copy(loadingMore = true, loadMoreError = null)) }
            },
            fetch = { topicRepository.feed(topicId, sortBy = sortBy, offset = currentOffset) },
            onSuccess = { page ->
                mutableState.update { current ->
                    val existingIds = current.items.mapTo(HashSet(current.items.size)) { it.id }
                    val appended = page.items.filter { existingIds.add(it.id) }
                    val nextOffset = page.offset.trim()
                    val canContinue = page.hasMore && nextOffset.isNotBlank() && nextOffset != currentOffset
                    // 翻页响应常省略 topic_sort_by_conf，非空时才更新，避免排序条在第二页消失。
                    val nextOptions = if (page.sortOptions.isNotEmpty()) page.sortOptions else current.sortOptions
                    current.copy(
                        sortOptions = nextOptions,
                        relatedTopics = page.relatedTopics.ifEmpty { current.relatedTopics },
                        feed = current.feed.copy(
                            items = current.items + appended,
                            hasMore = canContinue,
                            offset = if (canContinue) nextOffset else "",
                            loadMoreError = null,
                        ),
                    )
                }
            },
            onFailure = { error ->
                mutableState.update { it.copy(feed = it.feed.copy(loadMoreError = error.messageOr("加载更多失败，点击重试"))) }
            },
            onFinish = {
                mutableState.update { it.copy(feed = it.feed.copy(loadingMore = false)) }
            },
        )
    }

    suspend fun selectSort(sortBy: Int) {
        if (sortBy == mutableState.value.selectedSortBy && mutableState.value.items.isNotEmpty()) return
        mutableState.update { it.copy(selectedSortBy = sortBy, feed = TopicFeedState()) }
        refreshFeed()
    }

    suspend fun toggleTopicLike(): String? {
        if (!isLoggedIn()) return "请先登录"
        val current = mutableState.value.detail ?: return null
        if (topicLikePending) return null
        topicLikePending = true
        val targetLike = !current.isLiked
        val nextCount = (current.likeCount + if (targetLike) 1L else -1L).coerceAtLeast(0L)
        mutableState.update { state ->
            val d = state.detail ?: return@update state
            state.copy(detail = d.copy(isLiked = targetLike, stats = d.stats.copy(likeCount = nextCount)))
        }
        return try {
            val result = topicRepository.setTopicLike(topicId, current.creator?.uid ?: 0L, targetLike)
            if (result is Outcome.Success && result.value) {
                if (targetLike) "已点赞话题" else "已取消点赞"
            } else {
                mutableState.update { state ->
                    val d = state.detail ?: return@update state
                    state.copy(detail = d.copy(isLiked = current.isLiked, stats = d.stats.copy(likeCount = current.likeCount)))
                }
                (result as? Outcome.Failure)?.error?.messageOr("点赞失败") ?: "点赞失败"
            }
        } finally {
            topicLikePending = false
        }
    }

    suspend fun toggleTopicFavorite(): String? {
        if (!isLoggedIn()) return "请先登录"
        val current = mutableState.value.detail ?: return null
        if (topicFavPending) return null
        topicFavPending = true
        val targetFav = !current.isFaved
        val nextCount = (current.favCount + if (targetFav) 1L else -1L).coerceAtLeast(0L)
        mutableState.update { state ->
            val d = state.detail ?: return@update state
            state.copy(detail = d.copy(isFaved = targetFav, stats = d.stats.copy(favCount = nextCount)))
        }
        return try {
            val result = topicRepository.setTopicFavorite(topicId, targetFav)
            if (result is Outcome.Success && result.value) {
                if (targetFav) "已收藏话题" else "已取消收藏"
            } else {
                mutableState.update { state ->
                    val d = state.detail ?: return@update state
                    state.copy(detail = d.copy(isFaved = current.isFaved, stats = d.stats.copy(favCount = current.favCount)))
                }
                (result as? Outcome.Failure)?.error?.messageOr("收藏失败") ?: "收藏失败"
            }
        } finally {
            topicFavPending = false
        }
    }

    suspend fun toggleLike(item: FeedItem): String? {
        if (!isLoggedIn()) return "请先登录"
        if (!pendingLikes.add(item.id)) return null
        val targetLike = !item.liked
        val before = item
        updateFeedItem(item.id) { current ->
            val nextCount = (current.like + if (targetLike) 1 else -1).coerceAtLeast(0)
            current.copy(counts = current.counts.copy(liked = targetLike, like = nextCount))
        }
        return try {
            val result = feedRepository.likeFeed(item.id, targetLike)
            if (result is Outcome.Success && result.value) {
                null
            } else {
                updateFeedItem(item.id) { before }
                (result as? Outcome.Failure)?.error?.messageOr("点赞失败") ?: "点赞失败"
            }
        } finally {
            pendingLikes.remove(item.id)
        }
    }

    suspend fun reportDynamic(item: FeedItem, reason: DynamicReportReason): String? {
        if (!isLoggedIn()) return "请先登录"
        return when (val result = feedRepository.reportDynamic(item.id, item.mid, reason)) {
            is Outcome.Success -> "已提交举报"
            is Outcome.Failure -> result.error.messageOr("举报失败")
        }
    }

    private fun updateFeedItem(id: String, transform: (FeedItem) -> FeedItem) {
        mutableState.update { state ->
            state.copy(feed = state.feed.copy(items = state.items.map { if (it.id == id) transform(it) else it }))
        }
    }
}

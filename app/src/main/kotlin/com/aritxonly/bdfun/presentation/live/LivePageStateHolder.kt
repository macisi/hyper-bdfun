package com.aritxonly.bdfun.presentation.live

import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.aritxonly.bdfun.core.common.AppError
import com.aritxonly.bdfun.core.common.Outcome
import com.aritxonly.bdfun.core.domain.LiveDiscoverRepository
import com.aritxonly.bdfun.core.model.live.LiveArea
import com.aritxonly.bdfun.core.model.live.LiveCard
import com.aritxonly.bdfun.core.model.live.LiveFollower
import com.aritxonly.bdfun.presentation.common.discover.readable
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/**
 * 首页「直播」段的状态：关注直播 + 分区 + 分区直播流。
 * 与推荐页一样由 shell 的 TrackTeakPageScroll 接管 gridState（顶栏模糊/玻璃），
 * 下拉刷新状态供原生刷新组件读取。
 *
 * 翻页和首页一样走同一个接口：推荐 tab 用 `/index/feed` 的下一页（PiliPlus 同款），
 * 切到分区后才换成 `second/getList`。
 */
internal class LivePageStateHolder(
    private val repository: LiveDiscoverRepository,
    private val onLiveFollowersUpdated: (List<LiveFollower>) -> Unit = {},
) {
    val gridState = LazyGridState()
    /** 我的关注里正在直播的 UP（和动态页头像行同一数据源）。 */
    var followers by mutableStateOf<List<LiveFollower>>(emptyList())
        private set
    var areas by mutableStateOf<List<LiveArea>>(emptyList())
        private set
    var cards by mutableStateOf<List<LiveCard>>(emptyList())
        private set
    var selectedKey by mutableStateOf(0L)
        private set
    /** 切分区时新内容从哪边滑进来：+1 从左往右，-1 从右往左。 */
    var contentDirection by mutableIntStateOf(1)
        private set
    var loading by mutableStateOf(false)
        private set
    var loadingMore by mutableStateOf(false)
        private set
    private var hasMore by mutableStateOf(true)
    val endReached: Boolean get() = !hasMore
    var refreshing by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set
    var loadMoreError by mutableStateOf<String?>(null)
        private set
    /** 外部刷新请求（再次点击底栏当前页）：页面据此先回顶、再拉刷新，与推荐页同一时序。 */
    var refreshRequest by mutableIntStateOf(0)
        private set

    fun requestRefresh() {
        refreshRequest++
    }

    /** 账号切换时递增代际使在途请求失效，并清空与当前账号相关的直播关注与列表缓存。 */
    fun clear() {
        token++
        followers = emptyList()
        areas = emptyList()
        cards = emptyList()
        selectedKey = 0L
        selectedParent = 0L
        selectedSub = 0L
        page = 1
        hasMore = true
        loading = false
        loadingMore = false
        refreshing = false
        error = null
        loadMoreError = null
        onLiveFollowersUpdated(emptyList())
    }
    private var selectedParent = 0L
    private var selectedSub = 0L
    private var page = 1
    private var token = 0

    suspend fun ensureLoaded() {
        if (cards.isNotEmpty() || loading) return
        load()
    }

    suspend fun refresh() {
        if (refreshing) return
        refreshing = true
        try { load() } finally { refreshing = false }
    }

    suspend fun selectArea(area: LiveArea, direction: Int = 1) {
        if (area.id == selectedKey) return
        contentDirection = if (direction >= 0) 1 else -1
        selectedKey = area.id
        selectedParent = area.parentAreaId
        selectedSub = area.areaId
        cards = emptyList()
        page = 1
        hasMore = true
        loadingMore = false
        loadMoreError = null
        load()
    }

    suspend fun loadMore() {
        if (loading || loadingMore || refreshing || !hasMore) return
        val current = token
        loadingMore = true
        loadMoreError = null
        try {
            // 全重复页不会改变可见索引，须主动跨页；限制次数以免接口持续重复时无限请求。
            repeat(3) {
                currentCoroutineContext().ensureActive()
                val next = page + 1
                val result = if (selectedKey == 0L) {
                    when (val response = repository.home(next)) {
                        is Outcome.Success -> response.value.cards to response.value.hasMore
                        is Outcome.Failure -> {
                            if (current == token) loadMoreError = response.error.readable()
                            return
                        }
                    }
                } else {
                    when (val response = repository.list(next, selectedParent, selectedSub)) {
                        is Outcome.Success -> response.value to response.value.isNotEmpty()
                        is Outcome.Failure -> {
                            if (current == token) loadMoreError = response.error.readable()
                            return
                        }
                    }
                }
                currentCoroutineContext().ensureActive()
                if (current != token) return
                val (more, canContinue) = result
                if (more.isEmpty()) {
                    hasMore = false
                    return
                }
                val merged = mergeLiveCards(cards, more)
                page = next
                hasMore = canContinue
                if (merged !== cards) {
                    cards = merged
                    return
                }
                if (!hasMore) return
            }
        } finally {
            if (current == token) loadingMore = false
        }
    }

    fun retry() {
        error = null
        loadMoreError = null
    }

    private suspend fun load() {
        token++
        val current = token
        // 新刷新/切分区使旧翻页代际失效，立即复位 loadingMore，避免旧协程 finally 跳过而永久卡死。
        loadingMore = false
        if (cards.isEmpty()) loading = true
        try {
            // 首页、关注直播、分区列表互不依赖，并行拉，首屏只等最慢的一条。
            val (homeResult, followersResult, listResult) = coroutineScope {
                val home = async { repository.home(1) }
                val followers = async { repository.followers() }
                val list = if (selectedKey == 0L) null else async {
                    repository.list(1, selectedParent, selectedSub)
                }
                Triple(home.await(), followers.await(), list?.await())
            }
            var failure: AppError? = null
            val home = when (homeResult) {
                is Outcome.Success -> homeResult.value
                is Outcome.Failure -> { failure = homeResult.error; null }
            }
            val list = when (listResult) {
                null -> null
                is Outcome.Success -> listResult.value
                is Outcome.Failure -> { failure = listResult.error; null }
            }
            if (current != token) return
            if (followersResult is Outcome.Success) {
                val updated = followersResult.value.distinctBy { it.roomId }
                followers = updated
                onLiveFollowersUpdated(updated)
            }
            if (home != null && home.areas.isNotEmpty()) areas = home.areas
            val first = if (selectedKey == 0L) home?.cards else list
            if (first == null) {
                if (cards.isEmpty()) error = failure?.readable() ?: "加载失败"
                return
            }
            cards = mergeLiveCards(emptyList(), first)
            page = 1
            // 推荐 tab 用接口的 has_more；分区列表接口没有该字段，按「这一页非空」继续。
            hasMore = if (selectedKey == 0L) home?.hasMore ?: false else first.isNotEmpty()
            error = null
            loadMoreError = null
        } finally {
            if (current == token) loading = false
        }
    }
}

/** 接口可能在同页或跨页重复推荐房间。保留首个位置和内容，避免已显示的卡片跳动。 */
internal fun mergeLiveCards(existing: List<LiveCard>, incoming: List<LiveCard>): List<LiveCard> {
    val seen = existing.mapTo(HashSet()) { it.roomId }
    val fresh = incoming.filter { seen.add(it.roomId) }
    return if (fresh.isEmpty()) existing else existing + fresh
}

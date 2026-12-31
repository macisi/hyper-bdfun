package com.aritxonly.bdfun.presentation.popular

import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.aritxonly.bdfun.core.common.Outcome
import com.aritxonly.bdfun.core.domain.PopularRepository
import com.aritxonly.bdfun.core.model.video.VideoItem
import com.aritxonly.bdfun.presentation.common.discover.readable

internal enum class PopularTab(val key: Long, val label: String) {
    Comprehensive(0L, "综合热门"),
    Ranking(1L, "全站排行榜"),
}

/**
 * 首页「热门」段的状态：支持综合热门分页与全站排行榜切换。
 *
 * 刷新状态与再次点击底栏的请求由页面绑定到原生下拉组件。
 */
internal class PopularPageStateHolder(private val repository: PopularRepository) {
    val gridState = LazyGridState()

    var activeTab by mutableStateOf(PopularTab.Comprehensive)
        private set
    var contentDirection by mutableIntStateOf(0)
        private set
    var videos by mutableStateOf<List<VideoItem>>(emptyList())
        private set
    var rankingRanks by mutableStateOf<Map<String, Int>>(emptyMap())
        private set
    var rankingTotalCount by mutableIntStateOf(0)
        private set
    var loading by mutableStateOf(false)
        private set
    var loadingMore by mutableStateOf(false)
        private set
    var refreshing by mutableStateOf(false)
        private set
    var end by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set
    var loadedOnce by mutableStateOf(false)
        private set
    var refreshRequest by mutableIntStateOf(0)
        private set

    private var page = 0
    private var token = 0

    fun requestRefresh() {
        refreshRequest++
    }

    /** 排行榜条目保留原始名次，不因局部「不感兴趣」过滤而错位升格。 */
    fun rankOf(bvid: String): Int? = if (activeTab == PopularTab.Ranking) rankingRanks[bvid] else null

    /** 切换「综合热门 / 全站排行榜」：先递增代际阻断挂起前旧请求回写，再回顶并加载新榜单。 */
    suspend fun selectTab(tab: PopularTab) {
        if (tab == activeTab) return
        val switchToken = ++token
        contentDirection = if (tab.ordinal > activeTab.ordinal) 1 else -1
        activeTab = tab
        videos = emptyList()
        rankingRanks = emptyMap()
        rankingTotalCount = 0
        page = 0
        end = false
        error = null
        loading = false
        loadingMore = false
        loadedOnce = false
        if (gridState.layoutInfo.totalItemsCount > 0) gridState.scrollToItem(0)
        if (switchToken != token) return
        reload()
    }

    /** 「更多 → 不感兴趣」：热门接口没有反馈原因，先在本次浏览里移除，刷新后会重新出现。 */
    fun dismiss(video: VideoItem) {
        videos = videos.filterNot { it.bvid == video.bvid }
    }

    suspend fun ensureLoaded() {
        if (loadedOnce || loading) return
        reload()
    }

    /** 下拉松手后的刷新：与直播/番剧一致，标记 refreshing 让指示器保持到数据回来。 */
    suspend fun refresh() {
        if (refreshing) return
        refreshing = true
        try {
            reload()
        } finally {
            refreshing = false
        }
    }

    /** 拉第一页或整榜；刷新与首次加载共用，旧请求的结果由 [token] 丢弃。 */
    suspend fun reload() {
        val current = ++token
        val tab = activeTab
        // 刷新/切榜作废旧请求时必须同步复位 loadingMore，避免旧 loadMore 的 token 守卫跳过复位导致后续无法翻页。
        loadingMore = false
        loading = true
        error = null
        try {
            when (tab) {
                PopularTab.Comprehensive -> when (val result = repository.page(1)) {
                    is Outcome.Success -> {
                        if (current != token) return
                        videos = result.value.videos
                        rankingRanks = emptyMap()
                        rankingTotalCount = 0
                        page = 1
                        end = !result.value.hasMore
                        loadedOnce = true
                    }
                    is Outcome.Failure -> {
                        if (current != token) return
                        if (videos.isEmpty()) error = result.error.readable()
                    }
                }
                PopularTab.Ranking -> when (val result = repository.ranking(0)) {
                    is Outcome.Success -> {
                        if (current != token) return
                        videos = result.value
                        rankingRanks = result.value.mapIndexed { index, item -> item.bvid to (index + 1) }.toMap()
                        rankingTotalCount = result.value.size
                        page = 1
                        end = true
                        loadedOnce = true
                    }
                    is Outcome.Failure -> {
                        if (current != token) return
                        if (videos.isEmpty()) error = result.error.readable()
                    }
                }
            }
        } finally {
            if (current == token) loading = false
        }
    }

    suspend fun loadMore() {
        if (activeTab != PopularTab.Comprehensive || loading || loadingMore || end) return
        val next = page + 1
        val current = token
        loadingMore = true
        try {
            when (val result = repository.page(next)) {
                is Outcome.Success -> {
                    if (current != token) return
                    // 热门按热度实时变化，翻页时可能回到已出现过的视频，按 bvid 去重。
                    val known = videos.mapTo(HashSet()) { it.bvid }
                    val incoming = result.value.videos.filter { known.add(it.bvid) }
                    videos = videos + incoming
                    page = next
                    end = !result.value.hasMore || incoming.isEmpty()
                    error = null
                }
                is Outcome.Failure -> {
                    if (current == token) error = result.error.readable()
                }
            }
        } finally {
            if (current == token) loadingMore = false
        }
    }

    /** 失败后重试：清掉错误再拉一次，避免错误条一直留在列表底部。 */
    suspend fun retry() {
        error = null
        if (videos.isEmpty()) reload() else loadMore()
    }
}

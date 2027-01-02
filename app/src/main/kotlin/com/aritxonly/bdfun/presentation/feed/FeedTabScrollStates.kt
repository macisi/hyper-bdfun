package com.aritxonly.bdfun.ui

import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridState
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import com.aritxonly.bdfun.core.domain.DynamicFeedTab

/**
 * 单个动态分类 Tab 在界面树内的两组瀑布流滚动状态：
 * 分类主列表与 UP 详情列表可同时参与退让转场，因此不能共用同一份 LazyStaggeredGridState。
 */
@Stable
internal class FeedTabScrollStates(
    val categoryList: LazyStaggeredGridState,
    val upList: LazyStaggeredGridState,
) {
    fun activeListState(state: FeedState): LazyStaggeredGridState =
        if (state.filterMid == null) categoryList else upList
}

/** 按 [DynamicFeedTab.key] 索引的动态页滚动状态池，由主壳或 FeedScreen 组合树持有。 */
@Stable
internal class DynamicFeedScrollRegistry(
    private val byKey: Map<String, FeedTabScrollStates>,
    private val fallback: FeedTabScrollStates,
) {
    operator fun get(tabKey: String): FeedTabScrollStates = byKey[tabKey] ?: fallback
}

@Composable
internal fun rememberFeedTabScrollStates(): FeedTabScrollStates {
    val categoryList = rememberLazyStaggeredGridState()
    val upList = rememberLazyStaggeredGridState()
    return remember(categoryList, upList) { FeedTabScrollStates(categoryList, upList) }
}

@Composable
internal fun rememberDynamicFeedScrollRegistry(): DynamicFeedScrollRegistry {
    val all = rememberFeedTabScrollStates()
    val video = rememberFeedTabScrollStates()
    val pgc = rememberFeedTabScrollStates()
    return remember(all, video, pgc) {
        DynamicFeedScrollRegistry(
            byKey = mapOf(
                DynamicFeedTab.All.key to all,
                DynamicFeedTab.Video.key to video,
                DynamicFeedTab.Pgc.key to pgc,
            ),
            fallback = all,
        )
    }
}

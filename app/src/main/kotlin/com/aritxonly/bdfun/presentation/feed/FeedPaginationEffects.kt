package com.aritxonly.bdfun.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable

@Composable
internal fun FeedPaginationEffects(
    state: FeedState,
    scrollStates: FeedTabScrollStates,
    loggedIn: Boolean,
    active: Boolean,
) {
    val visible = androidx.compose.runtime.rememberUpdatedState(active)
    val filter = "${state.type}:${state.filterMid}"
    var lastFilter by rememberSaveable { mutableStateOf(filter) }
    LaunchedEffect(filter, scrollStates) {
        if (lastFilter != filter) {
            lastFilter = filter
            // UP 页切换时网格可能尚未挂载；同步滚动会等待布局并持有滚动互斥锁。
            if (state.filterMid != null) scrollStates.upList.requestScrollToItem(0)
        }
    }
    LaunchedEffect(state, scrollStates, state.type, state.filterMid, loggedIn) {
        snapshotFlow {
            if (!visible.value || !loggedIn) return@snapshotFlow null
            val info = scrollStates.activeListState(state).layoutInfo
            val count = info.totalItemsCount
            val last = info.visibleItemsInfo.maxOfOrNull { it.index } ?: -1
            if (count > 0 && last >= 0 && last >= count - 2) last to count else null
        }.collect { trigger ->
            if (trigger != null && state.error == null) {
                state.loadMore(loggedIn)
            }
        }
    }

}

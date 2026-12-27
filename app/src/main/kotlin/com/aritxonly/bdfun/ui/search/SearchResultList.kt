package com.aritxonly.bdfun.ui

import com.aritxonly.teakui.chrome.TeakScrollContainer
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.aritxonly.bdfun.data.SearchUser
import com.aritxonly.bdfun.data.VideoItem
import com.aritxonly.bdfun.input.dismissImeOnScroll
import kotlinx.coroutines.flow.drop
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
internal fun SearchResultList(
    page: Int, presentation: SearchResultsPresentation,
    content: com.aritxonly.bdfun.feature.search.application.SearchUiState,
    onOpenVideo: (VideoItem) -> Unit, onOpenUser: (SearchUser) -> Unit,
    onLoadMore: () -> Unit = {},
    onLoadMoreUsers: () -> Unit = {},
    onLoadMoreLive: () -> Unit = {},
) {
    val wide = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp >= 600
    val pageColors = MiuixTheme.colorScheme
    val listState = presentation.listStates[page.coerceIn(0, presentation.listStates.lastIndex)]
    // 结果数量用 rememberUpdatedState 读最新值，否则 effect 会一直拿第一次的 20 条判断阈值。
    val resultsSize by androidx.compose.runtime.rememberUpdatedState(content.results.size)
    val liveSize by androidx.compose.runtime.rememberUpdatedState(content.live.rooms.size)
    val usersSize by androidx.compose.runtime.rememberUpdatedState(content.users.size)
    val loadMore by androidx.compose.runtime.rememberUpdatedState(onLoadMore)
    val loadMoreUsers by androidx.compose.runtime.rememberUpdatedState(onLoadMoreUsers)
    val loadMoreLive by androidx.compose.runtime.rememberUpdatedState(onLoadMoreLive)
    if (page == 0 || page == 1 || page == 4) {
        LaunchedEffect(listState, page) {
            snapshotFlow { listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1 }
                .drop(1)
                .collect { last ->
                    when (page) {
                        0 -> if (resultsSize > 0 && last >= resultsSize + 1 - 4) loadMore()
                        1 -> if (liveSize > 0 && last >= liveSize - 4) loadMoreLive()
                        4 -> if (usersSize > 0 && last >= usersSize - 4) loadMoreUsers()
                    }
                }
        }
    }
    val videoKeys = remember(content.results) { stableVideoKeys(content.results, "r") }
    TeakScrollContainer(listState, Modifier.fillMaxSize()) {
    LazyVerticalGrid(
        columns = if (wide) BoundedVideoGridCells(280.dp, 420.dp) else GridCells.Fixed(1),
        state = listState,
        modifier = Modifier.fillMaxSize().dismissImeOnScroll(),
        contentPadding = PaddingValues(
            start = 12.dp,
            end = 12.dp,
            // 顶栏 + Tab 栏 + 一点间距
            top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding() +
                HomeTopBarHeight + if (useSingleRowSearchResults()) 6.dp else 54.dp,
            bottom = 32.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
    ) {
        searchResultStatusItems(content, pageColors)
        when (page) {
            0 -> {
                popularSearchUserItems(content.popularUsers, onOpenUser, onOpenVideo)
                searchVideoResultItems(content, pageColors, onOpenVideo, precomputedKeys = videoKeys)
                searchVideoPageFooter(content, pageColors)
            }
            1 -> searchLiveResultItems(content, pageColors, onLoadMoreLive)
            2 -> searchPgcResultItems(content.pgc.bangumi, content, pageColors, "番剧")
            3 -> searchPgcResultItems(content.pgc.films, content, pageColors, "影视")
            else -> searchUserResultItems(content, pageColors, onOpenUser)
        }

    }
    }
}

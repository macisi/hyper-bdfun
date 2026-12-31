package com.aritxonly.bdfun.ui

import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.aritxonly.bdfun.data.SearchUser
import com.aritxonly.bdfun.feature.settings.presentation.SettingsBindings
import com.aritxonly.bdfun.data.VideoItem
import kotlinx.coroutines.launch

@Composable
internal fun SearchOverlay(
    settings: SettingsBindings,
    submitted: String?,
    /** 当前输入框里的词；未提交时用它拉搜索联想。 */
    query: String = "",
    reveal: Float,
    onPickKeyword: (String) -> Unit,
    onOpenVideo: (VideoItem) -> Unit,
    onOpenUser: (SearchUser) -> Unit,
    controllerFactory: () -> com.aritxonly.bdfun.feature.search.application.SearchStateHolder,
    modifier: Modifier = Modifier,
    /** 每次打开搜索页由入口递增；搜索首页据此把列表顶回顶部。 */
    landingEntry: SearchLandingEntry = SearchLandingEntry(),
    wideResultsBar: (@Composable (@Composable () -> Unit) -> Unit)? = null,
) {
    val controller = remember { controllerFactory() }
    val content by controller.state.collectAsStateWithLifecycle()
    val ui = remember(landingEntry.resetKey) { SearchPresentationStateHolder(settings.searchHistory) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    LaunchedEffect(Unit) { controller.loadHotKeywords(settings.showHotSearch) }
    LaunchedEffect(Unit) { controller.loadDiscovery(settings.showSearchDiscovery) }
    LaunchedEffect(query) { controller.suggest(query, null) }
    LaunchedEffect(submitted) { if (submitted == null) ui.filterOpen = false }
    val effectiveSubmitted = submitted ?: landingEntry.retainedSubmitted
    LaunchedEffect(effectiveSubmitted, ui.appliedFilters) {
        controller.search(effectiveSubmitted, ui.appliedFilters)
        if (effectiveSubmitted == null) {
            ui.tab = 0
            ui.filterOpen = false
        } else if (ui.tab == 1) {
            controller.ensureLiveRooms()
        }
    }
    LaunchedEffect(ui.tab, effectiveSubmitted) {
        if (effectiveSubmitted != null && ui.tab == 1) controller.ensureLiveRooms()
    }

    SearchRevealFrame(submitted, reveal, modifier) {
        SearchOverlayContent(settings, submitted, query, ui, content, onPickKeyword, onOpenVideo, onOpenUser,
            paging = SearchPagingActions(
                onLoadMore = { scope.launch { controller.loadMore() } },
                onLoadMoreUsers = { scope.launch { controller.loadMoreUsers() } },
                onLoadMoreLive = { scope.launch { controller.loadMoreLiveRooms() } },
            ),
            landingEntry = landingEntry,
            wideResultsBar = wideResultsBar)
    }
}

package com.aritxonly.bdfun

import com.aritxonly.bdfun.navigateToMessages
import com.aritxonly.bdfun.navigateToLogin
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import com.aritxonly.bdfun.feature.settings.presentation.SettingsBindings
import com.aritxonly.bdfun.ui.HomeTopBar
import com.aritxonly.bdfun.ui.HomeTopBarContent
import com.aritxonly.bdfun.ui.HomeTopBarSearch
import com.aritxonly.bdfun.ui.HomeTopBarActions
import com.aritxonly.bdfun.ui.HomeTopBarTabs
import com.aritxonly.bdfun.ui.rememberTeakHaptics

@Composable
internal fun MainHomeBarContent(
    settings: SettingsBindings,
    shell: MainShellState,
    bottomSearch: Boolean = false,
    resultActions: (@Composable () -> Unit)? = null,
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val keyboard = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
    val ui = shell.ui
    val channels = remember(settings.homeChannels, settings.homeChannelOrder) {
        com.aritxonly.bdfun.core.domain.HomeChannelPolicy.ordered(settings.homeChannels, settings.homeChannelOrder)
    }
    val channelOptions = remember(channels) { channels.map { it.title } }
    val channelIndex = channels.indexOfFirst { it.ordinal == ui.homeSection }.coerceAtLeast(0)
    val input = shell.searchInput(bottomSearch)
    val session = shell.feeds.session
    val haptics = rememberTeakHaptics()
    val tabs = if (bottomSearch) null else HomeTopBarTabs(
        options = channelOptions,
        selected = channelIndex,
        position = ui.homeSectionPosition,
        onSelect = { haptics.tabSwitch(); ui.homeSection = channels[it].ordinal },
    )
    // 搜索框里贴视频链接时直接跳视频；普通关键词才进入搜索结果。
    val submitWord = rememberSearchLinkSubmitter(context) { word ->
        settings.addSearchHistory(word)
        input.changeSubmitted(word)
        keyboard?.hide()
    }
    HomeTopBar(
        content = HomeTopBarContent(
            profile = session,
            unreadCount = shell.feeds.unreadMessageCount,
        ),
        search = HomeTopBarSearch(
            active = input.active,
            query = input.query,
            reveal = input.reveal,
            resultsVisible = input.active && input.submitted != null,
            autoFocus = !input.hadResults,
            focusRequested = if (bottomSearch) shell.bottom.searchFocusRequested else ui.searchFocusRequested,
        ),
        actions = rememberHomeTopBarActions(context, settings, shell, bottomSearch, input, haptics, submitWord),
        tabs = tabs,
        resultActions = resultActions,
        modifier = Modifier,
    )
}

@Composable
private fun rememberHomeTopBarActions(
    context: android.content.Context,
    settings: SettingsBindings,
    shell: MainShellState,
    bottomSearch: Boolean,
    input: MainSearchInput,
    haptics: com.aritxonly.bdfun.ui.TeakHaptics,
    submitWord: (String) -> Unit,
): HomeTopBarActions {
    val ui = shell.ui
    val session = shell.feeds.session
    val tabPagerState = shell.navigation.pager
    val appScope = shell.navigation.scope
    val searchChrome = shell.chrome.search
    return HomeTopBarActions(
        onQueryChange = {
            if (it != input.query && it.isNotEmpty()) haptics.searchInput()
            input.changeQuery(it)
        },
        onSubmitSearch = {
            val word = input.query.trim()
            if (word.isNotEmpty()) submitWord(word)
        },
        onCancelSearch = { shell.searchInput(bottomSearch).goBack() },
        onClearQuery = {
            if (input.query.isNotEmpty()) haptics.searchInput()
            input.changeQuery("")
        },
        onSearch = {
            if (!ui.showSearch) haptics.searchTap()
            searchChrome.reset()
            ui.showSearch = true
            input.changeQuery("")
            input.changeSubmitted(null)
        },
        onFocusRequestConsumed = {
            if (bottomSearch) shell.bottom.searchFocusRequested = false else ui.searchFocusRequested = false
        },
        onOpenSearchPage = {
            haptics.searchTap()
            openSearchEditor(shell, bottomSearch, input, settings.animationsEnabled)
        },
        onOpenMessages = { haptics.tap(); navigateToMessages(context) },
        onOpenProfile = {
            if (session == null && !(AppGraph.api.isLoggedIn &&
                (!AppGraph.session.resolved || AppGraph.session.refreshing))) navigateToLogin(context) else {
                ui.dynamicTabRequested = false
                ui.animateTab(appScope, tabPagerState, 2)
            }
        },
    )
}

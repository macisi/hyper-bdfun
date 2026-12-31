package com.aritxonly.bdfun

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import com.aritxonly.bdfun.feature.settings.presentation.SettingsBindings
import com.aritxonly.bdfun.ui.HomeTopBar
import com.aritxonly.bdfun.ui.HomeTopBarActions
import com.aritxonly.bdfun.ui.HomeTopBarContent
import com.aritxonly.bdfun.ui.HomeTopBarSearch
import com.aritxonly.bdfun.ui.HomeTopBarTabs
import com.aritxonly.bdfun.ui.TeakHaptics
import com.aritxonly.bdfun.ui.rememberTeakHaptics

@Composable
internal fun MainHomeBarContent(
    settings: SettingsBindings,
    shell: MainShellState,
    session: ShellSearchSession,
    reveal: Float = 1f,
    showTabs: Boolean = false,
    resultActions: (@Composable () -> Unit)? = null,
    dormant: Boolean = false,
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val keyboard = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
    val ui = shell.ui
    val channels = remember(shell.channels, settings.homeChannels, settings.homeChannelOrder) {
        shell.channels.ordered(settings.homeChannels, settings.homeChannelOrder)
    }
    val channelOptions = remember(channels) { channels.map { it.title } }
    val channelIndex = channels.indexOf(ui.homeChannel).coerceAtLeast(0)
    val haptics = rememberTeakHaptics()
    val tabs = if (showTabs) {
        HomeTopBarTabs(
            options = channelOptions,
            selected = channelIndex,
            position = ui.homeChannelPosition,
            onSelect = { haptics.tabSwitch(); ui.homeChannel = channels[it] },
        )
    } else null
    // 搜索框里贴视频链接时直接跳视频；普通关键词才进入搜索结果。
    val submitWord = rememberSearchLinkSubmitter(context) { word ->
        settings.addSearchHistory(word)
        session.submit(word)
        keyboard?.hide()
    }
    HomeTopBar(
        content = HomeTopBarContent(
            profile = shell.feeds.session,
            unreadCount = shell.feeds.unreadMessageCount,
        ),
        search = HomeTopBarSearch(
            active = session.active || dormant,
            query = session.query,
            reveal = reveal,
            resultsVisible = session.active && session.submitted != null,
            autoFocus = !session.hadResults,
            focusRequested = session.focusRequested,
            dormant = dormant,
        ),
        actions = rememberHomeTopBarActions(context, settings, shell, session, haptics, submitWord),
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
    session: ShellSearchSession,
    haptics: TeakHaptics,
    submitWord: (String) -> Unit,
): HomeTopBarActions {
    val ui = shell.ui
    val profile = shell.feeds.session
    val tabPagerState = shell.navigation.pager
    val appScope = shell.navigation.scope
    return HomeTopBarActions(
        onQueryChange = session::updateQuery,
        onSubmitSearch = {
            val word = session.query.trim()
            if (word.isNotEmpty()) submitWord(word)
        },
        onCancelSearch = session::goBack,
        onClearQuery = {
            if (session.query.isNotEmpty()) haptics.searchInput()
            session.clearQuery()
        },
        onSearch = {
            if (!session.active) haptics.searchTap()
            session.open()
        },
        onFocusRequestConsumed = session::consumeFocusRequest,
        onOpenSearchPage = {
            haptics.searchTap()
            session.openEditor(settings.animationsEnabled)
        },
        onOpenMessages = { haptics.tap(); navigateToMessages(context) },
        onOpenProfile = {
            if (profile == null && !(AppGraph.loginStatus.isLoggedIn() &&
                (!AppGraph.session.resolved || AppGraph.session.refreshing))
            ) {
                navigateToLogin(context)
            } else {
                ui.dynamicTabRequested = false
                ui.animateTab(appScope, tabPagerState, 2)
            }
        },
    )
}

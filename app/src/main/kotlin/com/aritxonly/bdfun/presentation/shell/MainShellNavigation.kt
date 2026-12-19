package com.aritxonly.bdfun

import com.aritxonly.bdfun.navigateToVideo
import androidx.compose.runtime.Composable
import com.aritxonly.teakui.AdaptiveDockItem
import com.aritxonly.bdfun.feature.settings.presentation.SettingsBindings
import com.aritxonly.bdfun.ui.rememberTeakHaptics
import kotlinx.coroutines.launch

@Composable
internal fun androidx.compose.foundation.layout.BoxScope.MainShellNavigation(settings: SettingsBindings, shell: MainShellState, dark: Boolean) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val ui = shell.ui
    val homeFeed = shell.feeds.home
    val tabPagerState = shell.navigation.pager
    val destinations = shell.navigation.destinations
    val tabItems = shell.navigation.items
    val appScope = shell.navigation.scope
    // 跨两页时 pager 还会经过中间页；松手的透镜应直接停在所选目的地。
    val selected = tabPagerState.targetPage
    val wideNavigation = shell.backdrops.wideNavigation
    val haptics = rememberTeakHaptics()
    val selectBarItem: (AdaptiveDockItem, Boolean) -> Unit = select@{ item, fromTap ->
        val index = destinations.indexOfFirst { it.key == item.key }.coerceAtLeast(0)
        val alreadySelected = index == tabPagerState.settledPage &&
            !tabPagerState.isScrollInProgress && !ui.tabTransitionInProgress
        if (!fromTap && alreadySelected) return@select
        haptics.tabSwitch()
        // 切页时先收掉长按形变菜单：它挂在主壳采样树外，不会随首页一起离开，
        // 留着会停在新页面上，锚点也还是旧卡片的位置。
        homeFeed.dismissMenu()
        AppGraph.dynamicFeedStateFor(ui.dynamicTab).dismissMenu()
        ui.dynamicTabRequested = fromTap && item.key == "dynamics"
        if (alreadySelected) {
            handleMainTabReselect(index, ui, shell, settings, appScope)
        } else {
            ui.animateTab(appScope, tabPagerState, index)
        }
    }
    MainBottomNavigation(
        settings, dark, wideNavigation, ui.showSearch, tabItems, destinations[selected].key,
        onBarItem = { selectBarItem(it, true) },
        onBarDrag = { selectBarItem(it, false) },
        onSearch = {
            haptics.searchTap()
            shell.bottom.open()
        },
        onBottomSearch = {
            if (!shell.bottom.showBottomSearch) {
                haptics.searchTap()
                shell.bottom.open()
            }
        },
        onOpenVideo = { navigateToVideo(context, it) },
    )

}

/** 再次点击当前底栏项：回顶或触发该页刷新；UP 页则静默刷新。 */
private fun handleMainTabReselect(
    index: Int,
    ui: MainShellUiStateHolder,
    shell: MainShellState,
    settings: SettingsBindings,
    appScope: kotlinx.coroutines.CoroutineScope,
) {
    val chrome = when (index) {
        0 -> when (ui.homeSection) {
            1 -> shell.chrome.live
            2 -> shell.chrome.popular
            3 -> shell.chrome.bangumi
            4 -> shell.chrome.cinema
            else -> shell.chrome.home
        }
        1 -> shell.chrome.dynamic
        else -> shell.chrome.mine
    }
    val scroll = chrome.scrollableState
    val refresh = index in 0..1 && com.aritxonly.bdfun.core.domain.TabClickPolicy.shouldRefresh(
        settings.tabClickRefresh, scroll != null && !scroll.canScrollBackward,
    )
    if (!refresh) {
        appScope.launch { scrollMainPageToTop(scroll) }
        return
    }
    when (index) {
        // 首页各段各有刷新入口，别让直播/番剧去刷推荐。
        0 -> when (ui.homeSection) {
            1 -> AppGraph.livePageState.requestRefresh()
            2 -> AppGraph.popularPageState.requestRefresh()
            3 -> AppGraph.bangumiPageState.requestRefresh()
            4 -> AppGraph.cinemaPageState.requestRefresh()
            0 -> shell.feeds.home.requestRefresh()
        }
        1 -> {
            val dynamic = shell.feeds.dynamic
            if (dynamic.filterMid != null) {
                // UP 页里的「再次点动态」：留在本页静默刷新，不触发下拉指示器。
                appScope.launch { dynamic.refresh(shell.feeds.session != null) }
            } else {
                ui.dynamicRefreshTick++
            }
        }
    }
}

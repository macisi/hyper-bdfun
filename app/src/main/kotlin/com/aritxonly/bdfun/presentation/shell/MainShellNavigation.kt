package com.aritxonly.bdfun

import androidx.compose.runtime.Composable
import com.aritxonly.bdfun.core.domain.TabClickPolicy
import com.aritxonly.bdfun.feature.settings.presentation.SettingsBindings
import com.aritxonly.bdfun.ui.rememberTeakHaptics
import com.aritxonly.teakui.AdaptiveDockItem
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

@Composable
internal fun androidx.compose.foundation.layout.BoxScope.MainShellNavigation(
    settings: SettingsBindings,
    shell: MainShellState,
    dark: Boolean,
) {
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
        onMainTabTransitionSideEffects(
            shell = shell,
            haptics = haptics,
            markDynamicRequested = fromTap && item.key == "dynamics",
        )
        if (alreadySelected) {
            handleMainTabReselect(index, ui, shell, settings, appScope)
        } else {
            ui.animateTab(appScope, tabPagerState, index)
        }
    }
    MainBottomNavigation(
        settings, dark, wideNavigation, shell.topSearch.active, tabItems, destinations[selected].key,
        onBarItem = { selectBarItem(it, true) },
        onBarDrag = { selectBarItem(it, false) },
        onSearch = {
            haptics.searchTap()
            shell.bottomSearch.open()
        },
        onBottomSearch = {
            if (!shell.bottomSearch.active || shell.bottomSearch.isClosing) {
                haptics.searchTap()
                shell.bottomSearch.open()
            }
        },
        onOpenVideo = { navigateToVideo(context, it) },
    )
}

/** 底部主页面切换共用副作用：触感反馈、收起悬停菜单并同步动态页访问标记。 */
internal fun onMainTabTransitionSideEffects(
    shell: MainShellState,
    haptics: com.aritxonly.bdfun.ui.TeakHaptics,
    markDynamicRequested: Boolean,
) {
    haptics.tabSwitch()
    // 切页时先收掉长按形变菜单：它挂在主壳采样树外，不会随首页一起离开，
    // 留着会停在新页面上，锚点也还是旧卡片的位置。
    shell.feeds.home.dismissMenu()
    shell.feeds.dynamic.dismissMenu()
    shell.ui.dynamicTabRequested = markDynamicRequested
}

/** 再次点击当前底栏项：回顶或触发该页刷新；UP 页则静默刷新。 */
private fun handleMainTabReselect(
    index: Int,
    ui: MainShellUiStateHolder,
    shell: MainShellState,
    settings: SettingsBindings,
    appScope: CoroutineScope,
) {
    val chrome = when (index) {
        0 -> shell.channels[ui.homeChannel].chrome
        1 -> shell.chrome.dynamic
        else -> shell.chrome.mine
    }
    val scroll = chrome.scrollableState
    val refresh = index in 0..1 && TabClickPolicy.shouldRefresh(
        settings.tabClickRefresh,
        scroll != null && !scroll.canScrollBackward,
    )
    if (!refresh) {
        appScope.launch { scrollMainPageToTop(scroll) }
        return
    }
    when (index) {
        0 -> shell.channels.requestRefresh(ui.homeChannel)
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

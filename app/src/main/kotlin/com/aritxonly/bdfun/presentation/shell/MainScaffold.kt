package com.aritxonly.bdfun

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.dp
import com.aritxonly.bdfun.core.domain.MainNavigationPolicy
import com.aritxonly.bdfun.feature.settings.presentation.SettingsBindings
import com.aritxonly.bdfun.ui.LocalPageChromeState
import com.aritxonly.bdfun.ui.ScrollTopButton
import com.aritxonly.bdfun.ui.rememberTeakHaptics
import com.aritxonly.bdfun.ui.showToast
import com.aritxonly.teakui.chrome.TeakChromeDefaults
import com.aritxonly.teakui.chrome.TeakPageSourceBox
import com.aritxonly.teakui.chrome.TeakRootLayerPage
import com.aritxonly.teakui.chrome.isWideFoldTopBar
import com.aritxonly.teakui.chrome.teakPageCapture
import com.aritxonly.teakui.navigation.TeakFloatingTabBarDefaults
import com.aritxonly.teakui.search.teakSearchUnderlay
import top.yukonga.miuix.kmp.blur.layerBackdrop

@Composable
internal fun MainScaffold(settings: SettingsBindings, shell: MainShellState, dark: Boolean, background: Color) {
    MainDockScrollScope(settings, shell) { modifier ->
        MainScaffoldContent(settings, shell, dark, background, modifier)
    }
}

@Composable
private fun MainScaffoldContent(
    settings: SettingsBindings,
    shell: MainShellState,
    dark: Boolean,
    background: Color,
    modifier: Modifier,
) {
    val ui = shell.ui
    val homeFeed = shell.feeds.home
    val tabPagerState = shell.navigation.pager
    val backdrop = shell.backdrops.main
    val wideNavigation = shell.backdrops.wideNavigation
    val floatingBottomSpacing = if (isWideFoldTopBar()) 0.dp else 4.dp
    androidx.activity.compose.ReportDrawnWhen {
        !homeFeed.loading || homeFeed.videos.isNotEmpty() || homeFeed.error != null
    }
    TeakRootLayerPage(
        backdrop = backdrop,
        modifier = modifier
            .fillMaxSize()
            .background(background),
    ) {
        val underlay = Modifier.mainSearchUnderlay(shell)
        Box(Modifier.fillMaxSize()) {
            // 录制正文已经上移和模糊后的画面，顶栏和屏幕正文使用同一份变换。
            val haptics = rememberTeakHaptics()
            val smallestWidthDp = LocalConfiguration.current.smallestScreenWidthDp
            val inDynamicUpMode = tabPagerState.settledPage == 1 &&
                shell.feeds.dynamic.filterMid != null
            val swipeMainTabs = MainNavigationPolicy.shouldSwipeSwitchMainTabs(
                settings.mainSwipeMode,
                smallestWidthDp,
            ) && !shell.isAnySearchActive && !inDynamicUpMode
            TeakPageSourceBox(
                modifier = Modifier
                    .fillMaxSize()
                    .teakPageCapture().layerBackdrop(backdrop)
                    .then(underlay),
            ) {
                MainTabPager(
                    pager = tabPagerState,
                    channels = shell.channels,
                    session = shell.feeds.session,
                    settings = settings,
                    dynamicRefreshTick = ui.dynamicRefreshTick,
                    mineList = shell.chrome.mineList,
                    home = HomeTabPagerBindings(
                        channel = ui.homeChannel,
                        interactive = !shell.topSearch.active,
                        onChannelChange = { ui.homeChannel = it },
                        onPositionChange = { ui.homeChannelPosition.floatValue = it },
                    ),
                    swipe = MainTabSwipeBindings(
                        enabled = swipeMainTabs,
                        onSwiped = { nextPage ->
                            onMainTabTransitionSideEffects(
                                shell = shell,
                                haptics = haptics,
                                markDynamicRequested = nextPage == 1,
                            )
                        },
                    ),
                    dynamic = DynamicTabPagerBindings(
                        tab = ui.dynamicTab, clickTick = ui.dynamicTabClickTick, searchVisible = shell.isAnySearchActive,
                        onTabChange = { ui.dynamicTab = it },
                        onPositionChange = { ui.dynamicTabPosition.floatValue = it },
                    ),
                    dynamicScrolls = shell.chrome.dynamicScrolls,
                    onDynamicUpProgress = { ui.dynamicUpProgress.floatValue = it },
                )
            }

            MainOverlayLayer(settings, shell, wideNavigation, floatingBottomSpacing, underlay)
        }
        // 点顶栏回顶：常开。画在顶栏之前（下面），搜索框 / 分段 / 图标照常优先拿到点击。
        MainStatusBarScrollToTop(shell)
        // 两个顶栏都挂在采集层之外：底栏搜索的一镜到底会把内容整体上移并模糊，
        // 顶栏只跟着缩放和淡出，不应该再跟着上下位移一次，否则会双重运动。
        val bands = HomeGlassSources(settings, shell)
        HomeChromeSource(bands?.top) { MainPagerChrome(settings, shell) }
        MainBottomNavigationHost(settings, shell, dark, bands?.bottom)
        MainBottomSearchLayer(settings, shell)
        // 菜单独立于玻璃采样层，绘制在底栏之上。
        HomeVideoMorphOverlay(homeFeed)
    }
}

@Composable
private fun MainOverlayLayer(
    settings: SettingsBindings,
    shell: MainShellState,
    wideNavigation: Boolean,
    floatingBottomSpacing: androidx.compose.ui.unit.Dp,
    underlay: Modifier,
) {
    val chrome = LocalPageChromeState.current
    val scrolled by remember(chrome) { derivedStateOf { chrome.scrolled } }
    // 空的覆盖层不需要全屏模糊，存在回顶按钮或顶栏搜索时才跟随正文。
    val overlayMotion = if (scrolled || shell.topSearch.active || shell.searchReveal > .01f) underlay else Modifier
    Box(Modifier.fillMaxSize().then(overlayMotion)) {
        ScrollTopButton(
            settings,
            bottomObstruction = if (shell.isAnySearchActive) 0.dp else
            TeakFloatingTabBarDefaults.CurrentHeight + when {
                wideNavigation -> MainWideNavigationEdgePadding
                settings.bottomBarRaise -> floatingBottomSpacing + TeakChromeDefaults.RaisedBottomBarExtra
                else -> floatingBottomSpacing
            },
        )
        MainSearchLayer(settings, shell, shell.topSearch, reveal = shell.searchReveal)
    }
}

@Composable
private fun androidx.compose.foundation.layout.BoxScope.MainBottomNavigationHost(
    settings: SettingsBindings,
    shell: MainShellState,
    dark: Boolean,
    band: top.yukonga.miuix.kmp.blur.LayerBackdrop?,
) {
    Box(Modifier.fillMaxSize().graphicsLayer {
        val progress = shell.bottomMotion.tabBarProgress.value
        translationY = 96.dp.toPx() * progress
        scaleX = 1f - 0.4f * progress
        scaleY = scaleX
        alpha = 1f - progress
    }) {
        HomeChromeSource(band) { MainShellNavigation(settings, shell, dark) }
    }
}

@Composable
private fun HomeVideoMorphOverlay(homeFeed: com.aritxonly.bdfun.feature.home.presentation.HomeFeedState) {
    val menuContext = androidx.compose.ui.platform.LocalContext.current
    val menuScope = androidx.compose.runtime.rememberCoroutineScope()
    com.aritxonly.bdfun.feature.home.presentation.HomeVideoMorphHost(
        homeFeed,
        onOpenWeb = { com.aritxonly.bdfun.openInAppWebPage(menuContext, it) },
        onSaveCover = { video -> com.aritxonly.bdfun.ui.saveVideoCover(menuContext, menuScope, video.cover) },
    ) {
        menuContext.showToast(it)
    }
}

@Composable
private fun Modifier.mainSearchUnderlay(shell: MainShellState): Modifier = teakSearchUnderlay(
    progress = { shell.bottomMotion.progress.value },
    alpha = { shell.bottomMotion.underlayAlpha.value },
    blurProgress = { shell.bottomMotion.blurProgress.value },
)

@Composable
private fun androidx.compose.foundation.layout.BoxScope.MainPagerChrome(
    settings: SettingsBindings,
    shell: MainShellState,
) {
    val pager = shell.navigation.pager
    val pageFloat = remember(pager) {
        { (pager.position).coerceAtLeast(0f) }
    }
    MainHomeChrome(settings, shell, pageFloat)
    MainMineChrome(shell, pageFloat)
    MainFeedChrome(shell, pageFloat)
}

/**
 * 点顶栏回顶：取当前可见页自己的滚动容器（搜索页用搜索列表的状态）。
 * 只铺状态栏 + 顶栏高度，并且画在顶栏按钮之前，点击优先级不变。
 */
@Composable
private fun MainStatusBarScrollToTop(shell: MainShellState) {
    val ui = shell.ui
    val page = shell.navigation.pager.currentPage
    // 动态页进入 UP 页后，原分类顶栏已经让位，肩膀以下就是头像行：
    // 回顶的点击区只能留在状态栏里，不然会把头像的点击吃掉。
    val upPage = page == 1 && AppGraph.dynamicFeedStateFor(ui.dynamicTab).filterMid != null
    com.aritxonly.teakui.chrome.TeakStatusBarScrollToTop(
        pageState = when {
            shell.topSearch.active -> shell.chrome.search
            page == 1 -> shell.chrome.dynamic
            page == 2 -> shell.chrome.mine
            else -> shell.channels[ui.homeChannel].chrome
        },
        belowStatusBar = if (upPage) 0.dp else TeakChromeDefaults.TopBarHeight,
    )
}

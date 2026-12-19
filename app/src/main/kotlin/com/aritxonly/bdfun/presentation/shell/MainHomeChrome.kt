package com.aritxonly.bdfun

import androidx.compose.runtime.Composable
import com.aritxonly.bdfun.feature.settings.presentation.SettingsBindings

@Composable
internal fun androidx.compose.foundation.layout.BoxScope.MainHomeChrome(
    settings: SettingsBindings,
    shell: MainShellState,
    pageFloat: () -> Float,
) {
    val ui = shell.ui
    // 推荐 / 直播 / 热门 / 番剧 / 影视 各自一份滚动进度，但顶栏和搜索过渡是同一份实现。
    val activeChrome = when (ui.homeSection) {
        1 -> shell.chrome.live
        2 -> shell.chrome.popular
        3 -> shell.chrome.bangumi
        4 -> shell.chrome.cinema
        else -> shell.chrome.home
    }
    if (!(ui.showSearch && (ui.searchSubmitted != null || ui.searchReturnTarget != null) && com.aritxonly.bdfun.ui.useSingleRowSearchResults())) {
        MainTopBarChrome(
            shell = shell,
            pageIndex = 0,
            pageFloat = pageFloat,
            surface = activeChrome,
        ) {
            MainHomeBarContent(settings, shell)
        }
    }
}

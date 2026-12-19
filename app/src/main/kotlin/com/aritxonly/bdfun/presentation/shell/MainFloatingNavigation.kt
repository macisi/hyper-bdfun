package com.aritxonly.bdfun

import com.aritxonly.teakui.chrome.TeakChromeDefaults
import com.aritxonly.teakui.chrome.isWideFoldTopBar

import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import com.aritxonly.teakui.navigation.TeakFloatingTabBarDefaults
import com.aritxonly.teakui.AdaptiveDockItem
import com.aritxonly.bdfun.feature.settings.presentation.SettingsBindings
import com.aritxonly.teakui.interaction.blockTouches

@Composable
internal fun androidx.compose.foundation.layout.BoxScope.MainFloatingNavigation(
    settings: SettingsBindings, tabItems: List<AdaptiveDockItem>, selectedKey: String,
    onBarItem: (AdaptiveDockItem) -> Unit, onBarDrag: (AdaptiveDockItem) -> Unit,
    visual: MainBottomNavigationVisual, onBottomSearch: () -> Unit,
    onOpenVideo: (com.aritxonly.bdfun.core.model.video.VideoItem) -> Unit,
) {
    val wideFold = isWideFoldTopBar()
    val bottomSpacing = if (wideFold) 0.dp else 4.dp
    val maximumDockWidth = TeakFloatingTabBarDefaults.maximumDockWidth(tabItems.size) +
        TeakFloatingTabBarDefaults.Height + TeakFloatingTabBarDefaults.DetachedSpacing +
        TeakFloatingTabBarDefaults.DockHorizontalPadding * 2
    Column(
        modifier = Modifier
            .align(Alignment.BottomCenter)
            .fillMaxWidth()
            .graphicsLayer { alpha = visual.tabBarAlpha }
            .blockTouches(visual.tabBarCovered)
            .navigationBarsPadding()
            .padding(
                start = if (wideFold) 12.dp else 16.dp,
                top = 12.dp,
                end = if (wideFold) 12.dp else 16.dp,
                bottom = if (settings.bottomBarRaise) {
                    bottomSpacing + TeakChromeDefaults.RaisedBottomBarExtra
                } else {
                    bottomSpacing
                },
            ),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        androidx.compose.runtime.CompositionLocalProvider(
            com.aritxonly.teakui.LocalAdaptiveDockHeight provides TeakFloatingTabBarDefaults.CurrentHeight,
        ) {
            com.aritxonly.teakui.AdaptiveDock(
                items = tabItems, selectedKey = selectedKey,
                onSelect = { key -> tabItems.firstOrNull { it.key == key }?.let(onBarItem) },
                onDragSelect = { key -> tabItems.firstOrNull { it.key == key }?.let(onBarDrag) },
                modifier = Modifier.wrapContentWidth().widthIn(max = maximumDockWidth).fillMaxWidth()
                    .padding(horizontal = TeakFloatingTabBarDefaults.DockHorizontalPadding)
                    .homePortraitHold(tabItems.size, TeakFloatingTabBarDefaults.CurrentHeight +
                        TeakFloatingTabBarDefaults.DetachedSpacing, !visual.tabBarCovered),
                selectedColor = visual.barSelectedColor,
                action = { MainDockStack(settings, visual, onBottomSearch, onOpenVideo) },
            )
        }
    }
}

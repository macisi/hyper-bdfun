package com.aritxonly.bdfun

import com.aritxonly.teakui.icons.AdaptiveTeakUIIcons.Companion.current as teakIcons
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import com.aritxonly.bdfun.core.domain.MainNavigationPolicy
import com.aritxonly.bdfun.core.domain.MainNavigationPolicy.WideDockAlignment
import com.aritxonly.bdfun.core.model.video.VideoItem
import com.aritxonly.bdfun.feature.settings.presentation.SettingsBindings
import com.aritxonly.bdfun.ui.BackgroundPlayDisc
import com.aritxonly.teakui.interaction.blockTouches
import com.aritxonly.teakui.systemMaterial
import com.aritxonly.teakui.material.TeakGlassIconButton
import com.aritxonly.teakui.navigation.TeakFloatingTabBarDefaults
import com.aritxonly.teakui.AdaptiveDockItem

internal val MainWideNavigationEdgePadding = 20.dp

@Composable
internal fun androidx.compose.foundation.layout.BoxScope.MainWideNavigation(
    settings: SettingsBindings, tabItems: List<AdaptiveDockItem>, selectedKey: String,
    onBarItem: (AdaptiveDockItem) -> Unit, onBarDrag: (AdaptiveDockItem) -> Unit,
    visual: MainBottomNavigationVisual,
    onSearch: () -> Unit, onOpenVideo: (VideoItem) -> Unit,
) {
    val alignment = MainNavigationPolicy.resolveWideDockAlignment(settings.wideDockAlignment)
    val hostModifier = Modifier
        .align(Alignment.BottomCenter)
        .fillMaxWidth()
        // 停靠项和独立按钮一起避让平板任务栏，保留原有设计间距。
        .navigationBarsPadding()
        .padding(MainWideNavigationEdgePadding)
        .graphicsLayer { alpha = visual.tabBarAlpha }
        .blockTouches(visual.tabBarCovered)
    when (alignment) {
        WideDockAlignment.Center -> BoxWithConstraints(modifier = hostModifier) {
            val dockMaxWidth = (maxWidth - (TeakFloatingTabBarDefaults.CurrentHeight + 16.dp) * 2)
                .coerceIn(180.dp, TeakFloatingTabBarDefaults.MaximumWidth)
            WideDockBar(
                tabItems = tabItems,
                selectedKey = selectedKey,
                onBarItem = onBarItem,
                onBarDrag = onBarDrag,
                visual = visual,
                modifier = Modifier.align(Alignment.Center),
                maxWidth = dockMaxWidth,
            )
            WideSearchAndDisc(
                settings = settings,
                visual = visual,
                onSearch = onSearch,
                onOpenVideo = onOpenVideo,
                modifier = Modifier.align(Alignment.CenterEnd),
            )
        }

        WideDockAlignment.End -> Row(
            modifier = hostModifier,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Spacer(Modifier.weight(1f))
            WideSearchAndDisc(settings, visual, onSearch, onOpenVideo)
            WideDockBar(tabItems, selectedKey, onBarItem, onBarDrag, visual)
        }

        WideDockAlignment.Start -> Row(
            modifier = hostModifier,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            WideDockBar(tabItems, selectedKey, onBarItem, onBarDrag, visual)
            Spacer(Modifier.weight(1f))
            WideSearchAndDisc(settings, visual, onSearch, onOpenVideo)
        }
    }
}

@Composable
private fun WideDockBar(
    tabItems: List<AdaptiveDockItem>,
    selectedKey: String,
    onBarItem: (AdaptiveDockItem) -> Unit,
    onBarDrag: (AdaptiveDockItem) -> Unit,
    visual: MainBottomNavigationVisual,
    modifier: Modifier = Modifier,
    maxWidth: androidx.compose.ui.unit.Dp = TeakFloatingTabBarDefaults.MaximumWidth,
) {
    androidx.compose.runtime.CompositionLocalProvider(
        com.aritxonly.teakui.LocalAdaptiveDockHeight provides TeakFloatingTabBarDefaults.CurrentHeight,
    ) {
        com.aritxonly.teakui.AdaptiveDock(
            tabItems,
            selectedKey,
            { key -> tabItems.firstOrNull { it.key == key }?.let(onBarItem) },
            onDragSelect = { key -> tabItems.firstOrNull { it.key == key }?.let(onBarDrag) },
            modifier = modifier
                .widthIn(max = maxWidth)
                .homePortraitHold(tabItems.size, enabled = !visual.tabBarCovered),
            selectedColor = visual.barSelectedColor,
        )
    }
}

@Composable
private fun WideSearchAndDisc(
    settings: SettingsBindings,
    visual: MainBottomNavigationVisual,
    onSearch: () -> Unit,
    onOpenVideo: (VideoItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    val discAboveSearch = visual.discWide
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        TeakGlassIconButton(
            onClick = onSearch,
            size = TeakFloatingTabBarDefaults.CurrentHeight,
            modifier = Modifier.systemMaterial(interactive = true),
        ) {
            androidx.compose.material3.Icon(
                teakIcons.Search,
                contentDescription = "搜索",
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(TeakFloatingTabBarDefaults.DetachedIconSize),
            )
        }
        if (visual.discWide) {
            val liftAboveSearch = if (discAboveSearch) {
                TeakFloatingTabBarDefaults.Height + 8.dp
            } else {
                0.dp
            }
            BackgroundPlayDisc(
                settings = settings,
                dependencies = AppGraph.discDependencies,
                modifier = Modifier.graphicsLayer {
                    alpha = visual.discSlot
                    translationX = (1f - visual.discSlot) * 70.dp.toPx()
                    translationY = -liftAboveSearch.toPx()
                },
                size = TeakFloatingTabBarDefaults.Height,
            ) { onOpenVideo(it) }
        }
    }
}

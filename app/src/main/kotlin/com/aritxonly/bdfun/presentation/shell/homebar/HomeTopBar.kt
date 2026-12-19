package com.aritxonly.bdfun.ui

import com.aritxonly.teakui.TeakTopBarSurface

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.aritxonly.teakui.material.TeakGlassRecipes
import com.aritxonly.teakui.material.LocalTeakBackdrop
import com.aritxonly.teakui.material.LocalTeakMaterialSpec
import com.aritxonly.teakui.TeakSegmentedBar

val HomeTopBarHeight: Dp = 64.dp

@Composable
internal fun HomeTopBar(
    content: HomeTopBarContent,
    search: HomeTopBarSearch,
    actions: HomeTopBarActions,
    tabs: HomeTopBarTabs? = null,
    resultActions: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val windowSize = androidx.compose.ui.platform.LocalWindowInfo.current.containerSize
    val density = androidx.compose.ui.platform.LocalDensity.current
    val wide = with(density) { windowSize.width.toDp() >= 600.dp }
    val searchWidth = with(density) { (windowSize.width.toDp() * 0.45f).coerceIn(280.dp, 480.dp) }
    val advancedMaterial = LocalTeakMaterialSpec.current
    val recipe = TeakGlassRecipes.floatingNavigation(advancedMaterial.fineTuning)
    val backdrop = LocalTeakBackdrop.current
    val searchInteraction = remember { MutableInteractionSource() }
    val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()

    val material = remember(wide, searchWidth, recipe, backdrop, searchInteraction) {
        HomeTopBarMaterial(wide, searchWidth, recipe, backdrop, searchInteraction)
    }
    if (resultActions != null) {
        HomeTopBarSearchRow(content, search, actions, material, resultActions)
        return
    }
    val visibleTabs = tabs.takeUnless { search.active }
    TeakTopBarSurface(modifier = modifier.fillMaxWidth().height(HomeTopBarHeight + statusBarTop)) {
        Column(modifier = Modifier.fillMaxWidth().statusBarsPadding()) {
            if (search.active) {
                HomeTopBarSearchRow(content, search, actions, material)
            } else if (wide && visibleTabs != null) {
                HomeTopBarWideTabsRow(content, search, actions, visibleTabs, material)
            } else {
                HomeTopBarMainRow(content, search, actions, visibleTabs, material, wide)
            }
        }
    }
}

/** 横屏：分段条相对整行真正居中，不再被左右图标宽度带偏。 */
@Composable
private fun HomeTopBarWideTabsRow(
    content: HomeTopBarContent, search: HomeTopBarSearch, actions: HomeTopBarActions,
    tabs: HomeTopBarTabs, material: HomeTopBarMaterial,
) {
    Box(
        modifier = Modifier.fillMaxWidth()
            .height(HomeTopBarHeight)
            .padding(horizontal = 12.dp, vertical = 6.dp),
    ) {
        Box(Modifier.align(Alignment.CenterStart)) {
            HomeTopBarLeft(content, search, actions)
        }
        TeakSegmentedBar(
            options = tabs.options,
            scrollable = androidx.compose.ui.platform.LocalConfiguration.current.smallestScreenWidthDp < 600,
            maxVisibleItems = 3,
            selected = tabs.selected.coerceIn(0, tabs.options.lastIndex),
            itemWidth = 64.dp,
            onSelect = tabs.onSelect,
            position = tabs.position,
            modifier = Modifier.align(Alignment.Center),
        )
        Box(Modifier.align(Alignment.CenterEnd)) {
            HomeTopBarRight(content, search, actions, material)
        }
    }
}

@Composable
private fun HomeTopBarMainRow(
    content: HomeTopBarContent, search: HomeTopBarSearch, actions: HomeTopBarActions,
    tabs: HomeTopBarTabs?, material: HomeTopBarMaterial, wide: Boolean,
) {
    Row(
        modifier = Modifier.fillMaxWidth()
            .height(HomeTopBarHeight)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        HomeTopBarLeft(content, search, actions)
        Spacer(Modifier.width(10.dp))
        if (tabs != null) {
            // HyperOS 4：首页不再有顶部搜索框，中间位置让给和动态页同款的分段控件。
            // 用居中容器而不是 weight，避免左右图标宽度变化时 tab 跟着抖。
            Box(
                modifier = Modifier.weight(1f),
                contentAlignment = Alignment.Center,
            ) {
                TeakSegmentedBar(
                    options = tabs.options,
                    scrollable = androidx.compose.ui.platform.LocalConfiguration.current.smallestScreenWidthDp < 600,
                    maxVisibleItems = 3,
                    selected = tabs.selected.coerceIn(0, tabs.options.lastIndex),
                    itemWidth = 64.dp,
                    onSelect = tabs.onSelect,
                    position = tabs.position,
                )
            }
        } else if (wide) {
            // 横屏搜索页：搜索框相对整行居中，不再贴左/靠右。
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    HomeSearchSurface(search, actions, material)
                }
            }
        } else {
            HomeSearchSurface(search, actions, material)
        }
        Spacer(Modifier.width(10.dp))
        HomeTopBarRight(content, search, actions, material)
    }
}

@Composable
private fun HomeTopBarSearchRow(
    content: HomeTopBarContent, search: HomeTopBarSearch,
    actions: HomeTopBarActions, material: HomeTopBarMaterial,
    resultActions: (@Composable () -> Unit)? = null,
) {
    Row(Modifier.fillMaxWidth().height(HomeTopBarHeight).padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically) {
        HomeTopBarLeft(content, search, actions)
        Spacer(Modifier.width(10.dp))
        HomeSearchSurface(search, actions, material)
        if (resultActions != null) {
            Spacer(Modifier.width(12.dp))
            Box(Modifier.weight(1f)) { resultActions() }
        }
    }
}

package com.aritxonly.teakui.adapter

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.RowScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import com.aritxonly.teakui.chrome.TeakPageScrollState
import com.aritxonly.teakui.chrome.TeakRootBar
import com.aritxonly.teakui.chrome.TeakRootTransition

/** 页面的滚动、搜索和插槽是公共契约。标题归属、系统栏留白及表面材质由主题实现。 */
@ThemeImplementation
interface TopBarRenderer : OverlayTopBarMaterialRenderer {
    val toolMaterialFollowsScroll: Boolean get() = true
    @Composable fun progressiveTopBarLayers(): ProgressiveTopBarLayers
    @Composable fun ProvideTopBar(title: String?, pageState: TeakPageScrollState, pinned: Boolean, content: @Composable () -> Unit)
    @Composable fun TopBar(bar: TeakRootBar, pageState: TeakPageScrollState, transition: TeakRootTransition, modifier: Modifier)
    @Composable fun ActionTopBar(modifier: Modifier, actions: @Composable RowScope.() -> Unit)
    @Composable fun TopBarSurface(modifier: Modifier, content: @Composable BoxScope.() -> Unit)
    @Composable fun PinnedTopBarHeight(preferred: Dp): Dp
    @Composable fun OverlayTitleInset(): Dp
    /** 原生顶栏接管列表标题时，绘制占位并返回 true。 */
    @Composable fun TitlePlaceholder(title: String, subtitle: String?, modifier: Modifier): Boolean
}

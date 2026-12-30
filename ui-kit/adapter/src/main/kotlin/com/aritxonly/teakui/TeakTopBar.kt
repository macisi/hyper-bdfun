@file:OptIn(com.aritxonly.teakui.adapter.ThemeImplementation::class)

package com.aritxonly.teakui

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.RowScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import com.aritxonly.teakui.adapter.LocalThemeAdapter
import com.aritxonly.teakui.chrome.*

/** 独立标题栏也使用页面脚手架的主题实现。 */
@Composable
fun TeakTopBar(title: String, modifier: Modifier = Modifier, onBack: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {}) {
    TeakTopBar(TeakRootBar(title, onBack ?: {}, showBack = onBack != null,
        titleAlwaysVisible = true, slots = TeakRootBarSlots(actions = actions)), modifier = modifier)
}

@Composable
fun TeakTopBar(bar: TeakRootBar, pageState: TeakPageScrollState = LocalTeakPageScrollState.current,
    transition: TeakRootTransition = TeakRootTransition(), modifier: Modifier = Modifier) {
    if (!bar.show) return
    val progress = (bar.materialProgress ?: pageState.materialProgress).coerceIn(0f, 1f)
    val layer = if (transition.topBarAlpha < 0.999f) modifier.graphicsLayer {
        alpha = transition.topBarAlpha.coerceIn(0f, 1f)
    } else modifier
    CompositionLocalProvider(LocalTopBarScrollProgress provides progress * bar.blurFraction.coerceIn(0f, 1f)) {
        LocalThemeAdapter.current.TopBar(bar, pageState, transition, layer)
    }
}

@Composable
fun TeakActionTopBar(modifier: Modifier = Modifier, actions: @Composable RowScope.() -> Unit) =
    LocalThemeAdapter.current.ActionTopBar(modifier, actions)

@Composable
fun TeakTopBarSurface(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) =
    LocalThemeAdapter.current.TopBarSurface(modifier, content)

@Composable
fun teakPinnedTitleBarHeight(preferred: Dp = Dp.Unspecified): Dp = LocalThemeAdapter.current.PinnedTopBarHeight(preferred)

@Composable
fun teakOverlayTitleBarInset(): Dp = LocalThemeAdapter.current.OverlayTitleInset()

/** 当原生标题栏已经绘制该标题时保留占位，否则显示页面提供的标题内容。 */
@Composable
fun TeakPageTitle(title: String, subtitle: String? = null, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    if (!LocalThemeAdapter.current.TitlePlaceholder(title, subtitle, modifier)) content()
}

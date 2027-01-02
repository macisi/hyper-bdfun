package com.aritxonly.teakui.hyper

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import com.aritxonly.teakui.material.LocalTopBarOverlayAlpha
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.isSpecified
import com.aritxonly.teakui.adapter.ThemeImplementation
import com.aritxonly.teakui.adapter.TopBarRenderer
import com.aritxonly.teakui.chrome.*
import com.aritxonly.teakui.theme.TeakUiStyle
import top.yukonga.miuix.kmp.basic.TopAppBarDefaults
import top.yukonga.miuix.kmp.theme.MiuixTheme

@OptIn(ThemeImplementation::class)
internal object HyperTopBars : TopBarRenderer {
    @Composable override fun progressiveTopBarLayers() = HyperProgressiveTopBar

    @Composable
    override fun BoxScope.OverlayTopBarMaterial(
        baseColor: Color?, dark: Boolean?,
        fallback: @Composable BoxScope.() -> Unit,
        content: @Composable BoxScope.() -> Unit,
    ) {
        fallback()
        content()
    }

    @Composable
    override fun ProvideTopBar(title: String?, pageState: TeakPageScrollState, pinned: Boolean, content: @Composable () -> Unit) = content()

    @Composable
    override fun TitlePlaceholder(title: String, subtitle: String?, modifier: Modifier) = false

    @Composable
    override fun TopBar(bar: TeakRootBar, pageState: TeakPageScrollState, transition: TeakRootTransition, modifier: Modifier) {
        val wide = isWideFoldTopBar()
        Box(modifier) {
            TeakStatusBarScrollToTop(pageState, belowStatusBar = if (wide) 0.dp else TeakChromeDefaults.TopBarHeight)
            ProgressiveTopBarMaterial {
                if (!wide && bar.title != null) CompactTitles(bar, pageState, transition)
                if (wide && bar.title != null) WideBar(bar, transition) else Overlay(bar, pageState, transition)
            }
        }
    }

    @Composable
    override fun ActionTopBar(modifier: Modifier, actions: @Composable RowScope.() -> Unit) =
        AdaptiveMiuixTopAppBar(title = "", modifier = modifier, color = Color.Transparent, actions = actions)

    @Composable
    override fun TopBarSurface(modifier: Modifier, content: @Composable BoxScope.() -> Unit) =
        Box(modifier) { HyperTopBarBackground(TeakUiStyle.isClassic); content() }

    @Composable
    override fun PinnedTopBarHeight(preferred: Dp): Dp = when {
        preferred.isSpecified -> preferred
        isWideFoldTopBar() -> TopAppBarDefaults.CollapsedHeight
        else -> TeakChromeDefaults.TopOverlayHeight
    }

    @Composable override fun OverlayTitleInset(): Dp = 0.dp
}

@Composable
private fun CompactTitles(bar: TeakRootBar, state: TeakPageScrollState, transition: TeakRootTransition) {
    val title = bar.title ?: return
    val small: @Composable () -> Unit = {
        TeakTopBar(title, state.collapse, Modifier.searchMotion(transition, incoming = false),
            titleAlwaysVisible = bar.titleAlwaysVisible)
    }
    if (!TeakUiStyle.isClassic && HasTeakTitleForeground()) {
        Layout(content = { TeakLargeTitleForeground(state, transition); small() }) { children, constraints ->
            val loose = constraints.copy(minHeight = 0)
            val smallTitle = children.lastOrNull()?.measure(loose) ?: return@Layout layout(0, 0) {}
            val largeTitle = if (children.size >= 2) children[0].measure(loose) else null
            // 前景大标题可以画到顶栏之外；背景材质只量取小标题的高度。
            layout(smallTitle.width, smallTitle.height) {
                largeTitle?.placeRelative(0, 0)
                smallTitle.placeRelative(0, 0)
            }
        }
    } else small()
    transition.searchTitle?.let { search ->
        val settled = transition.searchTitleProgress >= 0.999f
        TeakTopBar(search, if (settled) state.collapse else 0f, Modifier.searchMotion(transition, incoming = true),
            barBlurFraction = 0f, titleAlwaysVisible = bar.titleAlwaysVisible && settled)
    }
}

@Composable
private fun WideBar(bar: TeakRootBar, transition: TeakRootTransition) {
    WideFoldTopAppBar(title = bar.title.orEmpty(), overlayTitle = transition.searchTitle,
        overlayTitleProgress = transition.searchTitleProgress, titleColor = bar.glyphColor ?: MiuixTheme.colorScheme.onSurface,
        navigationIcon = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (bar.showBack) TeakGlassBackButton(onClick = bar.onBack, glyphColor = bar.glyphColor)
                bar.slots.leading(this)
            }
        },
        actions = { Box(content = bar.slots.center); bar.slots.actions(this) })
}

@Composable
private fun Overlay(bar: TeakRootBar, state: TeakPageScrollState, transition: TeakRootTransition) {
    val back = bar.onBack.takeIf { bar.showBack }
    val revealed = bar.backRevealed ?: state.backRevealed
    val latest = rememberUpdatedState(transition)
    val outgoing = remember { { latest.value.overlayAlpha(incoming = false) } }
    CompositionLocalProvider(LocalTopBarOverlayAlpha provides outgoing) {
        TeakTopOverlay(revealed = TeakUiStyle.isClassic || revealed, onBack = back, light = bar.backRevealed == false,
            glyphColor = bar.glyphColor, leading = bar.slots.leading, center = bar.slots.center, trailing = bar.slots.actions,
            modifier = Modifier.searchMotion(transition, incoming = false))
    }
    if (transition.searchTitle != null) {
        val incoming = remember { { latest.value.overlayAlpha(incoming = true) } }
        CompositionLocalProvider(LocalTopBarOverlayAlpha provides incoming) {
            TeakTopOverlay(revealed = revealed, onBack = back, light = bar.backRevealed == false, glyphColor = bar.glyphColor,
                modifier = Modifier.searchMotion(transition, incoming = true))
        }
    }
}

private fun TeakRootTransition.overlayProgress() = maxOf(progress, contentSearchProgress()).coerceIn(0f, 1f)

private fun TeakRootTransition.overlayAlpha(incoming: Boolean, p: Float = overlayProgress()): Float =
    if (incoming) p * p else (1f - p) * (1f - p)

private fun Modifier.searchMotion(transition: TeakRootTransition, incoming: Boolean) = graphicsLayer {
    val p = transition.overlayProgress()
    val scale = if (incoming) 1f else 1f - 0.1f * p
    scaleX = scale
    scaleY = scale
    translationY = if (incoming) 14.dp.toPx() * (1f - p) else 0f
    transformOrigin = TransformOrigin(0.5f, 0.35f)
    alpha = transition.overlayAlpha(incoming, p)
}

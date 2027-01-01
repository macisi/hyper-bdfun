@file:OptIn(com.aritxonly.teakui.adapter.ThemeImplementation::class)

package com.aritxonly.teakui.chrome

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.aritxonly.teakui.adapter.LocalThemeAdapter
import com.aritxonly.teakui.interaction.blockTouches
import com.aritxonly.teakui.material.LocalTeakBackdrop
import com.aritxonly.teakui.search.teakSearchUnderlay
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop

class TeakRootOverlays(
    val content: @Composable BoxScope.() -> Unit = {},
    val menu: @Composable BoxScope.() -> Unit = {},
    val top: @Composable BoxScope.() -> Unit = {},
)

/** 保持正文录层和各浮层的绘制次序，让业务页面共享同一根页面契约。 */
@Composable
fun TeakRootPage(
    bar: TeakRootBar, transition: TeakRootTransition, overlays: TeakRootOverlays,
    pageState: TeakPageScrollState, contentModifier: Modifier = Modifier,
    backgroundColor: Color = MaterialTheme.colorScheme.background, limitContentWidth: Boolean = true,
    modifier: Modifier = Modifier, captureContentBackdrop: Boolean = true, content: @Composable () -> Unit,
) {
    TeakRootPageLayout(bar, transition, overlays, pageState, contentModifier, backgroundColor, limitContentWidth,
        modifier, background = {}, content = content, captureContentBackdrop = captureContentBackdrop)
}

@Composable
internal fun TeakRootPageLayout(
    bar: TeakRootBar, transition: TeakRootTransition, overlays: TeakRootOverlays, pageState: TeakPageScrollState,
    contentModifier: Modifier, backgroundColor: Color, limitContentWidth: Boolean, modifier: Modifier,
    background: @Composable () -> Unit, content: @Composable () -> Unit,
    captureContentBackdrop: Boolean = true,
) {
    val wide = isWideFoldTopBar()
    val backdrop = rememberLayerBackdrop(backgroundColor = backgroundColor)
    com.aritxonly.teakui.modal.RegisterAdvancedMaterialModalBackdrop(backdrop)
    val largeTitleState = remember { TeakLargeTitleAnchorState() }
    CompositionLocalProvider(
        LocalTeakBackdrop provides backdrop,
        LocalTeakPageScrollState provides pageState,
        LocalTeakClassicChrome provides com.aritxonly.teakui.theme.TeakUiStyle.isClassic,
        LocalTeakLargeTitleAnchor provides largeTitleState,
    ) {
        LocalThemeAdapter.current.ProvideTopBar(bar.title.takeIf { bar.show }, pageState, wide || bar.titleAlwaysVisible) {
            TeakRootLayerPage(
                backdrop = backdrop,
                modifier = modifier
                    .fillMaxSize()
                    .background(backgroundColor),
            ) {
                TeakPageSourceBox(
                    modifier = Modifier
                        .fillMaxSize()
                        .then(
                            if (captureContentBackdrop) Modifier.teakPageCapture().layerBackdrop(backdrop)
                            else Modifier,
                        )
                        .teakSearchUnderlay(transition.progress, transition.alpha, transition.blur)
                        .then(if (transition.progress > 0.001f) Modifier.blockTouches(true) else Modifier),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .then(contentModifier),
                    ) {
                        background()
                        if (bar.title != null && limitContentWidth) {
                            TeakScrollContainer(pageState.scrollableState, Modifier.fillMaxSize(), content = content)
                        } else content()
                        // 大标题已移到顶栏前景层绘制（不进入 backdrop 录制），避免被顶栏渐进模糊二次模糊。
                    }
                }
                Box(Modifier.fillMaxSize(), content = overlays.content)
                if (bar.show) {
                    val pageTransition = transition.copy(contentSearchProgress = {
                        maxOf(transition.contentSearchProgress(), largeTitleState.searchUnderlayProgress.floatValue)
                    })
                    com.aritxonly.teakui.TeakTopBar(bar, pageState, pageTransition)
                } else TeakStatusBarScrollToTop(pageState)
                Box(Modifier.fillMaxSize(), content = overlays.menu)
                Box(Modifier.fillMaxSize(), content = overlays.top)
            }
        }
    }
}

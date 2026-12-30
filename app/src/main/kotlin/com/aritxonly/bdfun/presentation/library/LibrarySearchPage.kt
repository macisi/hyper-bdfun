package com.aritxonly.bdfun.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import com.aritxonly.bdfun.feature.library.application.LibrarySearchState
import com.aritxonly.teakui.chrome.LocalTeakPageScrollState
import com.aritxonly.teakui.chrome.TeakPageSourceBox
import com.aritxonly.teakui.chrome.TeakRootLayerPage
import com.aritxonly.teakui.chrome.rememberTeakPageScrollState
import com.aritxonly.teakui.chrome.teakPageCapture
import com.aritxonly.teakui.interaction.blockTouches
import com.aritxonly.teakui.material.LocalTeakBackdrop
import com.aritxonly.teakui.search.teakSearchForeground
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.theme.MiuixTheme

private val SearchBarHeight = HomeTopBarHeight

/** 媒体库搜索页：状态由 [LibrarySession] 统一持有，退场即清零。 */
@Composable
internal fun LibrarySearchPage(
    content: LibrarySearchContent,
    state: LibrarySearchState,
    actions: LibrarySearchActions,
    windowAlpha: Float,
    maskAlpha: Float,
    contentAlpha: Float,
    rise: Float,
) {
    val colors = MiuixTheme.colorScheme
    val pageAlpha = windowAlpha.coerceIn(0f, 1f)
    val mask = maskAlpha.coerceIn(0f, 1f)
    val statusTop = rememberStatusBarTop()
    val scrollState = rememberTeakPageScrollState()
    val backdrop = rememberLayerBackdrop {
        drawRect(colors.background)
        drawContent()
    }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer { alpha = pageAlpha },
    ) {
        Box(Modifier.matchParentSize().background(colors.background.copy(alpha = mask)))
        Box(Modifier.matchParentSize().blockTouches(true))
        TeakRootLayerPage(
            backdrop = backdrop,
            modifier = Modifier
                .fillMaxSize()
                .teakSearchForeground({ rise }, { contentAlpha }),
        ) {
            CompositionLocalProvider(
                LocalTeakBackdrop provides backdrop,
                LocalTeakPageScrollState provides scrollState,
            ) {
                TeakPageSourceBox(Modifier.fillMaxSize().teakPageCapture().layerBackdrop(backdrop)) {
                    if (!state.committed) {
                        SearchLanding(
                            history = content.history,
                            hot = emptyList(),
                            discovery = emptyList(),
                            query = state.draft,
                            suggestions = emptyList(),
                            onPickKeyword = actions.onChooseHistory,
                            onClearHistory = actions.onClearHistory,
                            style = SearchLandingStyle(
                                topContentPadding = SearchBarHeight,
                                flatHistory = true,
                                roomyHistory = true,
                            ),
                        )
                    } else {
                        LibrarySearchResults(content, actions, topInset = statusTop + SearchBarHeight + 6.dp)
                    }
                }
                FloatingStatusBarChrome(
                    scrollProgress = scrollState.materialProgress,
                    modifier = Modifier.align(Alignment.TopCenter),
                ) {
                    LibrarySearchHeader(content.title, state, actions)
                }
            }
        }
    }
}

package com.aritxonly.bdfun

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import com.aritxonly.bdfun.feature.settings.presentation.SettingsBindings
import com.aritxonly.bdfun.ui.LocalSearchEditTransition
import com.aritxonly.bdfun.ui.LocalSearchPageBackdrop
import com.aritxonly.bdfun.ui.SearchLandingEntry
import com.aritxonly.bdfun.ui.SearchOverlay
import com.aritxonly.bdfun.ui.useSingleRowSearchResults
import com.aritxonly.teakui.chrome.LocalTeakPageScrollState
import com.aritxonly.teakui.chrome.LocalTopBarScrollProgress
import com.aritxonly.teakui.chrome.TeakPageSourceBox
import com.aritxonly.teakui.material.LocalTeakBackdrop
import top.yukonga.miuix.kmp.blur.layerBackdrop

@Composable
internal fun MainSearchLayer(
    settings: SettingsBindings,
    shell: MainShellState,
    session: ShellSearchSession,
    reveal: Float = 1f,
    keepComposed: Boolean = false,
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val keyboard = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
    val searchChrome = shell.chrome.search
    val searchBackdrop = shell.backdrops.search
    val pickKeyword = rememberSearchLinkSubmitter(context) { word ->
        session.updateQuery(word)
        settings.addSearchHistory(word)
        session.submit(word)
        keyboard?.hide()
    }
    LaunchedEffect(session.active) {
        if (!session.active) session.resetEditTransition()
    }
    // 搜索页：搜索框保持不动，下面整块换成纯白页（搜索记录 + 热搜 / 结果）
    if (keepComposed || session.active || reveal > 0.01f) {
        // 搜索页复刻首页结构：内容先录进 searchBackdrop，
        // 顶栏的渐变模糊和筛选菜单都采样同一块。
        TeakPageSourceBox(
            modifier = Modifier
                .fillMaxSize()
                .layerBackdrop(searchBackdrop),
        ) {
            CompositionLocalProvider(
                LocalTeakBackdrop provides null,
                LocalTeakPageScrollState provides searchChrome,
                LocalTopBarScrollProgress provides searchChrome.materialProgress,
                LocalSearchPageBackdrop provides searchBackdrop,
                LocalSearchEditTransition provides session.editTransition,
            ) {
                SearchOverlay(
                    settings = settings,
                    wideResultsBar = if (useSingleRowSearchResults()) {
                        { trailing ->
                            MainHomeBarContent(
                                settings = settings,
                                shell = shell,
                                session = session,
                                reveal = reveal,
                                showTabs = false,
                                resultActions = trailing,
                                dormant = keepComposed && !session.active,
                            )
                        }
                    } else null,
                    controllerFactory = shell.searchFactory,
                    submitted = session.submitted,
                    reveal = reveal,
                    query = session.query,
                    onPickKeyword = pickKeyword,
                    onOpenVideo = { navigateToVideo(context, it) },
                    onOpenUser = { navigateToSpace(context, it.mid) },
                    landingEntry = SearchLandingEntry(
                        resetKey = session.openSeq,
                        retainedSubmitted = session.returnTarget?.second,
                    ),
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
    }
}

package com.aritxonly.bdfun

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import com.aritxonly.bdfun.feature.settings.presentation.SettingsBindings
import com.aritxonly.bdfun.ui.BottomSearchFrame
import com.aritxonly.bdfun.ui.BottomSearchTransition
import com.aritxonly.bdfun.ui.FloatingStatusBarChrome
import com.aritxonly.bdfun.ui.useSingleRowSearchResults
import com.aritxonly.teakui.chrome.LocalTopBarScrollProgress
import com.aritxonly.teakui.chrome.TeakPageMaterialFrom
import com.aritxonly.teakui.material.LocalTeakBackdrop

@Composable
internal fun MainBottomSearchLayer(settings: SettingsBindings, shell: MainShellState) {
    val session = shell.bottomSearch
    val motion = shell.bottomMotion
    val visible by remember(session) { derivedStateOf { session.overlayVisible } }
    // 只复用实际打开过的落地页。隐藏期间不放置、不绘制，输入框禁用。
    val sessionMid = shell.feeds.session?.mid
    LaunchedEffect(session, sessionMid, visible) {
        session.syncSearchPageRetention(visible, sessionMid)
    }
    if (!visible && !session.retainsSearchPage) return
    Layout(
        content = {
            val transition = remember(motion) {
                BottomSearchTransition(
                    { motion.progress.value },
                    { motion.windowAlpha.value },
                    { motion.maskAlpha.value },
                    { motion.contentAlpha.value },
                )
            }
            BottomSearchFrame(transition) {
                Box(Modifier.fillMaxSize()) {
                    MainSearchLayer(settings, shell, session, reveal = 1f, keepComposed = true)
                    CompositionLocalProvider(
                        LocalTeakBackdrop provides shell.backdrops.search,
                        LocalTopBarScrollProgress provides shell.chrome.search.materialProgress,
                    ) {
                        if (!(session.hasResultContext && useSingleRowSearchResults())) {
                            TeakPageMaterialFrom(shell.backdrops.search) {
                                FloatingStatusBarChrome(scrollProgress = shell.chrome.search.materialProgress) {
                                    MainHomeBarContent(
                                        settings = settings,
                                        shell = shell,
                                        session = session,
                                        reveal = 1f,
                                        showTabs = false,
                                        dormant = !session.active,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        modifier = Modifier.fillMaxSize(),
    ) { children, constraints ->
        val page = children.single().measure(constraints)
        layout(page.width, page.height) { if (visible) page.place(0, 0) }
    }
}

package com.aritxonly.bdfun

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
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
    if (session.overlayVisible) {
        BottomSearchFrame(
            BottomSearchTransition(
                motion.progress.value,
                motion.windowAlpha.value,
                motion.maskAlpha.value,
                motion.contentAlpha.value,
            ),
        ) {
            Box(Modifier.fillMaxSize()) {
                MainSearchLayer(settings, shell, session, reveal = 1f)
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
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

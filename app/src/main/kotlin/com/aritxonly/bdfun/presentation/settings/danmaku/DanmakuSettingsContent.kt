package com.aritxonly.bdfun.ui

import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.runtime.getValue
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.aritxonly.bdfun.core.model.video.DanmakuItem
import com.aritxonly.bdfun.design.LocalHyperSheetTitle
import com.aritxonly.bdfun.feature.settings.presentation.SettingsBindings
import com.aritxonly.bdfun.feature.settings.presentation.LocalSettingsBindings
import com.aritxonly.bdfun.feature.settings.application.*

internal class DanmakuPanelRuntime(
    val settings: SettingsBindings, val controller: DanmakuPanelStateHolder,
    val ui: DanmakuPanelUiState, val fullscreen: Boolean, val onInteract: () -> Unit, val items: List<DanmakuItem>,
    val liveMode: Boolean,
    val showTitle: Boolean = true,
)

@Composable
fun DanmakuSettingsContent(fullscreen: Boolean, onInteract: () -> Unit,
    danmakuItems: List<DanmakuItem> = emptyList(), modifier: Modifier = Modifier, liveMode: Boolean = false,
    showTitle: Boolean = LocalHyperSheetTitle.current != "弹幕设置",
    videoTools: @Composable () -> Unit = {},
) {
    val settings = LocalSettingsBindings.current
    val controller = remember(settings) { DanmakuPanelStateHolder(settings.repository.danmaku) }
    val ui by controller.state.collectAsStateWithLifecycle()
    val runtime = DanmakuPanelRuntime(settings, controller, ui, fullscreen, onInteract, danmakuItems, liveMode, showTitle)
    Column(modifier = modifier.fillMaxWidth().navigationBarsPadding()) {
        DanmakuPanelSliders(runtime)
        Spacer(Modifier.height(8.dp))
        DanmakuPanelFilters(runtime)
        Spacer(Modifier.height(8.dp))
        DanmakuPanelTools(runtime)
        videoTools()
        Spacer(Modifier.height(8.dp))
        DanmakuPanelReset(runtime)
        Spacer(Modifier.height(16.dp))
    }
}

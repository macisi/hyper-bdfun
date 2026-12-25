package com.aritxonly.bdfun.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.aritxonly.bdfun.core.model.settings.SettingValue
import com.aritxonly.bdfun.feature.settings.application.IndexedSettingsStateHolder
import com.aritxonly.teakui.chrome.TrackTeakPageScroll
import com.aritxonly.teakui.chrome.TeakLargeTitle
import com.aritxonly.teakui.chrome.centeredListWidth
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
internal fun SettingsAboutContent(session: SettingsBrowserSession, values: Map<String, SettingValue>,
    runtime: SettingsPageRuntime, controller: IndexedSettingsStateHolder, modifier: Modifier) {
    val category = session.selected ?: return
    val scroll = rememberScrollState()
    if (!session.navigation.searching) TrackTeakPageScroll(scroll)
    // 参考 HyperIsland：光晕在 389dp 的滚动距离内淡出。
    val distance = with(LocalDensity.current) { 389.dp.toPx() }
    val progress by remember(scroll, distance) { derivedStateOf { (scroll.value / distance).coerceIn(0f, 1f) } }
    Box(modifier) {
        SettingsAboutFloatingBackground(Modifier.matchParentSize(), { 1f - progress }, runtime.settings.animationsEnabled)
        Column(Modifier.fillMaxSize().centeredListWidth().verticalScroll(scroll).padding(settingsListPadding())) {
            key(MiuixTheme.colorScheme.onBackground) { TeakLargeTitle(category.name) }
            category.groups.forEach { group ->
                SettingsIndexedGroup(group, session, values, runtime, controller,
                    containerAlpha = .5f + progress * .5f, topSpacing = com.aritxonly.teakui.theme.TeakUiStyle.design.contentInset(12.dp))
            }
        }
    }
}

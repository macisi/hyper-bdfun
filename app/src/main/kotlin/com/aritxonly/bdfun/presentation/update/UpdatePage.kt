/* Adapted from Deadliner (MIT), Copyright (c) 2024 Aritx Zhou.
 * See docs/SETTINGS_DEADLINER_PROVENANCE.md. */
package com.aritxonly.bdfun.presentation.update

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aritxonly.bdfun.core.domain.update.*
import com.aritxonly.bdfun.feature.update.application.UpdateUiState
import com.aritxonly.teakui.chrome.TrackTeakPageScroll
import com.aritxonly.teakui.material.TeakTextAction
import com.aritxonly.teakui.teakContainerShape
import top.yukonga.miuix.kmp.basic.HorizontalDivider
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

data class UpdatePageActions(
    val onCheck: () -> Unit,
    val onDownload: () -> Unit,
    val onRetryDirect: () -> Unit,
    val onCancelDownload: () -> Unit,
    val onInstall: () -> Unit,
    val onSelectDownloadMode: (UpdateDownloadMode) -> Unit,
    val onHistory: () -> Unit,
    val onBrowser: (String) -> Unit,
    val onAutoCheckUpdateChange: (Boolean) -> Unit = {},
)

@Composable
fun UpdatePage(
    current: String,
    state: UpdateUiState,
    download: UpdateDownloadState,
    actions: UpdatePageActions,
    animationsEnabled: Boolean = true,
    autoCheckUpdate: Boolean = true,
) {
    AnimatedContent(
        targetState = state.history,
        modifier = Modifier.fillMaxSize(),
        transitionSpec = {
            if (animationsEnabled) {
                val direction = if (targetState) 1 else -1
                (fadeIn(tween(220)) + slideInHorizontally(tween(260)) { direction * it / 10 }) togetherWith
                    (fadeOut(tween(160)) + slideOutHorizontally(tween(260)) { -direction * it / 10 })
            } else EnterTransition.None togetherWith ExitTransition.None
        },
        label = "updateChangelogNavigation",
    ) { showLogs ->
        if (showLogs) com.aritxonly.bdfun.ui.ChangelogContent(state.releases, state.checking, state.error, actions.onCheck)
        else UpdateCheckContent(current, state, download, actions, autoCheckUpdate)
    }
}

@Composable
private fun UpdateCheckContent(
    current: String,
    state: UpdateUiState,
    download: UpdateDownloadState,
    actions: UpdatePageActions,
    autoCheckUpdate: Boolean,
) {
    val scroll = rememberScrollState()
    TrackTeakPageScroll(scroll)
    val cleanCurrent = current.removeSuffix("-debug")
    Column(Modifier.fillMaxSize().background(MiuixTheme.colorScheme.surface)) {
        // 操作区随进度和字号增长，滚动区只占它上方剩余的高度。
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(scroll)
                .padding(horizontal = 24.dp)
                .padding(top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + 64.dp, bottom = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            UpdateVersionHeader(cleanCurrent, state)
            if (state.forced) {
                ForceUpdateBanner(state.forceMessage.ifBlank { DEFAULT_FORCE_UPDATE_MESSAGE })
            }
            if (state.release != null) {
                UpdateDownloadModeBar(
                    selected = state.downloadMode,
                    enabled = download !is UpdateDownloadState.Downloading &&
                        download !is UpdateDownloadState.Probing &&
                        download !is UpdateDownloadState.Verifying,
                    onSelect = actions.onSelectDownloadMode,
                )
                UpdateNotesCard(state.release, cleanCurrent, isNew = true, onBrowser = actions.onBrowser)
                TeakTextAction(text = "查看全部更新日志", onClick = actions.onHistory, accent = true)
            } else if (state.error != null) {
                Text(state.error, color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
            } else if (!state.checking) {
                if (state.currentRelease != null) {
                    UpdateNotesCard(state.currentRelease, cleanCurrent, isNew = false, onBrowser = actions.onBrowser)
                } else {
                    Text("当前版本暂无更新日志", color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
                }
            }
            if (!state.forced) {
                AutoCheckUpdateToggleCard(autoCheckUpdate, actions.onAutoCheckUpdateChange)
            }
        }
        UpdateBottomActions(state, download, actions)
    }
}

@Composable
private fun ForceUpdateBanner(message: String) {
    val colors = MiuixTheme.colorScheme
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.error.copy(alpha = 0.12f), teakContainerShape(16.dp))
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text("此版本需要强制更新", color = colors.error, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
        Text(message, color = colors.onSurface, fontSize = 13.sp)
    }
}

@Composable
private fun AutoCheckUpdateToggleCard(checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    val colors = MiuixTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.surfaceContainer, teakContainerShape(18.dp))
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text("启动时自动检查更新", color = colors.onSurface, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            Text(
                "每 4 小时最多自动检查一次；关闭后仅存在强制更新时提醒",
                color = colors.onSurfaceVariantSummary,
                fontSize = 12.sp,
            )
        }
        top.yukonga.miuix.kmp.basic.Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun UpdateNotesCard(release: UpdateRelease, current: String, isNew: Boolean, onBrowser: (String) -> Unit) {
    val lines = remember(release.notes) { releaseNoteLines(release.notes) }
    val badge = when {
        isNew -> " · 新版本"
        release.version.name == current -> " · 当前版本"
        else -> ""
    }
    Column(
        Modifier.fillMaxWidth().background(MiuixTheme.colorScheme.surfaceContainer, teakContainerShape(20.dp))
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(release.version.name + badge, modifier = Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
            if (release.page.isNotBlank()) {
                TeakTextAction(text = "发布页", onClick = { onBrowser(release.page) }, accent = true, compact = true)
            }
        }
        SelectionContainer {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (lines.isEmpty()) Text("此版本暂无更新日志") else lines.forEach { Text(it) }
            }
        }
    }
}

@Composable
private fun UpdateBottomActions(
    state: UpdateUiState,
    download: UpdateDownloadState,
    actions: UpdatePageActions,
) {
    HorizontalDivider(thickness = .5.dp, color = MiuixTheme.colorScheme.dividerLine)
    Column(
        Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 24.dp)
            .padding(top = 12.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        UpdateDownloadProgressBanner(download)
        if (state.release != null) {
            UpdateReleaseActionRow(state.release, download, actions)
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                UpdateActionButton(
                    label = if (state.checking) "正在检查…" else "检查更新",
                    onClick = actions.onCheck,
                    enabled = !state.checking,
                    primary = true,
                    modifier = Modifier.weight(1f),
                )
                UpdateActionButton("更新日志", actions.onHistory, Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun UpdateVersionHeader(current: String, state: UpdateUiState) {
    val colors = MiuixTheme.colorScheme
    Column(
        Modifier.fillMaxWidth().padding(top = 36.dp, bottom = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            "HyperBili",
            fontSize = 48.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            color = colors.onSurface,
            modifier = Modifier.padding(top = 12.dp, bottom = 6.dp),
        )
        Text("生于澎湃，回归视频", fontSize = 14.sp, color = colors.onSurfaceVariantSummary, textAlign = TextAlign.Center)
        Spacer(Modifier.height(18.dp))
        Text(
            state.release?.version?.name ?: current,
            fontSize = 16.sp,
            color = colors.onSurfaceVariantSummary,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(10.dp))
        Text(
            when {
                state.checking -> "正在检查更新…"
                state.error != null -> "检查更新失败"
                state.release != null -> "发现新版本 · 当前版本 $current"
                state.checked -> "已是最新版本"
                else -> "检查更新"
            },
            fontSize = 13.sp,
            color = colors.onSurfaceVariantSummary,
            textAlign = TextAlign.Center,
        )
        if (state.sourceLabel.isNotBlank() && state.checked && state.error == null) {
            Spacer(Modifier.height(4.dp))
            Text(
                "更新通道：${state.sourceLabel}",
                fontSize = 12.sp,
                color = colors.onSurfaceVariantSummary.copy(alpha = 0.72f),
                textAlign = TextAlign.Center,
            )
        }
    }
}

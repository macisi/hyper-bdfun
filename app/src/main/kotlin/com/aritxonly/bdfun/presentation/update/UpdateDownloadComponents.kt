package com.aritxonly.bdfun.presentation.update

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aritxonly.bdfun.core.domain.update.UpdateDownloadMode
import com.aritxonly.bdfun.core.domain.update.UpdateDownloadState
import com.aritxonly.bdfun.core.domain.update.UpdateRelease
import com.aritxonly.teakui.material.TeakSlotButton
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.LinearProgressIndicator
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme
import java.util.Locale

@Composable
internal fun UpdateDownloadModeBar(
    selected: UpdateDownloadMode,
    enabled: Boolean,
    onSelect: (UpdateDownloadMode) -> Unit,
) {
    val colors = MiuixTheme.colorScheme
    Row(
        modifier = Modifier.background(colors.surfaceContainer, CircleShape).padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        DownloadModeChip(
            label = "国内加速",
            selected = selected == UpdateDownloadMode.AUTO_ACCELERATE,
            enabled = enabled,
            onClick = { onSelect(UpdateDownloadMode.AUTO_ACCELERATE) },
        )
        DownloadModeChip(
            label = "GitHub 直连",
            selected = selected == UpdateDownloadMode.DIRECT_GITHUB,
            enabled = enabled,
            onClick = { onSelect(UpdateDownloadMode.DIRECT_GITHUB) },
        )
    }
}

@Composable
private fun DownloadModeChip(label: String, selected: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val colors = MiuixTheme.colorScheme
    val bg = if (selected) colors.primary.copy(alpha = 0.16f) else colors.surfaceContainer
    val textColor = if (selected) colors.primary else colors.onSurfaceVariantSummary
    Box(
        modifier = Modifier
            .clip(CircleShape)
            .background(bg)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 7.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            fontSize = 13.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = textColor,
        )
    }
}

@Composable
internal fun UpdateDownloadProgressBanner(download: UpdateDownloadState) {
    val summaryColor = MiuixTheme.colorScheme.onSurfaceVariantSummary
    when (download) {
        UpdateDownloadState.Idle -> Unit
        is UpdateDownloadState.Probing -> {
            Text("正在测速优选 ${download.candidateCount} 条下载线路…", fontSize = 13.sp, color = summaryColor)
            LinearProgressIndicator(Modifier.fillMaxWidth(), progress = null)
        }
        is UpdateDownloadState.Downloading -> {
            Text("${download.sourceLabel} · ${formatDownloadProgress(download)}", fontSize = 13.sp, color = summaryColor)
            LinearProgressIndicator(Modifier.fillMaxWidth(), progress = download.progress)
        }
        is UpdateDownloadState.Verifying -> {
            Text("正在校验安装包完整性（SHA-256）…", fontSize = 13.sp, color = summaryColor)
            LinearProgressIndicator(Modifier.fillMaxWidth(), progress = null)
        }
        is UpdateDownloadState.ReadyToInstall -> {
            val tag = if (download.verifiedSha256) "SHA-256 校验通过" else "已完成下载"
            Text("${download.sourceLabel} · $tag", fontSize = 13.sp, color = MiuixTheme.colorScheme.primary)
        }
        is UpdateDownloadState.Failed -> {
            Text(download.message, fontSize = 13.sp, color = MiuixTheme.colorScheme.onSurface)
        }
    }
}

@Composable
internal fun UpdateReleaseActionRow(
    release: UpdateRelease,
    download: UpdateDownloadState,
    actions: UpdatePageActions,
) {
    when (download) {
        is UpdateDownloadState.Probing,
        is UpdateDownloadState.Downloading,
        is UpdateDownloadState.Verifying,
        -> UpdateActionButton("取消下载", actions.onCancelDownload, Modifier.fillMaxWidth())

        is UpdateDownloadState.ReadyToInstall -> UpdateActionButton(
            "立即安装 ${download.version}", actions.onInstall, Modifier.fillMaxWidth(), primary = true,
        )

        is UpdateDownloadState.Failed -> Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            UpdateActionButton("重试下载", actions.onDownload, Modifier.weight(1f), primary = true)
            val alternative = if (download.canRetryDirect) "GitHub 直连" else "浏览器打开"
            val onAlternative = if (download.canRetryDirect) actions.onRetryDirect else { { actions.onBrowser(release.page) } }
            UpdateActionButton(alternative, onAlternative, Modifier.weight(1f))
        }

        UpdateDownloadState.Idle -> {
            val sizeText = release.apkSize?.let { " (${formatMegabytes(it)})" }.orEmpty()
            UpdateActionButton(
                label = if (release.apk != null) "下载更新$sizeText" else "此版本暂无 APK",
                onClick = actions.onDownload,
                modifier = Modifier.fillMaxWidth(),
                primary = true,
                enabled = release.apk != null,
            )
        }
    }
}

@Composable
internal fun UpdateActionButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    primary: Boolean = false,
    enabled: Boolean = true,
) {
    val theme = MiuixTheme.colorScheme
    val colors = ButtonDefaults.buttonColors(
        color = if (primary) theme.primary else theme.surfaceContainerHigh,
        contentColor = if (primary) theme.onPrimary else theme.onSurfaceContainerHigh,
        disabledColor = theme.surfaceContainerHigh,
        disabledContentColor = theme.onSurfaceVariantSummary,
    )
    TeakSlotButton(
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
        cornerRadius = 24.dp,
        minWidth = 0.dp,
        minHeight = 48.dp,
        insideMargin = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
        colors = colors,
    ) {
        Text(label, color = if (enabled) colors.contentColor else colors.disabledContentColor, textAlign = TextAlign.Center)
    }
}

private fun formatDownloadProgress(state: UpdateDownloadState.Downloading): String {
    val done = formatMegabytes(state.downloadedBytes)
    val total = state.totalBytes?.takeIf { it > 0L }?.let(::formatMegabytes)
    val pct = state.progress?.let { "${(it * 100f).toInt()}%" }
    val base = when {
        total != null && pct != null -> "$done / $total ($pct)"
        total != null -> "$done / $total"
        else -> done
    }
    val speed = state.speedBytesPerSec.takeIf { it > 0L }?.let(::formatSpeed)
    return if (speed != null) "$base · $speed" else base
}

private fun formatSpeed(bytesPerSec: Long): String = when {
    bytesPerSec >= 1024L * 1024L -> String.format(Locale.US, "%.1f\u00a0MB/s", bytesPerSec / (1024.0 * 1024.0))
    else -> "${(bytesPerSec / 1024L).coerceAtLeast(1L)}\u00a0KB/s"
}

private fun formatMegabytes(bytes: Long): String =
    String.format(Locale.US, "%.1f\u00a0MB", bytes.coerceAtLeast(0L) / (1024.0 * 1024.0))

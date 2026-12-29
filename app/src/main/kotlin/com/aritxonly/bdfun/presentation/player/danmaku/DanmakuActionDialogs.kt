package com.aritxonly.bdfun.ui

import com.aritxonly.teakui.interaction.teakDismissKeyboardOnBlank

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import com.aritxonly.teakui.material.TeakSlotButton
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.theme.MiuixTheme
import com.aritxonly.bdfun.core.domain.DanmakuReportReason
import com.aritxonly.bdfun.core.model.video.DanmakuItem
import com.aritxonly.bdfun.design.HyperWindowDialog
import com.aritxonly.teakui.TeakDialogActions

@Composable
internal fun DanmakuReportDialog(
    item: DanmakuItem, onDismiss: () -> Unit,
    send: suspend (DanmakuReportReason, String) -> Boolean,
) {
    var reason by remember(item) { mutableStateOf<DanmakuReportReason?>(null) }
    var content by remember(item) { mutableStateOf("") }
    var busy by remember(item) { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val configuration = LocalConfiguration.current
    val layout = remember(configuration.orientation, configuration.screenWidthDp, configuration.screenHeightDp) {
        danmakuReportLayout(
            landscape = configuration.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE,
            screenWidthDp = configuration.screenWidthDp,
            screenHeightDp = configuration.screenHeightDp,
        )
    }
    HyperWindowDialog(
        show = true,
        title = "举报弹幕",
        summary = null,
        onDismissRequest = { if (!busy) onDismiss() },
        insideMargin = androidx.compose.ui.unit.DpSize(16.dp, if (layout.compactButtons) 12.dp else 16.dp),
    ) {
        Column(
            Modifier.fillMaxWidth()
                .then(if (layout.compactButtons) Modifier.heightIn(max = (configuration.screenHeightDp - 120).coerceAtLeast(90).dp) else Modifier)
                .teakDismissKeyboardOnBlank(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Column(
                Modifier.weight(1f, fill = false).fillMaxWidth()
                    .then(layout.maxContentHeightDp?.let { Modifier.heightIn(max = it.dp) } ?: Modifier)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    item.text,
                    modifier = Modifier.fillMaxWidth(),
                    color = MiuixTheme.colorScheme.onBackground,
                    maxLines = layout.summaryMaxLines,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                    fontSize = 13.sp,
                )
                DanmakuReportReasonList(
                    selected = reason,
                    onSelect = { reason = it },
                    layout = layout,
                    otherVisible = reason == DanmakuReportReason.Other,
                    content = content,
                    onContentChange = { content = it },
                )
            }
            DanmakuReportDialogActions(
                cancelEnabled = !busy,
                submitEnabled = !busy && reason != null &&
                    (reason != DanmakuReportReason.Other || content.isNotBlank()),
                onCancel = onDismiss,
                onSubmit = {
                    val chosen = reason ?: return@DanmakuReportDialogActions
                    busy = true
                    scope.launch {
                        try { if (send(chosen, content.trim())) onDismiss() }
                        finally { busy = false }
                    }
                },
            )
        }
    }
}

@Composable
private fun DanmakuReportReasonList(
    selected: DanmakuReportReason?,
    onSelect: (DanmakuReportReason) -> Unit,
    layout: DanmakuReportLayout,
    otherVisible: Boolean,
    content: String,
    onContentChange: (String) -> Unit,
) {
    val colors = MiuixTheme.colorScheme
    val secondaryColors = ButtonDefaults.buttonColors()
    val primaryColors = ButtonDefaults.buttonColorsPrimary()
    Column(
        Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(if (layout.compactButtons) 4.dp else 6.dp),
    ) {
        DanmakuReportReason.entries.chunked(layout.columns).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                row.forEach { option ->
                    val isSelected = selected == option
                    val chipColors = if (isSelected) primaryColors else secondaryColors
                    TeakSlotButton(
                        onClick = { onSelect(option) },
                        colors = chipColors,
                        modifier = Modifier.weight(1f).heightIn(min = if (layout.compactButtons) 35.dp else 42.dp),
                        minHeight = if (layout.compactButtons) 35.dp else 42.dp,
                        insideMargin = if (layout.compactButtons) {
                            PaddingValues(horizontal = 6.dp, vertical = 4.dp)
                        } else {
                            PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                        },
                    ) {
                        Text(
                            if (isSelected) "✓ ${option.title}" else option.title,
                            color = chipColors.contentColor,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            fontSize = if (layout.compactButtons) 12.sp else 13.sp,
                        )
                    }
                }
                repeat(layout.columns - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
        if (otherVisible) {
            BasicTextField(
                content,
                onContentChange,
                modifier = Modifier.fillMaxWidth().padding(8.dp),
                textStyle = TextStyle(color = colors.onBackground),
                cursorBrush = SolidColor(colors.primary),
                decorationBox = { field ->
                    Box {
                        if (content.isBlank()) Text("请填写举报说明", color = colors.onSurfaceVariantSummary)
                        field()
                    }
                },
            )
        }
    }
}

@Composable
private fun DanmakuReportDialogActions(
    cancelEnabled: Boolean,
    submitEnabled: Boolean,
    onCancel: () -> Unit,
    onSubmit: () -> Unit,
) {
    val dismissColors = ButtonDefaults.buttonColors()
    val confirmColors = ButtonDefaults.buttonColorsPrimary()
    TeakDialogActions(horizontalSpacing = 6.dp, dismiss = { slot ->
        TeakSlotButton(
            onClick = onCancel,
            enabled = cancelEnabled,
            colors = dismissColors,
            modifier = slot.heightIn(min = 42.dp),
            minHeight = 42.dp,
            insideMargin = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
        ) { Text("取消", color = if (cancelEnabled) dismissColors.contentColor else dismissColors.disabledContentColor) }
    }, confirm = { slot ->
        TeakSlotButton(
            enabled = submitEnabled,
            colors = confirmColors,
            modifier = slot.heightIn(min = 42.dp),
            minHeight = 42.dp,
            insideMargin = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
            onClick = onSubmit,
        ) { Text("提交举报", color = if (submitEnabled) confirmColors.contentColor else confirmColors.disabledContentColor) }
    })
}


@Composable
internal fun DanmakuFollowSendDialog(text: String?, onDismiss: () -> Unit, send: suspend (String) -> Boolean) {
    val content = text ?: return
    val scope = rememberCoroutineScope()
    var busy by remember(content) { mutableStateOf(false) }
    val dismissColors = ButtonDefaults.buttonColors()
    val confirmColors = ButtonDefaults.buttonColorsPrimary()
    HyperWindowDialog(show = true, title = "发送同款弹幕", summary = content, onDismissRequest = { if (!busy) onDismiss() }) {
        TeakDialogActions(horizontalSpacing = 6.dp, dismiss = { slot ->
            TeakSlotButton(onClick = onDismiss, enabled = !busy, colors = dismissColors, modifier = slot) {
                Text("取消", color = if (!busy) dismissColors.contentColor else dismissColors.disabledContentColor)
            }
        }, confirm = { slot ->
            TeakSlotButton(enabled = !busy, colors = confirmColors, modifier = slot, onClick = {
                busy = true
                scope.launch {
                    try { if (send(content)) onDismiss() }
                    finally { busy = false }
                }
            }) { Text("发送", color = if (!busy) confirmColors.contentColor else confirmColors.disabledContentColor) }
        })
    }
}

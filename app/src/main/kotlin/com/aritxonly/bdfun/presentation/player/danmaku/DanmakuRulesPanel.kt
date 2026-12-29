package com.aritxonly.bdfun.ui

import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import com.aritxonly.teakui.material.TeakSlotButton
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.theme.MiuixTheme
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalContext
import com.aritxonly.bdfun.core.domain.DanmakuCloudConfig
import com.aritxonly.bdfun.core.domain.DanmakuCloudRule
import com.aritxonly.bdfun.design.HyperWindowBottomSheet
import com.aritxonly.bdfun.core.domain.DanmakuRuleKind

@Composable
internal fun DanmakuCloudRulesEntry(onInteract: () -> Unit, maxBodyHeight: androidx.compose.ui.unit.Dp? = null) {
    val page = LocalVideoPageState.current
    val controller = page.danmakuModeration ?: return
    var open by remember(controller) { mutableStateOf(false) }
    DmActionRow(title = "云端屏蔽规则", onClick = { onInteract(); open = true })
    HyperWindowBottomSheet(show = open, title = "云端屏蔽规则", onDismissRequest = { open = false }, maxBodyHeight = maxBodyHeight) { padding ->
        val state by controller.state.collectAsStateWithLifecycle()
        Column(Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp)) {
            DanmakuRulesPanel(
                state.rules, onBack = { open = false },
                add = controller::addRule, remove = controller::deleteRule,
                sync = { controller.syncConfig(DanmakuCloudConfig.from(page.settings)) },
            )
        }
    }
}

@Composable
private fun DanmakuRulesPanel(
    rules: List<DanmakuCloudRule>, onBack: () -> Unit,
    add: suspend (DanmakuRuleKind, String) -> Boolean, remove: suspend (Long) -> Boolean,
    sync: suspend () -> Boolean,
) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val colors = MiuixTheme.colorScheme
    val secondaryColors = ButtonDefaults.buttonColors()
    val primaryColors = ButtonDefaults.buttonColorsPrimary()
    var kind by remember { mutableStateOf(DanmakuRuleKind.Keyword) }
    val valueState = rememberTextFieldState()
    val value = valueState.text.toString()
    var busy by remember { mutableStateOf(false) }
    val canAdd = value.isNotBlank() && !busy
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        TeakSlotButton(onClick = onBack, colors = secondaryColors) { Text("返回", color = secondaryColors.contentColor) }
        DanmakuRuleKind.entries.forEach { option ->
            val chipColors = if (option == kind) primaryColors else secondaryColors
            TeakSlotButton(onClick = { kind = option }, colors = chipColors) {
                Text(if (option == kind) "✓ ${option.label()}" else option.label(), color = chipColors.contentColor)
            }
        }
    }
    Row(
        Modifier.fillMaxWidth().padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        TextField(
            state = valueState,
            enabled = !busy,
            label = if (kind == DanmakuRuleKind.Sender) "发送者哈希" else "输入${kind.label()}",
            useLabelAsPlaceholder = true,
            lineLimits = TextFieldLineLimits.SingleLine,
            modifier = Modifier.weight(1f),
        )
        TeakSlotButton(enabled = canAdd, colors = primaryColors, onClick = {
            busy = true
            scope.launch {
                try { if (add(kind, value)) valueState.clearText() else context.showToast("添加屏蔽规则失败") }
                finally { busy = false }
            }
        }) { Text("添加", color = if (canAdd) primaryColors.contentColor else primaryColors.disabledContentColor) }
    }
    TeakSlotButton(enabled = !busy, colors = secondaryColors, onClick = {
        busy = true
        scope.launch {
            try { context.showToast(if (sync()) "弹幕设置已同步" else "同步失败，请确认已登录") }
            finally { busy = false }
        }
    }) { Text("上传当前弹幕设置", color = if (!busy) secondaryColors.contentColor else secondaryColors.disabledContentColor) }
    LazyColumn {
        items(rules, key = { it.id }) { rule ->
            Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("${rule.kind.label()} · ${rule.value}", color = colors.onBackground, modifier = Modifier.weight(1f))
                TeakSlotButton(colors = secondaryColors, onClick = { scope.launch { if (!remove(rule.id)) context.showToast("移除屏蔽规则失败") } }) {
                    Text("移除", color = secondaryColors.contentColor)
                }
            }
        }
    }
}

private fun DanmakuRuleKind.label() = when (this) {
    DanmakuRuleKind.Keyword -> "关键词"
    DanmakuRuleKind.Pattern -> "正则"
    DanmakuRuleKind.Sender -> "作者"
}

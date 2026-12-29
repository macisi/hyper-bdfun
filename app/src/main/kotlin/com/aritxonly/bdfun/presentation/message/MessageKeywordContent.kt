package com.aritxonly.bdfun.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aritxonly.bdfun.feature.message.application.*
import com.aritxonly.bdfun.design.HyperActionSheet
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.theme.MiuixTheme

private class KeywordPresentationState {
    var delete by mutableStateOf<String?>(null)
}

@Composable
internal fun MessageKeywordContent(state: MessageToolsUiState, controller: MessageToolsStateHolder, scope: CoroutineScope) {
    val colors = MiuixTheme.colorScheme
    val context = LocalContext.current
    val ui = remember(controller) { KeywordPresentationState() }
    val draftState = rememberTextFieldState(state.draft)
    LaunchedEffect(draftState) { snapshotFlow { draftState.text.toString() }.collect(controller::draft) }
    LaunchedEffect(state.draft) { if (draftState.text.toString() != state.draft) draftState.setTextAndPlaceCursorAtEnd(state.draft) }
    Column(Modifier.fillMaxWidth().padding(16.dp)) {
        val keywords = state.keywords
        Text("${keywords?.keywords?.size ?: 0} / ${keywords?.listLimit ?: 0}", color = colors.onBackgroundVariant)
        if (keywords?.limitText?.isNotBlank() == true) Text(keywords.limitText, color = colors.onBackgroundVariant, fontSize = 12.sp)
        Row(
            Modifier.fillMaxWidth().padding(vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            TextField(
                state = draftState,
                enabled = !state.busy,
                label = "输入消息屏蔽词",
                useLabelAsPlaceholder = true,
                lineLimits = TextFieldLineLimits.SingleLine,
                modifier = Modifier.weight(1f),
            )
            Text("添加", color = colors.primary, modifier = Modifier.clickable(enabled = !state.busy && !state.loading) {
                scope.launch { controller.addKeyword()?.let(context::showToast) }
            }.padding(horizontal = 8.dp, vertical = 12.dp))
        }
        keywords?.keywords?.forEach { keyword ->
            Row(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                Text(keyword, color = colors.onBackground, modifier = Modifier.weight(1f).padding(12.dp))
                Text("删除", color = colors.primary, modifier = Modifier.clickable(enabled = !state.busy) { ui.delete = keyword }.padding(12.dp))
            }
        }
    }
    HyperActionSheet(ui.delete != null, onDismiss = { if (!state.busy) ui.delete = null }, title = "删除屏蔽词") {
        ActionSheetRow("确认删除「${ui.delete.orEmpty()}」", !state.busy) {
            val keyword = ui.delete ?: return@ActionSheetRow
            scope.launch { controller.deleteKeyword(keyword)?.let(context::showToast); ui.delete = null }
        }
    }
}

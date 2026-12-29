package com.aritxonly.bdfun.ui

import com.aritxonly.teakui.interaction.teakDismissKeyboardOnBlank

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.aritxonly.bdfun.core.common.Outcome
import com.aritxonly.bdfun.core.model.user.SearchUser
import com.aritxonly.bdfun.design.HyperAlertDialog
import com.aritxonly.bdfun.design.HyperCornerShape
import com.aritxonly.bdfun.design.HyperDialogButton
import kotlinx.coroutines.delay
import top.yukonga.miuix.kmp.basic.TextField

@Composable
internal fun CommentMentionPicker(
    search: suspend (String) -> Outcome<List<SearchUser>>,
    onSelect: (String, Long) -> Unit,
    onDismiss: () -> Unit,
) {
    val queryState = rememberTextFieldState()
    val query = queryState.text.toString()
    var users by remember { mutableStateOf(emptyList<SearchUser>()) }
    var loading by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    LaunchedEffect(query) {
        val keyword = query.trim()
        users = emptyList()
        failed = false
        if (keyword.isEmpty()) { loading = false; return@LaunchedEffect }
        loading = true
        delay(350)
        when (val result = search(keyword)) {
            is Outcome.Success -> users = result.value
            is Outcome.Failure -> failed = true
        }
        loading = false
    }
    HyperAlertDialog(
        show = true,
        onDismissRequest = onDismiss,
        miuixTitle = "选择要 @ 的用户",
        text = {
            Column(Modifier.teakDismissKeyboardOnBlank()) {
                TextField(
                    state = queryState,
                    label = "搜索用户名",
                    useLabelAsPlaceholder = true,
                    lineLimits = TextFieldLineLimits.SingleLine,
                    modifier = Modifier.fillMaxWidth(),
                )
                when {
                    loading -> Text("搜索中…", modifier = Modifier.padding(top = 12.dp))
                    failed -> Text("搜索失败，请重试", modifier = Modifier.padding(top = 12.dp))
                    query.isNotBlank() && users.isEmpty() -> Text("没有找到用户", modifier = Modifier.padding(top = 12.dp))
                }
                LazyColumn(Modifier.fillMaxWidth().heightIn(max = 280.dp)) {
                    items(users, key = { it.mid }) { user ->
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .clip(HyperCornerShape(12.dp))
                                .clickable(interactionSource = null, indication = null) { onSelect(user.name, user.mid) }
                                .padding(horizontal = 4.dp, vertical = 10.dp),
                        ) {
                            Text(user.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            if (user.sign.isNotBlank()) Text(user.sign, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        },
        confirmButton = { HyperDialogButton(text = "取消", onClick = onDismiss) },
    )
}

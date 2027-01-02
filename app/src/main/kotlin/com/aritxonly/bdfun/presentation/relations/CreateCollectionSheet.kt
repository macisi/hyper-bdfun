package com.aritxonly.bdfun.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.maxLengthReject
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aritxonly.bdfun.core.common.Outcome
import com.aritxonly.bdfun.core.common.messageOr
import com.aritxonly.bdfun.design.HyperWindowBottomSheet
import com.aritxonly.bdfun.design.hyperSheetCardColor
import com.aritxonly.teakui.TeakIconButton
import com.aritxonly.teakui.icons.AdaptiveTeakUIIcons.Companion.current as teakIcons
import com.aritxonly.teakui.material.TeakSlotButton
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.basic.TextFieldDefaults

private const val FOLLOW_GROUP_MAX_LENGTH = 16

@Composable
internal fun CreateFollowGroupSheet(
    show: Boolean,
    onDismiss: () -> Unit,
    onCreated: (Long, String) -> Unit,
) {
    val groups = LocalCollectionDependencies.current.groups
    val scope = rememberCoroutineScope()
    val field = rememberTextFieldState()
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(show) {
        if (show) {
            field.clearText()
            error = null
        }
    }

    val canSubmit = !busy && field.text.isNotBlank()
    val submit: () -> Unit = submitAction@{
        if (busy) return@submitAction
        val title = field.text.toString().trim()
        if (title.isEmpty()) return@submitAction
        busy = true
        error = null
        scope.launch {
            try {
                when (val result = groups.createGroup(title)) {
                    is Outcome.Success -> {
                        onCreated(result.value, title)
                        onDismiss()
                    }
                    is Outcome.Failure -> error = result.error.messageOr("新建分组失败")
                }
            } finally {
                busy = false
            }
        }
    }

    HyperWindowBottomSheet(
        show = show,
        title = "新建分组",
        maxBodyHeight = 400.dp,
        wrapContent = true,
        contentFadeHeight = 8.dp,
        allowDismiss = !busy,
        enableWindowDim = true,
        onDismissRequest = { if (!busy) onDismiss() },
        startAction = {
            TeakIconButton(onClick = { if (!busy) onDismiss() }, enabled = !busy) {
                Icon(teakIcons.Close, "关闭")
            }
        },
        bottomBar = { CreateFollowGroupBottomBar(busy, canSubmit, submit) },
    ) { padding ->
        CreateFollowGroupBody(
            field = field,
            busy = busy,
            error = error,
            padding = padding,
            onSubmit = submit,
        )
    }
}

@Composable
private fun CreateFollowGroupBody(
    field: TextFieldState,
    busy: Boolean,
    error: String?,
    padding: PaddingValues,
    onSubmit: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(padding)
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        TextField(
            state = field,
            modifier = Modifier.fillMaxWidth(),
            colors = TextFieldDefaults.textFieldColors(backgroundColor = hyperSheetCardColor()),
            cornerRadius = 20.dp,
            label = "请输入分组名称",
            useLabelAsPlaceholder = true,
            enabled = !busy,
            inputTransformation = InputTransformation.maxLengthReject(FOLLOW_GROUP_MAX_LENGTH),
            lineLimits = TextFieldLineLimits.SingleLine,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            onKeyboardAction = { onSubmit() },
        )
        error?.let {
            Text(
                it,
                color = MaterialTheme.colorScheme.error,
                fontSize = 12.sp,
                modifier = Modifier.padding(horizontal = 8.dp),
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CreateFollowGroupBottomBar(
    busy: Boolean,
    canSubmit: Boolean,
    onSubmit: () -> Unit,
) {
    val primaryColors = ButtonDefaults.buttonColorsPrimary()
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime))
            .padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 14.dp),
    ) {
        TeakSlotButton(
            onClick = onSubmit,
            enabled = canSubmit,
            modifier = Modifier.fillMaxWidth(),
            colors = primaryColors,
            cornerRadius = 20.dp,
        ) {
            Text(
                if (busy) "正在创建…" else "创建",
                color = if (canSubmit) primaryColors.contentColor else primaryColors.disabledContentColor,
            )
        }
    }
}

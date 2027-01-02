package com.aritxonly.bdfun.feature.library.presentation

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aritxonly.bdfun.core.domain.FavoriteFolderTitlePolicy
import com.aritxonly.bdfun.design.HyperWindowBottomSheet
import com.aritxonly.bdfun.design.hyperSheetCardColor
import com.aritxonly.teakui.TeakIconButton
import com.aritxonly.teakui.icons.AdaptiveTeakUIIcons.Companion.current as teakIcons
import com.aritxonly.teakui.material.TeakSlotButton
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Switch
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.basic.TextFieldDefaults
import top.yukonga.miuix.kmp.squircle.squircleSurface
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 独立的新建收藏夹底部弹层：由「收藏到」面板右上角触发。
 * 遵循 HyperOS 4 BottomSheet 规范，主确认按钮固定在 [HyperWindowBottomSheet] 的底部操作栏。
 */
@Composable
internal fun FavoriteFolderCreateSheet(
    show: Boolean,
    creating: Boolean,
    onDismiss: () -> Unit,
    onSubmit: (title: String, isPublic: Boolean) -> Unit,
) {
    val field = rememberTextFieldState()
    var isPublic by remember { mutableStateOf(true) }
    LaunchedEffect(show) {
        if (show) {
            field.clearText()
            isPublic = true
        }
    }
    val canSubmit = !creating && field.text.isNotBlank()
    val submit: () -> Unit = {
        val trimmed = field.text.toString().trim()
        if (!creating && trimmed.isNotEmpty()) onSubmit(trimmed, isPublic)
    }
    HyperWindowBottomSheet(
        show = show,
        title = "新建收藏夹",
        onDismissRequest = { if (!creating) onDismiss() },
        allowDismiss = !creating,
        maxBodyHeight = 420.dp,
        wrapContent = true,
        contentFadeHeight = 8.dp,
        enableWindowDim = true,
        startAction = {
            TeakIconButton(onClick = { if (!creating) onDismiss() }, enabled = !creating) {
                Icon(teakIcons.Close, "关闭")
            }
        },
        bottomBar = { FavoriteFolderCreateBottomBar(creating, canSubmit, submit) },
    ) { padding ->
        FavoriteFolderCreateBody(
            field = field,
            isPublic = isPublic,
            creating = creating,
            padding = padding,
            onTogglePublic = { isPublic = !isPublic },
            onSubmit = submit,
        )
    }
}

@Composable
private fun FavoriteFolderCreateBody(
    field: TextFieldState,
    isPublic: Boolean,
    creating: Boolean,
    padding: PaddingValues,
    onTogglePublic: () -> Unit,
    onSubmit: () -> Unit,
) {
    val colors = MiuixTheme.colorScheme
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
            label = "请输入收藏夹名称",
            useLabelAsPlaceholder = true,
            enabled = !creating,
            inputTransformation = InputTransformation.maxLengthReject(FavoriteFolderTitlePolicy.MAX_LENGTH),
            lineLimits = TextFieldLineLimits.SingleLine,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            onKeyboardAction = { onSubmit() },
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .squircleSurface(hyperSheetCardColor(), 20.dp)
                .clickable(interactionSource = null, indication = null, enabled = !creating, onClick = onTogglePublic)
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text("公开收藏夹", color = colors.onSurface, fontSize = 15.sp)
                Text("关闭时仅自己可见", color = colors.onSurfaceVariantSummary, fontSize = 12.sp)
            }
            Switch(
                checked = isPublic,
                onCheckedChange = { if (!creating) onTogglePublic() },
                enabled = !creating,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FavoriteFolderCreateBottomBar(
    creating: Boolean,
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
                if (creating) "正在创建…" else "创建",
                color = if (canSubmit) primaryColors.contentColor else primaryColors.disabledContentColor,
            )
        }
    }
}

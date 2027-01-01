package com.aritxonly.bdfun.feature.library.presentation

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.maxLengthReject
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.state.ToggleableState
import com.aritxonly.bdfun.design.hyperSheetCardColor
import com.aritxonly.teakui.material.TeakSlotButton
import com.aritxonly.teakui.rememberSyncedTextFieldState
import com.aritxonly.teakui.settings.TeakCheckbox
import com.aritxonly.teakui.icons.AdaptiveTeakUIIcons.Companion.current as teakIcons
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.squircle.squircleSurface
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** 收藏夹面板顶部的「新建收藏夹」入口；展开前只占一行，不打断已有列表。 */
@Composable
internal fun FavoriteFolderCreateEntry(enabled: Boolean, onClick: () -> Unit) {
    val colors = MiuixTheme.colorScheme
    Row(
        Modifier.fillMaxWidth()
            .squircleSurface(hyperSheetCardColor(), 24.dp)
            .clickable(enabled = enabled, role = androidx.compose.ui.semantics.Role.Button, onClick = onClick)
            .heightIn(min = 56.dp)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(teakIcons.Add, null, Modifier.size(22.dp), tint = if (enabled) colors.primary else colors.onSurfaceVariantSummary)
        Text(
            "新建收藏夹",
            color = if (enabled) colors.primary else colors.onSurfaceVariantSummary,
            fontSize = 14.sp,
        )
    }
}

/** 内联新建表单：名称、公开范围和取消/创建都留在面板内，避免再叠一层弹窗。 */
@Composable
internal fun FavoriteFolderCreateEditor(
    title: String,
    isPublic: Boolean,
    creating: Boolean,
    maxLength: Int,
    onTitleChange: (String) -> Unit,
    onPublicChange: (Boolean) -> Unit,
    onCancel: () -> Unit,
    onSubmit: () -> Unit,
    submitLabel: String = "创建",
    submittingLabel: String = "创建中…",
) {
    val colors = MiuixTheme.colorScheme
    val canSubmit = !creating && title.isNotBlank()
    val titleState = rememberSyncedTextFieldState(title, onTitleChange)
    Column(
        Modifier.fillMaxWidth()
            .squircleSurface(hyperSheetCardColor(), 24.dp)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BasicTextField(
                state = titleState,
                enabled = !creating,
                inputTransformation = InputTransformation.maxLengthReject(maxLength),
                lineLimits = TextFieldLineLimits.SingleLine,
                textStyle = TextStyle(color = colors.onSurfaceContainer, fontSize = 14.sp),
                cursorBrush = SolidColor(colors.primary),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                onKeyboardAction = { if (canSubmit) onSubmit() },
                modifier = Modifier.weight(1f),
                decorator = { inner ->
                    Box(
                        Modifier.fillMaxWidth()
                            .squircleSurface(
                                if (colors.background.luminance() < 0.5f) colors.surfaceContainerHighest else colors.surface,
                                16.dp,
                            )
                            .padding(horizontal = 12.dp, vertical = 11.dp),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        if (titleState.text.isEmpty()) {
                            Text("输入收藏夹名称", color = colors.onSurfaceVariantSummary, fontSize = 14.sp)
                        }
                        inner()
                    }
                },
            )
            TeakSlotButton(
                onClick = onSubmit,
                enabled = canSubmit,
                colors = ButtonDefaults.buttonColorsPrimary(),
                cornerRadius = 18.dp,
                minWidth = 0.dp,
                minHeight = 44.dp,
                insideMargin = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
            ) {
                Text(
                    if (creating) submittingLabel else submitLabel,
                    color = if (canSubmit) colors.onPrimary else colors.disabledOnPrimaryButton,
                    fontSize = 13.sp,
                )
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            TeakCheckbox(
                state = if (isPublic) ToggleableState.On else ToggleableState.Off,
                onClick = { onPublicChange(!isPublic) },
                enabled = !creating,
                uncheckedBackground = Color.Transparent,
            )
            Column(Modifier.weight(1f)) {
                Text("公开收藏夹", color = colors.onSurfaceContainer, fontSize = 13.sp)
                Text("关闭时仅自己可见", color = colors.onSurfaceVariantSummary, fontSize = 11.sp)
            }
            Text(
                "取消",
                color = if (creating) colors.onSurfaceVariantSummary else colors.primary,
                fontSize = 13.sp,
                modifier = Modifier
                    .clickable(enabled = !creating, onClick = onCancel)
                    .padding(horizontal = 8.dp, vertical = 6.dp),
            )
        }
    }
}

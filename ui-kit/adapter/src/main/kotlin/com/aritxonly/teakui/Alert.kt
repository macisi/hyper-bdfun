@file:OptIn(ThemeImplementation::class)
package com.aritxonly.teakui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.aritxonly.teakui.adapter.LocalThemeAdapter
import com.aritxonly.teakui.adapter.ThemeImplementation

enum class PresetButtonRole { PRIMARY, NORMAL, WARNING, ERROR }

data class PresetButtonColors(val containerColor: Color, val contentColor: Color)

data class PresetButton(
    val name: String,
    val role: PresetButtonRole = PresetButtonRole.PRIMARY,
    val color: PresetButtonColors? = null,
    val onClick: () -> Unit,
)

/** 按钮派发动作，调用方控制 visible。点遮罩或系统返回默认执行取消动作。 */
@Composable
fun TeakAlert(
    confirmButton: PresetButton,
    dismissButton: PresetButton,
    actionButtons: List<PresetButton> = emptyList(),
    title: String,
    content: String,
    visible: Boolean = true,
    onDismissRequest: () -> Unit = dismissButton.onClick,
) = PresetAlert(confirmButton, dismissButton, actionButtons, title, content, visible, onDismissRequest, null)

@Composable
fun TeakAlert(
    confirmButton: PresetButton,
    dismissButton: PresetButton,
    actionButtons: List<PresetButton> = emptyList(),
    title: String,
    visible: Boolean = true,
    onDismissRequest: () -> Unit = dismissButton.onClick,
    content: @Composable () -> Unit,
) = PresetAlert(confirmButton, dismissButton, actionButtons, title, null, visible, onDismissRequest, content)

@Composable
private fun PresetAlert(
    confirm: PresetButton, dismiss: PresetButton, actions: List<PresetButton>,
    title: String, message: String?, visible: Boolean, onDismiss: () -> Unit, body: (@Composable () -> Unit)?,
) {
    val adapter = LocalThemeAdapter.current
    adapter.Alert(visible, title, message, onDismiss, body) {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (actions.isNotEmpty()) {
                Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    actions.forEach { adapter.AlertButton(it, Modifier.fillMaxWidth()) }
                }
            }
            TeakDialogActions(dismiss = { adapter.AlertButton(dismiss, it) },
                confirm = { adapter.AlertButton(confirm, it) })
        }
    }
}

/** 传入每个按钮的布局修饰符，使自定义窗口也能跟随主题排列操作。 */
@Composable
fun TeakDialogActions(modifier: Modifier = Modifier, horizontalSpacing: androidx.compose.ui.unit.Dp = 8.dp,
    dismiss: (@Composable (Modifier) -> Unit)? = null, confirm: @Composable (Modifier) -> Unit) {
    if (LocalTeakThemeMode.current == ThemeMode.Origin) {
        Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            confirm(Modifier.fillMaxWidth())
            dismiss?.invoke(Modifier.fillMaxWidth())
        }
    } else {
        Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(horizontalSpacing)) {
            dismiss?.invoke(Modifier.weight(1f))
            confirm(Modifier.weight(1f))
        }
    }
}

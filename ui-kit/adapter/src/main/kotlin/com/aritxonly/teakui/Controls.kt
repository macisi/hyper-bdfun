@file:OptIn(ThemeImplementation::class)
package com.aritxonly.teakui

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.Modifier
import com.aritxonly.teakui.adapter.*

@Composable
fun TeakButton(label: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) =
    LocalThemeAdapter.current.Button(label, onClick, modifier, enabled)

/** 独立按钮复用弹层动作的主题色、文字色与危险操作样式。 */
@Composable
fun TeakButton(button: PresetButton, modifier: Modifier = Modifier) =
    LocalThemeAdapter.current.AlertButton(button, modifier)

@Composable
fun TeakSwitch(checked: Boolean, onCheckedChange: (Boolean) -> Unit, modifier: Modifier = Modifier) =
    LocalThemeAdapter.current.ToggleControl(checked, onCheckedChange, modifier)

@Composable
fun TeakRadioButton(selected: Boolean, onClick: (() -> Unit)?, modifier: Modifier = Modifier, enabled: Boolean = true) =
    TeakForm.RadioControl(selected, onClick, modifier, enabled)

@Composable
fun TeakCheckbox(checked: Boolean, onCheckedChange: (Boolean) -> Unit, modifier: Modifier = Modifier) =
    LocalThemeAdapter.current.Check(checked, onCheckedChange, modifier)

@Composable
fun TeakSlider(value: Float, onValueChange: (Float) -> Unit, modifier: Modifier = Modifier, range: ClosedFloatingPointRange<Float> = 0f..1f) =
    TeakSlider(value, onValueChange, enabled = true, modifier = modifier, range = range)

@Composable
fun TeakSlider(value: Float, onValueChange: (Float) -> Unit, enabled: Boolean, modifier: Modifier = Modifier,
    range: ClosedFloatingPointRange<Float> = 0f..1f) =
    LocalThemeAdapter.current.Level(value, onValueChange, modifier, range, enabled)

@Composable
fun TeakTextField(title: String, value: String, onValueChange: (String) -> Unit) =
    LocalThemeAdapter.current.Input(title, value, onValueChange)

@Composable
fun TeakAlert(visible: Boolean, title: String, message: String, confirmLabel: String, onConfirm: () -> Unit, onDismiss: () -> Unit) =
    TeakAlert(PresetButton(confirmLabel, onClick = onConfirm),
        PresetButton("取消", PresetButtonRole.NORMAL, onClick = onDismiss),
        title = title, content = message, visible = visible)

@Composable
fun TeakSheet(visible: Boolean, title: String, onDismiss: () -> Unit, content: @Composable () -> Unit) =
    LocalThemeAdapter.current.Sheet(visible, title, onDismiss, content)


@Composable
fun TeakLoading(modifier: Modifier = Modifier) = LocalThemeAdapter.current.Loading(modifier)

@Composable
fun TeakPullToRefresh(refreshing: Boolean, onRefresh: () -> Unit, content: @Composable () -> Unit) =
    LocalThemeAdapter.current.Refresh(refreshing, onRefresh, content)

@Composable
fun TeakOverlayHost(content: @Composable () -> Unit) = LocalThemeAdapter.current.OverlayHost(null, content)

@Composable
fun TeakOverlayHost(containerColor: Color, content: @Composable () -> Unit) =
    LocalThemeAdapter.current.OverlayHost(containerColor, content)

@Composable
fun TeakIconButton(onClick: () -> Unit, enabled: Boolean = true, content: @Composable () -> Unit) =
    LocalThemeAdapter.current.IconAction(onClick, enabled, content)

@Composable
fun TeakMenuItem(
    text: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
    selected: Boolean = false,
    contentColor: Color? = null,
) = LocalThemeAdapter.current.MenuItem(text, onClick, enabled, selected, contentColor)

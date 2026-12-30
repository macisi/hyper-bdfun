package com.aritxonly.teakui.settings

import androidx.compose.foundation.layout.RowScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.state.ToggleableState
import com.aritxonly.teakui.LocalTeakThemeMode
import com.aritxonly.teakui.ThemeMode
import com.aritxonly.teakui.TeakForm

@Composable
internal fun isColorTheme() = LocalTeakThemeMode.current == ThemeMode.Color

/** 页面提供原有图标、选中态和动作，各主题负责整行的触摸与排版。 */
@Composable
fun TeakNavigationPreference(
    title: String,
    modifier: Modifier = Modifier,
    summary: String? = null,
    startAction: @Composable (() -> Unit)? = null,
    onClick: () -> Unit,
) = TeakNavigationPreference(title, false, modifier, summary, startAction, onClick)

@Composable
fun TeakNavigationPreference(
    title: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    summary: String? = null,
    startAction: @Composable (() -> Unit)? = null,
    onClick: () -> Unit,
) = TeakForm.NavigationPreference(title, selected, modifier, summary, startAction, onClick)

/** 正文标题搭配自定义尾部控件，各主题沿用原生设置行的布局。 */
@Composable
fun TeakSettingsControlRow(title: String, enabled: Boolean, controls: @Composable RowScope.() -> Unit) =
    TeakForm.ControlRow(title, enabled, controls)

/** 复选框允许整行接管点击，保留空回调和半选态。 */
@Composable
fun TeakCheckbox(
    state: ToggleableState,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    uncheckedBackground: Color? = null,
) = TeakForm.CheckboxControl(state, onClick, modifier, enabled, uncheckedBackground)

/** 拖动时只更新预览，抬手后由页面保存，避免字号变化中断手势。 */
@Composable
fun TeakPreferenceSlider(
    title: String,
    value: Float,
    valueText: String,
    valueRange: ClosedFloatingPointRange<Float>,
    keyPoints: List<Float>,
    magnetThreshold: Float,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: () -> Unit,
) = TeakForm.PreferenceSlider(title, value, valueText, valueRange, keyPoints, magnetThreshold, onValueChange, onValueChangeFinished, true)

@Composable
fun TeakPreferenceSlider(title: String, value: Float, valueText: String, valueRange: ClosedFloatingPointRange<Float>,
    keyPoints: List<Float>, magnetThreshold: Float, enabled: Boolean, onValueChange: (Float) -> Unit,
    onValueChangeFinished: () -> Unit) = TeakForm.PreferenceSlider(title, value, valueText, valueRange, keyPoints,
    magnetThreshold, onValueChange, onValueChangeFinished, enabled)

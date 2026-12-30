package com.aritxonly.teakui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.Dp
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.ColumnScope
import com.aritxonly.teakui.adapter.LocalThemeAdapter
import com.aritxonly.teakui.adapter.ThemeImplementation

/** 可直接嵌入业务卡片和自定义列表的主题控件。 */
val TeakForm: TeakFormControls
    @OptIn(ThemeImplementation::class)
    @Composable get() = LocalThemeAdapter.current

interface TeakFormControls {
    @Composable fun Card(modifier: Modifier, content: @Composable ColumnScope.() -> Unit)
    @Composable fun GroupCard(modifier: Modifier, containerAlpha: Float, content: @Composable ColumnScope.() -> Unit)
    @Composable fun PreferenceCard(modifier: Modifier, content: @Composable ColumnScope.() -> Unit) = Card(modifier, content)
    @Composable fun PreferenceSurface(modifier: Modifier, containerAlpha: Float, content: @Composable ColumnScope.() -> Unit) = GroupCard(modifier, containerAlpha, content)
    @Composable fun NavigationPreference(title: String, selected: Boolean, modifier: Modifier, summary: String?, startAction: (@Composable () -> Unit)?, onClick: () -> Unit)
    @Composable fun ControlRow(title: String, enabled: Boolean, controls: @Composable RowScope.() -> Unit)
    @Composable fun ValueRow(title: String, value: String)
    @Composable fun ActionRow(title: String, trailing: String, color: Color?, leading: (@Composable () -> Unit)?, onClick: () -> Unit)
    @Composable fun DropdownRow(title: String, description: String, options: List<String>, selected: Int,
        onSelected: (Int) -> Unit, modifier: Modifier, accentColor: Color?, panelWidth: Dp, closedValue: String?, onOpen: (() -> Unit)?)
    @Composable fun RadioControl(selected: Boolean, onClick: (() -> Unit)?, modifier: Modifier, enabled: Boolean)
    @Composable fun CheckboxControl(state: ToggleableState, onClick: (() -> Unit)?, modifier: Modifier, enabled: Boolean, uncheckedBackground: Color?)
    @Composable fun PreferenceSlider(title: String, value: Float, valueText: String, valueRange: ClosedFloatingPointRange<Float>,
        keyPoints: List<Float>, magnetThreshold: Float, onValueChange: (Float) -> Unit, onValueChangeFinished: () -> Unit, enabled: Boolean = true)
    @Composable fun PreferenceRows(rows: List<Pair<Any, @Composable () -> Unit>>) {
        rows.forEach { (id, row) -> key(id) { row() } }
    }
    @Composable fun Link(title: String, summary: String? = null, enabled: Boolean = true, onClick: () -> Unit)
    @Composable fun Dropdown(title: String, items: List<String>, selectedIndex: Int, onSelectedIndexChange: (Int) -> Unit, summary: String? = null, enabled: Boolean = true, showValue: Boolean = true)
    @Composable fun Toggle(title: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit, summary: String? = null, enabled: Boolean = true)
    @Composable fun Check(title: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit, summary: String? = null, enabled: Boolean = true)
    @Composable fun Radio(title: String, selected: Boolean, onClick: () -> Unit, summary: String? = null)
    @Composable fun Slider(value: Float, onValueChange: (Float) -> Unit, title: String, valueText: String, valueRange: ClosedFloatingPointRange<Float> = 0f..1f, steps: Int = 0)
    @Composable fun Input(value: String, onValueChange: (String) -> Unit, label: String, enabled: Boolean = true, password: Boolean = false)
}

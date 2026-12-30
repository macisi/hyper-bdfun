package com.aritxonly.teakui.hyper

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import com.aritxonly.teakui.PasswordMaskOutputTransformation
import com.aritxonly.teakui.TeakSectionContent
import com.aritxonly.teakui.LocalTeakFieldInSection
import com.aritxonly.teakui.TeakPlainTextField
import com.aritxonly.teakui.rememberSyncedTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.Dp
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.sp
import com.aritxonly.teakui.teakContainerShape
import com.aritxonly.teakui.settings.teakSectionSurface
import com.aritxonly.teakui.theme.TeakUiStyle
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.BasicComponentDefaults
import top.yukonga.miuix.kmp.basic.Checkbox
import top.yukonga.miuix.kmp.basic.CheckboxDefaults
import top.yukonga.miuix.kmp.basic.Text as MiuixText
import top.yukonga.miuix.kmp.theme.MiuixTheme
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.ui.text.input.KeyboardType
import com.aritxonly.teakui.TeakFormControls
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.preference.*

internal object HyperForm : TeakFormControls {
    @Composable override fun ValueRow(title: String, value: String) {
        BasicComponent(title = title, endActions = {
            MiuixText(value, color = MiuixTheme.colorScheme.onSurfaceVariantActions, fontSize = MiuixTheme.textStyles.body2.fontSize)
        })
    }

    @Composable override fun ActionRow(title: String, trailing: String, color: Color?, leading: (@Composable () -> Unit)?, onClick: () -> Unit) {
        val colors = MiuixTheme.colorScheme
        ArrowPreference(title = title, startAction = leading, onClick = onClick,
            titleColor = BasicComponentDefaults.titleColor(color = color ?: colors.onBackground),
            endActions = {
                if (trailing.isNotBlank()) MiuixText(trailing, color = colors.onSurfaceVariantActions, fontSize = MiuixTheme.textStyles.footnote1.fontSize)
            })
    }

    @Composable override fun DropdownRow(title: String, description: String, options: List<String>, selected: Int,
        onSelected: (Int) -> Unit, modifier: Modifier, accentColor: Color?, panelWidth: Dp, closedValue: String?, onOpen: (() -> Unit)?) =
        HyperSettingsDropdown(title, description, options, selected, onSelected, modifier, panelWidth, closedValue, onOpen)

    @Composable override fun RadioControl(selected: Boolean, onClick: (() -> Unit)?, modifier: Modifier, enabled: Boolean) =
        top.yukonga.miuix.kmp.basic.RadioButton(selected, onClick, modifier, enabled = enabled)

    @Composable override fun CheckboxControl(state: ToggleableState, onClick: (() -> Unit)?, modifier: Modifier,
        enabled: Boolean, uncheckedBackground: Color?) {
        val colors = uncheckedBackground?.let { CheckboxDefaults.checkboxColors(uncheckedBackgroundColor = it) }
            ?: CheckboxDefaults.checkboxColors()
        Checkbox(state, onClick, modifier, enabled = enabled, colors = colors)
    }

    @Composable override fun PreferenceSlider(title: String, value: Float, valueText: String, valueRange: ClosedFloatingPointRange<Float>,
        keyPoints: List<Float>, magnetThreshold: Float, onValueChange: (Float) -> Unit, onValueChangeFinished: () -> Unit, enabled: Boolean) {
        SliderPreference(value, onValueChange, title = title, valueText = valueText, valueRange = valueRange,
            enabled = enabled, keyPoints = keyPoints, showKeyPoints = false, magnetThreshold = magnetThreshold,
            onValueChangeFinished = onValueChangeFinished)
    }

    @Composable override fun NavigationPreference(title: String, selected: Boolean, modifier: Modifier, summary: String?, startAction: (@Composable () -> Unit)?, onClick: () -> Unit) {
        val surface = if (selected) modifier.background(MiuixTheme.colorScheme.primary.copy(alpha = .08f)) else modifier
        ArrowPreference(title = title, modifier = surface, summary = summary, startAction = startAction, onClick = onClick)
    }

    @Composable override fun ControlRow(title: String, enabled: Boolean, controls: @Composable RowScope.() -> Unit) {
        val colors = MiuixTheme.colorScheme
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(title, Modifier.weight(1f), color = if (enabled) colors.onBackground else colors.onBackgroundVariant, fontSize = 15.sp)
            controls()
        }
    }

    @Composable override fun PreferenceCard(modifier: Modifier, content: @Composable ColumnScope.() -> Unit) {
        val colors = MiuixTheme.colorScheme
        top.yukonga.miuix.kmp.basic.Card(modifier = modifier.clip(teakContainerShape(22.dp)), cornerRadius = 0.dp,
            colors = CardDefaults.defaultColors(color = colors.surfaceContainer, contentColor = colors.onSurfaceContainer),
            content = { TeakSectionContent { content() } })
    }

    @Composable override fun PreferenceSurface(modifier: Modifier, containerAlpha: Float, content: @Composable ColumnScope.() -> Unit) {
        val base = MiuixTheme.colorScheme.surfaceContainer
        val color = base.copy(alpha = base.alpha * containerAlpha.coerceIn(0f, 1f))
        Column(modifier.teakSectionSurface(TeakUiStyle.design, teakContainerShape(22.dp), color), content = { TeakSectionContent { content() } })
    }

    @Composable override fun Card(modifier: Modifier, content: @Composable ColumnScope.() -> Unit) =
        top.yukonga.miuix.kmp.basic.Card(modifier = modifier.clip(teakContainerShape(CardDefaults.CornerRadius)), cornerRadius = 0.dp, content = { TeakSectionContent { content() } })

    @Composable override fun GroupCard(modifier: Modifier, containerAlpha: Float, content: @Composable ColumnScope.() -> Unit) {
        val base = top.yukonga.miuix.kmp.theme.MiuixTheme.colorScheme.surfaceContainer
        // 与 F1Info 原分组卡片共用 24 dp 圆弧，子项按同一轮廓裁剪。
        Column(modifier.clip(teakContainerShape(24.dp))
            .background(base.copy(alpha = base.alpha * containerAlpha.coerceIn(0f, 1f))), content = { TeakSectionContent { content() } })
    }

    @Composable override fun Link(title: String, summary: String?, enabled: Boolean, onClick: () -> Unit) =
        ArrowPreference(title = title, summary = summary, enabled = enabled, onClick = onClick)

    @Composable override fun Dropdown(title: String, items: List<String>, selectedIndex: Int, onSelectedIndexChange: (Int) -> Unit, summary: String?, enabled: Boolean, showValue: Boolean) =
        OverlayDropdownPreference(title = title, items = items, selectedIndex = selectedIndex, onSelectedIndexChange = onSelectedIndexChange, summary = summary, enabled = enabled, showValue = showValue)

    @Composable override fun Toggle(title: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit, summary: String?, enabled: Boolean) =
        SwitchPreference(title = title, checked = checked, onCheckedChange = onCheckedChange, summary = summary, enabled = enabled)

    @Composable override fun Check(title: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit, summary: String?, enabled: Boolean) =
        CheckboxPreference(title = title, checked = checked, onCheckedChange = onCheckedChange, summary = summary, enabled = enabled)

    @Composable override fun Radio(title: String, selected: Boolean, onClick: () -> Unit, summary: String?) =
        RadioButtonPreference(title = title, selected = selected, onClick = onClick, summary = summary)

    @Composable override fun Slider(value: Float, onValueChange: (Float) -> Unit, title: String, valueText: String, valueRange: ClosedFloatingPointRange<Float>, steps: Int) =
        SliderPreference(value = value, onValueChange = onValueChange, title = title, valueText = valueText, valueRange = valueRange, steps = steps)

    @Composable override fun Input(value: String, onValueChange: (String) -> Unit, label: String, enabled: Boolean, password: Boolean) =
        if (LocalTeakFieldInSection.current) TeakPlainTextField(value, onValueChange, label, enabled = enabled, password = password)
        else TextField(
            state = rememberSyncedTextFieldState(value, onValueChange),
            label = label,
            enabled = enabled,
            lineLimits = TextFieldLineLimits.SingleLine,
            modifier = Modifier.fillMaxWidth(),
            outputTransformation = if (password) PasswordMaskOutputTransformation else null,
            keyboardOptions = KeyboardOptions(keyboardType = if (password) KeyboardType.Password else KeyboardType.Text),
        )
}

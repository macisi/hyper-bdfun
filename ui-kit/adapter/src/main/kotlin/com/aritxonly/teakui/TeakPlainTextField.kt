package com.aritxonly.teakui

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.OutputTransformation
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp

val LocalTeakFieldInSection = staticCompositionLocalOf { false }

val PasswordMaskOutputTransformation = OutputTransformation {
    if (length > 0) replace(0, length, "\u2022".repeat(length))
}

@Composable
fun rememberSyncedTextFieldState(
    value: String,
    onValueChange: (String) -> Unit,
): TextFieldState {
    val state = rememberTextFieldState(initialText = value)
    val currentValue by rememberUpdatedState(value)
    val currentOnValueChange by rememberUpdatedState(onValueChange)
    LaunchedEffect(state) {
        snapshotFlow { state.text.toString() }.collect { text ->
            if (text != currentValue) currentOnValueChange(text)
        }
    }
    LaunchedEffect(value) {
        if (state.text.toString() != value) {
            state.setTextAndPlaceCursorAtEnd(value)
        }
    }
    return state
}

@Composable
fun TeakSectionContent(content: @Composable () -> Unit) =
    CompositionLocalProvider(LocalTeakFieldInSection provides true, content = content)

/** Section 负责绘制整组背景和行间分隔线，独立 Origin 输入框自己绘制焦点线。 */
@Composable
fun TeakPlainTextField(value: String, onValueChange: (String) -> Unit, label: String,
    modifier: Modifier = Modifier, enabled: Boolean = true, password: Boolean = false,
    singleLine: Boolean = true, minLines: Int = 1,
    keyboardOptions: KeyboardOptions = KeyboardOptions(keyboardType = if (password) KeyboardType.Password else KeyboardType.Text),
) {
    val colors = TeakUI.colors
    val style = TeakUI.body.copy(color = colors.content)
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val embedded = LocalTeakFieldInSection.current
    val underline = !embedded && LocalTeakThemeMode.current == ThemeMode.Origin
    val line = if (focused) colors.accent else colors.secondaryContent.copy(alpha = .45f)
    val state = rememberSyncedTextFieldState(value, onValueChange)
    BasicTextField(
        state = state,
        enabled = enabled,
        textStyle = style,
        lineLimits = if (singleLine) TextFieldLineLimits.SingleLine else TextFieldLineLimits.MultiLine(minHeightInLines = minLines),
        interactionSource = interaction,
        cursorBrush = SolidColor(colors.accent),
        keyboardOptions = keyboardOptions,
        outputTransformation = if (password) PasswordMaskOutputTransformation else null,
        modifier = modifier.fillMaxWidth().alpha(if (enabled) 1f else .38f)
            .semantics { contentDescription = label }.drawBehind {
                if (underline) {
                    val width = 2.dp.toPx()
                    val y = size.height - width / 2
                    drawLine(line, Offset(0f, y), Offset(size.width, y), width)
                }
            },
        decorator = { editor ->
            Box(Modifier.fillMaxWidth().heightIn(min = 52.dp)
                .padding(horizontal = if (embedded) 20.dp else 0.dp, vertical = 12.dp),
                contentAlignment = if (singleLine) Alignment.CenterStart else Alignment.TopStart) {
                if (state.text.isEmpty()) BasicText(label, style = style.copy(color = colors.secondaryContent.copy(alpha = .65f)))
                editor()
            }
        },
    )
}

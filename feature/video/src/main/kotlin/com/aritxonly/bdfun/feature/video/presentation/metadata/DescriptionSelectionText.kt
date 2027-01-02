package com.aritxonly.bdfun.ui

import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalTextToolbar
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.flow.first
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** 与正文共用 Compose 字体度量。只在进入选择时全选一次，之后由系统处理手柄拖动。 */
@Suppress("DEPRECATION")
@Composable
internal fun DescriptionSelectionText(
    body: String, color: Color, modifier: Modifier, onSelectionClosed: () -> Unit,
) {
    val close by rememberUpdatedState(onSelectionClosed)
    val accent = MiuixTheme.colorScheme.primary
    val colors = remember(accent) { TextSelectionColors(accent, accent.copy(alpha = .28f)) }
    val focus = remember { FocusRequester() }
    val toolbar = LocalTextToolbar.current
    val clipboard = LocalClipboardManager.current
    var field by remember(body) { mutableStateOf(TextFieldValue(body, TextRange(0, body.length))) }
    var bounds by remember { mutableStateOf(Rect.Zero) }
    var focused by remember { mutableStateOf(false) }
    CompositionLocalProvider(LocalTextSelectionColors provides colors) {
        BasicTextField(
            value = field, readOnly = true,
            onValueChange = { value ->
                field = value
                if (value.selection.collapsed) close()
            },
            textStyle = TextStyle(color = color, fontSize = 12.sp, lineHeight = 18.sp),
            modifier = modifier.focusRequester(focus).onFocusChanged {
                if (focused && !it.isFocused) close()
                focused = it.isFocused
            }.onGloballyPositioned { bounds = it.boundsInRoot() },
        )
    }
    LaunchedEffect(body) {
        focus.requestFocus()
        snapshotFlow { focused && !bounds.isEmpty }.first { it }
        withFrameNanos { }
        if (focused && !field.selection.collapsed) {
            toolbar.showMenu(bounds, onCopyRequested = {
                val range = field.selection
                clipboard.setText(AnnotatedString(body.substring(range.min, range.max)))
                close()
            })
        }
    }
    DisposableEffect(toolbar) { onDispose { toolbar.hide() } }
}

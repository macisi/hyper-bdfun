package com.aritxonly.bdfun.ui


import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.input.ImeAction
import com.aritxonly.teakui.rememberSyncedTextFieldState
import top.yukonga.miuix.kmp.theme.MiuixTheme


@Composable
internal fun androidx.compose.foundation.layout.RowScope.HomeSearchEditor(search: HomeTopBarSearch, actions: HomeTopBarActions) {
    val searchResultsVisible = search.resultsVisible
    val searchQuery = search.query
    val onQueryChange = actions.onQueryChange
    val onSubmitSearch = actions.onSubmitSearch
    val focusRequester = remember { FocusRequester() }
    val focusManager = androidx.compose.ui.platform.LocalFocusManager.current
    val keyboard = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
    var hasShownResults by remember { mutableStateOf(false) }
    val editorState = rememberSyncedTextFieldState(searchQuery, onQueryChange)
    LaunchedEffect(searchResultsVisible, search.focusRequested, search.dormant) {
        if (search.dormant) {
            hasShownResults = false
            return@LaunchedEffect
        }
        if (searchResultsVisible) {
            hasShownResults = true
            // 提交搜索后进入结果页：主动退出输入框并收起输入法。
            focusManager.clearFocus()
            keyboard?.hide()
        } else if (search.focusRequested || (!hasShownResults && search.autoFocus)) {
            if (search.focusRequested) {
                editorState.setTextAndPlaceCursorAtEnd(searchQuery)
            }
            runCatching { focusRequester.requestFocus() }
            keyboard?.show()
            if (search.focusRequested) actions.onFocusRequestConsumed()
        }
    }
    BasicTextField(
        enabled = !search.dormant,
        state = editorState,
        lineLimits = TextFieldLineLimits.SingleLine,
        textStyle = ComposerTextStyle.copy(
            color = MiuixTheme.colorScheme.onBackground,
        ),
        cursorBrush = SolidColor(MiuixTheme.colorScheme.primary),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        onKeyboardAction = { onSubmitSearch() },
        modifier = Modifier.weight(1f).focusRequester(focusRequester),
        decorator = { innerTextField ->
            if (editorState.text.isEmpty()) {
                Text(
                    text = search.placeholder,
                    color = MiuixTheme.colorScheme.onBackgroundVariant,
                    style = ComposerTextStyle,
                    maxLines = 1,
                )
            }
            innerTextField()
        },
    )
}

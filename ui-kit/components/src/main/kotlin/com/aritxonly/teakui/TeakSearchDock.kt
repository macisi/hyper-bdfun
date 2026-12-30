@file:OptIn(com.aritxonly.teakui.adapter.ThemeImplementation::class)

package com.aritxonly.teakui

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import com.aritxonly.teakui.adapter.LocalThemeAdapter
import com.aritxonly.teakui.theme.TeakUiStyle

/** 底部搜索框。页面持有查询和展开状态，组件处理输入法、清除按钮及浮动材质。 */
@Composable
fun TeakSearchDock(
    query: String,
    active: Boolean,
    placeholder: String,
    onActivate: () -> Unit,
    onQueryChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    activePlaceholder: String = placeholder,
    onSearch: (String) -> Unit = {},
) {
    val keyboard = LocalSoftwareKeyboardController.current
    LocalThemeAdapter.current.SearchDock(
        query = if (active) query else "",
        active = active,
        hint = if (active) activePlaceholder else placeholder,
        onActivate = onActivate,
        onQueryChange = onQueryChange,
        onSearch = { value ->
            keyboard?.hide()
            onSearch(value)
        },
        compact = TeakUiStyle.isClassic,
        modifier = modifier.fillMaxWidth().imePadding().navigationBarsPadding(),
    )
}

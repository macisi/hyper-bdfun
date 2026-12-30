package com.aritxonly.bdfun.ui

import androidx.compose.runtime.Composable
import com.aritxonly.bdfun.feature.library.application.LibrarySearchState

/**
 * 媒体库搜索栏：直接复用首页点搜索后的顶栏（同一套玻璃胶囊、返回键、字号和清除按钮）。
 */
@Composable
internal fun LibrarySearchHeader(
    title: String,
    state: LibrarySearchState,
    actions: LibrarySearchActions,
) {
    HomeTopBar(
        content = HomeTopBarContent(profile = null),
        search = HomeTopBarSearch(
            active = true,
            query = state.draft,
            placeholder = "搜索$title",
        ),
        actions = HomeTopBarActions(
            onSearch = {},
            onOpenMessages = {},
            onOpenProfile = {},
            onQueryChange = actions.onDraftChange,
            onSubmitSearch = actions.onSubmit,
            onCancelSearch = actions.onBack,
            onClearQuery = actions.onClearInput,
        ),
    )
}

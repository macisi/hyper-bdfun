@file:OptIn(ThemeImplementation::class)
package com.aritxonly.teakui

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.Composable
import com.aritxonly.teakui.adapter.*

sealed interface TeakPageScroll {
    data class Column(val state: ScrollState) : TeakPageScroll
    data class List(val state: LazyListState) : TeakPageScroll
    data class Grid(val state: LazyGridState) : TeakPageScroll
}

fun teakScroll(state: ScrollState): TeakPageScroll = TeakPageScroll.Column(state)
fun teakScroll(state: LazyListState): TeakPageScroll = TeakPageScroll.List(state)
fun teakScroll(state: LazyGridState): TeakPageScroll = TeakPageScroll.Grid(state)

@Composable
fun TeakPage(
    title: String,
    scroll: TeakPageScroll? = null,
    onBack: (() -> Unit)? = null,
    content: @Composable (PaddingValues) -> Unit,
) = LocalThemeAdapter.current.CustomPage(title, scroll, onBack, content)


@Composable
fun TeakPage(
    title: String,
    scroll: TeakPageScroll? = null,
    onBack: (() -> Unit)? = null,
    background: @Composable () -> Unit,
    content: @Composable (PaddingValues) -> Unit,
) = LocalThemeAdapter.current.CustomPage(title, scroll, onBack, content, background)

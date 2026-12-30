@file:OptIn(ThemeImplementation::class)
package com.aritxonly.teakui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.aritxonly.teakui.adapter.*

data class TeakHeaderSegments(
    val labels: List<String>,
    val selected: Int,
    val onSelect: (Int) -> Unit,
    val leading: TeakBarAction,
    val trailing: TeakBarAction,
    val modifier: Modifier = Modifier,
    val position: State<Float>? = null,
    val maxDisplay: SegmentMaxDisplay = SegmentMaxDisplay.All,
) {
    init {
        require(labels.size >= 2 && selected in labels.indices)
    }
}

@Composable
fun TeakNavigationScaffold(
    title: String,
    tabs: List<TeakTab>,
    selected: String,
    onSelect: (String) -> Unit,
    action: TeakAction? = null,
    onBack: (() -> Unit)? = null,
    content: LazyListScope.() -> Unit,
) = TeakNavigationScaffold(title, tabs, selected, onSelect, action, onBack, null, {}, content)

@Composable
fun TeakNavigationScaffold(
    title: String,
    tabs: List<TeakTab>,
    selected: String,
    onSelect: (String) -> Unit,
    action: TeakAction? = null,
    onBack: (() -> Unit)? = null,
    segments: TeakHeaderSegments?,
    overlays: @Composable () -> Unit = {},
    content: LazyListScope.() -> Unit,
) {
    require(tabs.map { it.key }.distinct().size == tabs.size && tabs.any { it.key == selected })
    BoxWithConstraints(Modifier.fillMaxSize()) {
        if (maxWidth >= 840.dp || (maxWidth >= 600.dp && maxHeight < maxWidth)) {
            Row {
                LocalThemeAdapter.current.Rail(tabs, selected, onSelect, action)
                Box(Modifier.weight(1f)) { LocalThemeAdapter.current.Page(title, onBack, {}, overlays, null, segments, null, content) }
            }
        } else {
            LocalThemeAdapter.current.Page(title, onBack, { TeakTabBar(tabs, selected, onSelect, action) }, overlays, null, segments, null, content)
        }
    }
}


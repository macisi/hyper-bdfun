@file:OptIn(ThemeImplementation::class)
package com.aritxonly.teakui

import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import com.aritxonly.teakui.adapter.*

enum class ThemeMode { Material3, Hyper, Origin, Color }

enum class ActionTone { Neutral, Accent }
data class TeakOption<T>(val value: T, val label: String)
data class TeakTab(val key: String, val label: String, val icon: ImageVector)
data class TeakBarAction(val label: String, val icon: ImageVector, val onClick: () -> Unit)
data class TeakAction(
    val label: String,
    val icon: ImageVector,
    val tone: ActionTone,
    val onClick: () -> Unit,
    val glassColor: Color?,
) {
    constructor(label: String, icon: ImageVector, tone: ActionTone, onClick: () -> Unit) :
        this(label, icon, tone, onClick, null)
}

@Composable
fun TeakListPage(
    title: String,
    onBack: (() -> Unit)? = null,
    bottomBar: @Composable () -> Unit = {},
    overlays: @Composable () -> Unit = {},
    content: LazyListScope.() -> Unit,
) = TeakListPage(title, onBack, bottomBar, overlays, null, content)

@Composable
fun TeakListPage(
    title: String,
    onBack: (() -> Unit)? = null,
    bottomBar: @Composable () -> Unit = {},
    overlays: @Composable () -> Unit = {},
    topBarAction: TeakBarAction?,
    content: LazyListScope.() -> Unit,
) = LocalThemeAdapter.current.Page(title, onBack, bottomBar, overlays, topBarAction, null, null, content)

@Composable
fun TeakListPage(
    title: String,
    segments: TeakHeaderSegments,
    overlays: @Composable () -> Unit = {},
    content: LazyListScope.() -> Unit,
) = LocalThemeAdapter.current.Page(title, null, {}, overlays, null, segments, null, content)

@Composable
fun TeakSettingsPage(
    title: String,
    onBack: (() -> Unit)? = null,
    content: LazyListScope.() -> Unit,
) = TeakSettingsPage(title, onBack, null, content)

@Composable
fun TeakSettingsPage(
    title: String,
    onBack: (() -> Unit)? = null,
    topBarAction: TeakBarAction?,
    content: LazyListScope.() -> Unit,
) = TeakListPage(title, onBack, topBarAction = topBarAction, content = content)

fun LazyListScope.section(title: String, content: TeakSectionScope.() -> Unit) {
    val rows = TeakSectionScope().apply(content).rows
    item { TeakSectionContent { LocalThemeAdapter.current.Group(title, rows) } }
}

class TeakSectionScope internal constructor() {
    internal val rows = mutableListOf<@Composable () -> Unit>()

    fun Toggle(title: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit, description: String? = null) {
        rows.add { LocalThemeAdapter.current.Switch(title, description, checked, onCheckedChange) }
    }

    fun <T> Picker(title: String, options: List<TeakOption<T>>, selection: T, onSelect: (T) -> Unit) {
        require(options.distinctBy { it.value }.size == options.size) { "Picker values must be unique" }
        if (options.isEmpty()) return
        val index = options.indexOfFirst { it.value == selection }
        require(index >= 0) { "Selection must exist in options" }
        rows.add { LocalThemeAdapter.current.Picker(title, options.map { it.label }, index) { onSelect(options[it].value) } }
    }

    fun NavigationRow(title: String, value: String = "", onClick: () -> Unit) =
        NavigationRow(title, value, null, onClick)

    fun NavigationRow(title: String, value: String = "", leading: (@Composable () -> Unit)?, onClick: () -> Unit) {
        rows.add { LocalThemeAdapter.current.Row(title, value, onClick, leading) }
    }

    fun ActionRow(title: String, value: String = "", onClick: () -> Unit) {
        rows.add { LocalThemeAdapter.current.Action(title, value, onClick) }
    }

    fun Disclosure(title: String, expanded: Boolean, onExpandedChange: (Boolean) -> Unit, content: TeakSectionScope.() -> Unit) {
        ActionRow(title, if (expanded) "收起" else "展开") { onExpandedChange(!expanded) }
        if (expanded) content()
    }

    fun ValueRow(title: String, value: String) {
        rows.add { LocalThemeAdapter.current.Row(title, value, null) }
    }

    fun TextField(title: String, value: String, onChange: (String) -> Unit) {
        rows.add { LocalThemeAdapter.current.Input(title, value, onChange) }
    }

    fun content(block: @Composable () -> Unit) { rows.add(block) }
}

@Composable
fun TeakTabBar(tabs: List<TeakTab>, selected: String, onSelect: (String) -> Unit, action: TeakAction? = null) {
    require(tabs.distinctBy { it.key }.size == tabs.size && tabs.any { it.key == selected })
    LocalThemeAdapter.current.Dock(tabs, selected, onSelect, action)
}


/** 使用页面持有的列表状态，在切换主导航时保留阅读位置。 */
@Composable
fun TeakListPage(
    title: String,
    listState: androidx.compose.foundation.lazy.LazyListState,
    segments: TeakHeaderSegments? = null,
    topBarAction: TeakBarAction? = null,
    bottomBar: @Composable () -> Unit = {},
    content: LazyListScope.() -> Unit,
) = LocalThemeAdapter.current.Page(title, null, bottomBar, {}, topBarAction, segments, listState, content)

/** 固定于视口的业务背景，与列表一起参与顶栏和底栏的材质采样。 */
@Composable
fun TeakListPage(
    title: String,
    listState: androidx.compose.foundation.lazy.LazyListState,
    segments: TeakHeaderSegments? = null,
    topBarAction: TeakBarAction? = null,
    bottomBar: @Composable () -> Unit = {},
    background: @Composable () -> Unit,
    edgeToEdgeContent: Boolean = false,
    content: LazyListScope.() -> Unit,
) = LocalThemeAdapter.current.Page(title, null, bottomBar, {}, topBarAction, segments, listState,
    content, background, edgeToEdgeContent)

@Composable
fun TeakNavigationRail(tabs: List<TeakTab>, selected: String, onSelect: (String) -> Unit) =
    LocalThemeAdapter.current.Rail(tabs, selected, onSelect, null)

package com.aritxonly.teakui.adapter

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.aritxonly.teakui.PresetButton

@ThemeImplementation
interface ControlRenderer {
    @Composable fun SearchDock(query: String, active: Boolean, hint: String, onActivate: () -> Unit,
        onQueryChange: (String) -> Unit, onSearch: (String) -> Unit, compact: Boolean, modifier: Modifier)
    @Composable fun MenuItem(text: String, onClick: () -> Unit, enabled: Boolean, selected: Boolean, contentColor: androidx.compose.ui.graphics.Color?)
    @Composable fun Loading(modifier: Modifier)
    @Composable fun Refresh(refreshing: Boolean, onRefresh: () -> Unit, content: @Composable () -> Unit)
    @Composable fun OverlayHost(containerColor: androidx.compose.ui.graphics.Color?, content: @Composable () -> Unit)
    @Composable fun IconAction(onClick: () -> Unit, enabled: Boolean, content: @Composable () -> Unit)
    @Composable fun Button(label: String, click: () -> Unit, modifier: Modifier, enabled: Boolean)
    @Composable fun Check(checked: Boolean, change: (Boolean) -> Unit, modifier: Modifier)
    @Composable fun ToggleControl(checked: Boolean, change: (Boolean) -> Unit, modifier: Modifier)
    @Composable fun Level(value: Float, change: (Float) -> Unit, modifier: Modifier, range: ClosedFloatingPointRange<Float>, enabled: Boolean = true)
}

@ThemeImplementation
interface OverlayRenderer {
    @Composable fun Alert(visible: Boolean, title: String, message: String?, dismiss: () -> Unit,
        body: (@Composable () -> Unit)?, actions: @Composable () -> Unit)
    @Composable fun AlertButton(button: PresetButton, modifier: Modifier)
    @Composable fun Sheet(visible: Boolean, title: String, dismiss: () -> Unit, content: @Composable () -> Unit)
}


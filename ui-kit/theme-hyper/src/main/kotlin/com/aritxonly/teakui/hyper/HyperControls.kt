package com.aritxonly.teakui.hyper

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.Modifier
import androidx.compose.ui.state.ToggleableState
import com.aritxonly.teakui.adapter.*
import com.aritxonly.teakui.PresetButton
import com.aritxonly.teakui.PresetButtonRole
import com.aritxonly.teakui.PresetButtonColors
import androidx.compose.ui.unit.dp
import top.yukonga.miuix.kmp.basic.*
import androidx.compose.foundation.layout.*
import com.aritxonly.teakui.modal.MiuixDialog
import top.yukonga.miuix.kmp.theme.MiuixTheme
import com.aritxonly.teakui.modal.MiuixBottomSheet

@ThemeImplementation
internal object HyperControls : ControlRenderer, OverlayRenderer {
    @Composable
    override fun SearchDock(query: String, active: Boolean, hint: String, onActivate: () -> Unit,
        onQueryChange: (String) -> Unit, onSearch: (String) -> Unit, compact: Boolean, modifier: Modifier) =
        HyperSearchDock(query, active, hint, onActivate, onQueryChange, onSearch, compact, modifier)

    @Composable override fun MenuItem(text: String, onClick: () -> Unit, enabled: Boolean, selected: Boolean, contentColor: Color?) {
        top.yukonga.miuix.kmp.glass.GlassPopupItem(
            text = text, onClick = onClick, enabled = enabled, selected = selected,
            contentColor = contentColor ?: top.yukonga.miuix.kmp.theme.MiuixTheme.colorScheme.onSurfaceContainer,
        )
    }

    @Composable override fun OverlayHost(containerColor: Color?, content: @Composable () -> Unit) {
        Scaffold(containerColor = containerColor ?: MiuixTheme.colorScheme.surface, contentWindowInsets = WindowInsets(0, 0, 0, 0)) { content() }
    }

    @Composable override fun IconAction(onClick: () -> Unit, enabled: Boolean, content: @Composable () -> Unit) =
        IconButton(onClick = onClick, enabled = enabled) { content() }

    @Composable override fun Loading(modifier: Modifier) = CircularProgressIndicator(modifier)

    @Composable override fun Refresh(refreshing: Boolean, onRefresh: () -> Unit, content: @Composable () -> Unit) =
        PullToRefresh(isRefreshing = refreshing, onRefresh = onRefresh, modifier = Modifier.fillMaxSize(),
            refreshTexts = listOf("下拉刷新", "松开刷新", "正在刷新", "刷新完成"), content = content)

    @Composable override fun Button(label: String, click: () -> Unit, modifier: Modifier, enabled: Boolean) {
        top.yukonga.miuix.kmp.basic.Button(onClick = click, modifier = modifier, enabled = enabled) { Text(label) }
    }

    @Composable override fun Check(checked: Boolean, change: (Boolean) -> Unit, modifier: Modifier) =
        Checkbox(ToggleableState(checked), { change(!checked) }, modifier)

    @Composable override fun ToggleControl(checked: Boolean, change: (Boolean) -> Unit, modifier: Modifier) =
        Switch(checked, change, modifier)

    @Composable override fun Level(value: Float, change: (Float) -> Unit, modifier: Modifier, range: ClosedFloatingPointRange<Float>, enabled: Boolean) =
        Slider(value, change, modifier, valueRange = range, enabled = enabled)

    @Composable override fun Alert(visible: Boolean, title: String, message: String?, dismiss: () -> Unit,
        body: (@Composable () -> Unit)?, actions: @Composable () -> Unit) {
        MiuixDialog(show = visible, title = title, summary = message, onDismissRequest = dismiss) {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (body != null) Box(Modifier.weight(1f, fill = false)) { body() }
                Box(Modifier.fillMaxWidth().padding(top = if (body == null) 12.dp else 0.dp)) { actions() }
            }
        }
    }

    @Composable override fun AlertButton(button: PresetButton, modifier: Modifier) {
        val theme = MiuixTheme.colorScheme
        val colors = button.color ?: when (button.role) {
            PresetButtonRole.PRIMARY -> PresetButtonColors(theme.primary, theme.onPrimary)
            PresetButtonRole.NORMAL -> PresetButtonColors(theme.secondary, theme.onSurface)
            PresetButtonRole.WARNING -> PresetButtonColors(theme.secondary, theme.error)
            PresetButtonRole.ERROR -> PresetButtonColors(theme.error, theme.onError)
        }
        top.yukonga.miuix.kmp.basic.Button(onClick = button.onClick, modifier = modifier,
            colors = ButtonDefaults.buttonColors(color = colors.containerColor, contentColor = colors.contentColor)) {
            Text(button.name, color = colors.contentColor)
        }
    }

    @Composable override fun Sheet(visible: Boolean, title: String, dismiss: () -> Unit, content: @Composable () -> Unit) {
        MiuixBottomSheet(show = visible, title = title, onDismissRequest = dismiss) { padding -> Box(Modifier.padding(padding)) { content() } } 
    }
}

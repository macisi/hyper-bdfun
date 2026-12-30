package com.aritxonly.teakui.hyper

import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.sp
import com.aritxonly.teakui.material.LocalTeakBackdrop
import com.aritxonly.teakui.settings.TeakDebugLog
import com.aritxonly.teakui.theme.TeakUiStyle
import top.yukonga.miuix.kmp.glass.GlassDropdownPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
internal fun HyperSettingsDropdown(
    title: String, description: String, options: List<String>, selected: Int, onSelected: (Int) -> Unit,
    modifier: Modifier, panelWidth: Dp, closedValue: String?, onOpen: (() -> Unit)?,
) {
    if (TeakUiStyle.isClassic && com.aritxonly.teakui.theme.LocalTeakPredictiveBackEnabled.current) {
        PredictiveClassicDropdown(title, description, options, selected, onSelected, modifier, panelWidth, closedValue, onOpen)
        return
    }
    // 经典样式使用 Miuix 的普通 Overlay 下拉，平面菜单不带玻璃和圆角浮层。
    if (TeakUiStyle.isClassic) {
        top.yukonga.miuix.kmp.preference.OverlayDropdownPreference(
            items = options,
            selectedIndex = selected.coerceIn(0, options.lastIndex),
            title = title,
            modifier = modifier,
            summary = description.takeIf { it.isNotBlank() },
            showValue = true,
            renderInRootScaffold = true,
            onExpandedChange = { if (it) onOpen?.invoke() },
            onSelectedIndexChange = onSelected,
        )
        return
    }
    // 设置页的二级菜单统一使用玻璃版；没有可采样背景时由组件自己退化为纯色。
    val backdrop = LocalTeakBackdrop.current
    GlassDropdownPreference(
        onSelectedIndexChange = onSelected,
        items = options,
        selectedIndex = selected.coerceIn(0, options.lastIndex),
        title = title,
        backdrop = backdrop,
        modifier = modifier,
        summary = description.takeIf { it.isNotBlank() },
        showValue = true,
        renderInRootScaffold = false,
        onExpandedChange = { expanded ->
            if (expanded) onOpen?.invoke()
            if (TeakDebugLog.enabled) {
                TeakDebugLog.record(
                    "MENU",
                    "glass title=$title expanded=$expanded options=${options.size} " +
                        "selected=$selected backdrop=${backdrop != null}",
                )
            }
        },
    )
}

@Composable
private fun PredictiveClassicDropdown(
    title: String, description: String, options: List<String>, selected: Int,
    onSelected: (Int) -> Unit, modifier: Modifier, panelWidth: Dp,
    closedValue: String?, onOpen: (() -> Unit)?,
) {
    var expanded by remember { mutableStateOf(false) }
    var bounds by remember { mutableStateOf(androidx.compose.ui.geometry.Rect.Zero) }
    top.yukonga.miuix.kmp.basic.BasicComponent(
        title = title,
        summary = description.takeIf { it.isNotBlank() },
        modifier = modifier.onGloballyPositioned { bounds = it.boundsInWindow() },
        endActions = {
            top.yukonga.miuix.kmp.basic.Text(
                text = closedValue ?: options.getOrNull(selected).orEmpty(),
                color = MiuixTheme.colorScheme.onSurfaceVariantActions,
                fontSize = 14.sp,
            )
        },
        onClick = { expanded = true; onOpen?.invoke() },
    )
    com.aritxonly.teakui.modal.TeakAnchoredGlassMenu(
        visible = expanded, onDismiss = { expanded = false }, anchorInWindow = bounds,
        minWidth = panelWidth, maxWidth = panelWidth,
    ) {
        options.forEachIndexed { index, option ->
            com.aritxonly.teakui.TeakMenuItem(
                text = option, selected = selected == index,
                onClick = { expanded = false; onSelected(index) },
            )
        }
    }
}

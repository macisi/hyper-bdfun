@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.aritxonly.teakui.hyper

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import com.aritxonly.teakui.TeakPageScroll
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.unit.dp
import androidx.compose.ui.layout.onSizeChanged
import com.aritxonly.teakui.chrome.*
import com.aritxonly.teakui.material.TeakGlassFloatingActionButton
import com.aritxonly.teakui.navigation.*
import com.aritxonly.teakui.settings.*
import com.aritxonly.teakui.TeakTab
import com.aritxonly.teakui.TeakAction
import com.aritxonly.teakui.ActionTone
import com.aritxonly.teakui.adapter.*
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.theme.*

@ThemeImplementation
object HyperAdapter : ThemeAdapter, TopBarRenderer by HyperTopBars, com.aritxonly.teakui.TeakFormControls by HyperForm, MaterialRenderer by HyperMaterial, ControlRenderer by HyperControls, OverlayRenderer by HyperControls {
    override val useSegmentForPagerTabs = false

    @Composable override fun Segment(labels: List<String>, selected: Int, select: (Int) -> Unit,
        modifier: Modifier, material: Boolean, position: androidx.compose.runtime.State<Float>?, overflowSlots: Int?) {
        HyperSegment(labels, selected, select, modifier, material, position, overflowSlots)
    }

    @Composable override fun Segment(labels: List<String>, selected: Int, select: (Int) -> Unit,
        modifier: Modifier, material: Boolean, position: androidx.compose.runtime.State<Float>?, overflowSlots: Int?, fullWidth: Boolean) {
        HyperSegment(labels, selected, select, modifier, material, position, overflowSlots, fullWidth)
    }

    override val colors: com.aritxonly.teakui.TeakColors @Composable get() = MiuixTheme.colorScheme.let {
        com.aritxonly.teakui.TeakColors(it.primary, it.surfaceContainer, it.onBackground, it.onBackgroundVariant)
    }
    override val body: androidx.compose.ui.text.TextStyle @Composable get() = MiuixTheme.textStyles.main

    @Composable override fun CustomPage(title: String, scroll: TeakPageScroll?, back: (() -> Unit)?, content: @Composable (PaddingValues) -> Unit,
        background: @Composable () -> Unit) {
        val state = rememberTeakPageScrollState()
        when (scroll) {
            is TeakPageScroll.List -> TrackTeakPageScroll(scroll.state, state)
            is TeakPageScroll.Column -> TrackTeakPageScroll(scroll.state, state)
            is TeakPageScroll.Grid -> TrackTeakPageScroll(scroll.state, state)
            null -> Unit
        }
        TeakPageScaffold(title = title, onBack = { back?.invoke() }, showBackButton = back != null,
            pageState = state, background = background, titleAlwaysVisible = true, backgroundColor = MiuixTheme.colorScheme.background) {
            content(PaddingValues(top = WindowInsets.statusBarsIgnoringVisibility.asPaddingValues().calculateTopPadding() + 64.dp,
                bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()))
        }
    }

    @Composable override fun Page(title: String, back: (() -> Unit)?, dock: @Composable () -> Unit, overlays: @Composable () -> Unit, action: com.aritxonly.teakui.TeakBarAction?, segments: com.aritxonly.teakui.TeakHeaderSegments?, listState: androidx.compose.foundation.lazy.LazyListState?, content: LazyListScope.() -> Unit,
        background: @Composable () -> Unit, edgeToEdgeContent: Boolean) {
        val state = rememberTeakPageScrollState()
        var dockHeight by remember { mutableIntStateOf(0) }
        val density = androidx.compose.ui.platform.LocalDensity.current
        TeakPageScaffold(title = title.takeIf { segments == null }, onBack = { back?.invoke() }, showBackButton = back != null && segments == null,
            topBarLeading = { segments?.leading?.let { HeaderAction(it) } },
            topBarCenter = {
                if (segments != null) BoxWithConstraints {
                    val width = if (segments.labels.size <= 2) minOf(maxWidth * .5f, 240.dp)
                        else (maxWidth - 100.dp).coerceAtLeast(1.dp)
                    com.aritxonly.teakui.TeakSegmentedBar(segments.labels, segments.selected, segments.onSelect,
                        Modifier.widthIn(max = width).then(segments.modifier), segments.position, segments.maxDisplay)
                }
            },
            topBarActions = {
                (segments?.trailing ?: action)?.let { HeaderAction(it) }
            },
            background = background, menuOverlay = { overlays() }, pageState = state, backgroundColor = MiuixTheme.colorScheme.background,
            overlay = {
                Box(Modifier.align(Alignment.BottomCenter).onSizeChanged { dockHeight = it.height }) { dock() }
            },
        ) {
            val list = listState ?: key(segments?.selected) { rememberLazyListState() }
            TrackTeakPageScroll(list, state)
            LazyColumn(state = list, modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(
                start = if (edgeToEdgeContent) 0.dp else 16.dp, end = if (edgeToEdgeContent) 0.dp else 16.dp, top = WindowInsets.statusBarsIgnoringVisibility.asPaddingValues().calculateTopPadding() + 8.dp,
                bottom = maxOf(WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding(), with(density) { dockHeight.toDp() }) + 16.dp,
            )) {
                item(key = "teak.page.large-title") {
                    if (title.isEmpty()) Spacer(Modifier.height(TeakChromeDefaults.TopOverlayHeight))
                    else TeakLargeTitle(title, pageState = state, showOnWide = segments != null)
                }
                content()
            }
        }
    }

    @Composable private fun HeaderAction(action: com.aritxonly.teakui.TeakBarAction) {
        TeakTopGlassButton(action.onClick) {
            Icon(action.icon, action.label, Modifier.size(22.dp), tint = MiuixTheme.colorScheme.onSurface)
        }
    }

    @Composable override fun Group(title: String, rows: List<@Composable () -> Unit>) {
        TeakSettingsCard(title) { rows.forEach { it() } }
    }
    @Composable override fun Switch(title: String, description: String?, checked: Boolean, change: (Boolean) -> Unit) =
        TeakSettingsSwitchRow(title, description.orEmpty(), checked, change)
    @Composable override fun Picker(title: String, labels: List<String>, index: Int, change: (Int) -> Unit) =
        TeakSettingsDropdownRow(title, options = labels, selected = index, onSelected = change)
    @Composable override fun Action(title: String, value: String, click: () -> Unit) {
        top.yukonga.miuix.kmp.basic.BasicComponent(title = title, onClick = click, endActions = { top.yukonga.miuix.kmp.basic.Text(value) })
    }

    @Composable override fun Row(title: String, value: String, click: (() -> Unit)?, leading: (@Composable () -> Unit)?) {
        if (click == null) TeakSettingsValueRow(title, value) else TeakSettingsActionRow(title, value, leading = leading, onClick = click)
    }
    @Composable override fun Input(title: String, value: String, change: (String) -> Unit) =
        if (com.aritxonly.teakui.LocalTeakFieldInSection.current) com.aritxonly.teakui.TeakPlainTextField(value, change, title)
        else TextField(state = com.aritxonly.teakui.rememberSyncedTextFieldState(value, change), label = title, modifier = Modifier.fillMaxWidth())

    @Composable override fun AdaptiveDock(items: List<com.aritxonly.teakui.AdaptiveDockItem>, selected: String,
        select: (String) -> Unit, modifier: Modifier, selectedColor: androidx.compose.ui.graphics.Color,
        action: (@Composable () -> Unit)?) = AdaptiveDock(items, selected, select, modifier, selectedColor, select, action)

    @Composable override fun AdaptiveDock(items: List<com.aritxonly.teakui.AdaptiveDockItem>, selected: String,
        select: (String) -> Unit, modifier: Modifier, selectedColor: androidx.compose.ui.graphics.Color,
        dragSelect: (String) -> Unit, action: (@Composable () -> Unit)?) {
        Row(modifier, horizontalArrangement = Arrangement.spacedBy(TeakFloatingTabBarDefaults.DetachedSpacing),
            verticalAlignment = Alignment.CenterVertically) {
            val mapped = items.map {
                TeakFloatingTabItem(it.key, it.label,
                    com.aritxonly.teakui.icons.rememberAntialiasedIconPainter(rememberVectorPainter(it.selectedIcon)),
                    com.aritxonly.teakui.icons.rememberAntialiasedIconPainter(rememberVectorPainter(it.icon)),
                    it.enabled, it.iconScale, it.badge)
            }
            TeakFloatingTabBar(mapped, selected, { select(it.key) }, Modifier.weight(1f, fill = false),
                layout = TeakFloatingTabLayout.Stacked, selectedContentColor = selectedColor,
                onItemDragged = { dragSelect(it.key) })
            if (action != null) action()
        }
    }

    @Composable override fun Rail(tabs: List<TeakTab>, selected: String, select: (String) -> Unit, action: TeakAction?) {
        Column(Modifier.systemBarsPadding().padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            val items = tabs.map {
                val painter = com.aritxonly.teakui.icons.rememberAntialiasedIconPainter(rememberVectorPainter(it.icon))
                TeakFloatingTabItem(it.key, it.label, painter, painter)
            }
            TeakNavigationRail(items, selected, { select(it.key) })
            if (action != null) DetachedAction(action)
        }
    }

    @Composable override fun Dock(tabs: List<TeakTab>, selected: String, select: (String) -> Unit, action: TeakAction?) {
        AdaptiveDock(tabs.map { com.aritxonly.teakui.AdaptiveDockItem(it.key, it.label, it.icon) },
            selected, select, Modifier.navigationBarsPadding().padding(horizontal = 12.dp, vertical = 8.dp),
            Color.Unspecified, action?.let { { DetachedAction(it) } })
    }

    @Composable private fun DetachedAction(action: TeakAction) {
        val colors = MiuixTheme.colorScheme
        val customFill = action.glassColor?.takeIf { it.isSpecified }
        val neutral = action.tone == ActionTone.Neutral && customFill == null
        val ink = when {
            customFill != null -> if (customFill.luminance() > .179f) Color.Black else Color.White
            neutral -> colors.onBackground
            else -> colors.onPrimary
        }
        TeakGlassFloatingActionButton(
            size = TeakFloatingTabBarDefaults.CurrentHeight,
            onClick = action.onClick, neutralTint = neutral,
            containerColor = customFill ?: androidx.compose.material3.MaterialTheme.colorScheme.primary,
            contentColor = ink,
        ) {
            Icon(action.icon, action.label, Modifier.size(TeakFloatingTabBarDefaults.DetachedIconSize),
                tint = androidx.compose.material3.LocalContentColor.current)
        }
    }
}

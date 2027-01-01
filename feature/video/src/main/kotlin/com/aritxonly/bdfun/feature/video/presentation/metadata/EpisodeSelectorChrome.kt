package com.aritxonly.bdfun.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aritxonly.bdfun.core.domain.EpisodeRangeBucket
import com.aritxonly.bdfun.core.domain.EpisodeSectionGroup
import com.aritxonly.bdfun.core.domain.EpisodeViewMode
import com.aritxonly.bdfun.design.BdFunPalette
import com.aritxonly.bdfun.design.hyperSheetCardColor
import com.aritxonly.teakui.icons.AppGlyph
import com.aritxonly.teakui.theme.rememberTeakTapFeedback
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Close1
import top.yukonga.miuix.kmp.icon.symbol.GridView
import top.yukonga.miuix.kmp.icon.symbol.ListView
import top.yukonga.miuix.kmp.icon.symbol.LocationPositioning
import top.yukonga.miuix.kmp.icon.symbol.Search
import top.yukonga.miuix.kmp.icon.symbol.Sort1
import top.yukonga.miuix.kmp.symbol.VariableSymbol
import top.yukonga.miuix.kmp.theme.MiuixTheme

internal data class EpisodeSelectorToolbarState(
    val viewMode: EpisodeViewMode,
    val canSearch: Boolean,
    val searchOpen: Boolean,
)

internal data class EpisodeHeaderControlsState(
    val subtitle: String,
    val sections: List<EpisodeSectionGroup>,
    val selectedSectionIndex: Int,
    val totalCount: Int,
    val reversed: Boolean,
    val ranges: List<EpisodeRangeBucket>,
    val activeRangeIndex: Int,
    val rangesExpanded: Boolean,
    val searchOpen: Boolean,
    val queryState: TextFieldState,
    val filteredCount: Int,
)

internal data class EpisodeChromeCallbacks(
    val onSelectSection: (Int) -> Unit,
    val onSelectRange: (EpisodeRangeBucket) -> Unit,
    val onToggleRangesExpanded: () -> Unit,
    val onCloseSearch: () -> Unit,
    val onToggleReverse: () -> Unit,
    val onLocateCurrent: () -> Unit,
)

@Composable
internal fun EpisodeSheetCloseButton(onClick: () -> Unit) {
    val colors = MiuixTheme.colorScheme
    val tapFeedback = rememberTeakTapFeedback()
    Box(
        modifier = Modifier.sizeIn(minWidth = 40.dp, minHeight = 40.dp).clip(CircleShape)
            .clickable(interactionSource = null, indication = null) { tapFeedback(); onClick() },
        contentAlignment = Alignment.Center,
    ) {
        AppGlyph(MiuixIcons.Symbol.Close1, colors.onBackground, size = 20.dp, contentDescription = "关闭")
    }
}

@Composable
internal fun EpisodeSelectorToolbar(
    state: EpisodeSelectorToolbarState,
    onToggleSearch: () -> Unit,
    onCycleViewMode: () -> Unit,
) {
    val nextModeIcon = if (state.viewMode == EpisodeViewMode.CoverList) MiuixIcons.Symbol.GridView else MiuixIcons.Symbol.ListView
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        if (state.canSearch) {
            ToolbarIconButton(MiuixIcons.Symbol.Search, "快速跳集", state.searchOpen, onToggleSearch)
        }
        ToolbarIconButton(nextModeIcon, "切换视图", false, onCycleViewMode)
    }
}

@Composable
private fun ToolbarIconButton(symbol: VariableSymbol, description: String, highlighted: Boolean, onClick: () -> Unit) {
    val colors = MiuixTheme.colorScheme
    val tapFeedback = rememberTeakTapFeedback()
    val tint = if (highlighted) BdFunPalette.MediaAccent else colors.onBackground
    Box(
        modifier = Modifier.sizeIn(minWidth = 40.dp, minHeight = 40.dp).clip(CircleShape)
            .clickable(interactionSource = null, indication = null) { tapFeedback(); onClick() },
        contentAlignment = Alignment.Center,
    ) {
        AppGlyph(symbol, tint, size = 20.dp, contentDescription = description)
    }
}

@Composable
internal fun EpisodeSelectorHeaderControls(
    state: EpisodeHeaderControlsState,
    callbacks: EpisodeChromeCallbacks,
) {
    val colors = MiuixTheme.colorScheme
    Column(modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (state.subtitle.isNotBlank()) {
            Text(
                text = state.subtitle,
                color = colors.onBackgroundVariant,
                fontSize = 12.sp,
                lineHeight = 16.sp,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp),
            )
        }
        AnimatedVisibility(visible = state.searchOpen) {
            EpisodeSearchBar(state.queryState, state.filteredCount, callbacks.onCloseSearch)
        }
        EpisodeSectionAndActionsRow(state, callbacks)
        if (!state.searchOpen && state.ranges.size > 1) {
            EpisodeRangeBarWithExpandPanel(
                ranges = state.ranges,
                activeRangeIndex = state.activeRangeIndex,
                expanded = state.rangesExpanded,
                style = EpisodeRangeBarStyle(
                    row = EpisodeRangeRowStyle(
                        startPadding = 16.dp,
                        endPadding = 6.dp,
                        barEndMargin = 12.dp,
                        chipSpacing = 8.dp,
                        chevronButtonSize = 36.dp,
                        chevronIconSize = 16.dp,
                        chevronTint = colors.onBackgroundVariant,
                        collapseDescription = "收起全部区间",
                        expandDescription = "展开全部区间",
                    ),
                    panel = EpisodeRangePanelStyle(
                        outerPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp),
                        cornerRadius = 16.dp,
                        background = hyperSheetCardColor(),
                        maxHeight = 196.dp,
                        innerPadding = 10.dp,
                        spacing = 8.dp,
                    ),
                ),
                onSelectRange = callbacks.onSelectRange,
                onToggleExpanded = callbacks.onToggleRangesExpanded,
            ) { label, selected, onClick, chipModifier ->
                EpisodeFilterChip(label, selected, accentSelected = true, onClick = onClick, modifier = chipModifier)
            }
        }
    }
}

@Composable
private fun EpisodeSearchBar(queryState: TextFieldState, filteredCount: Int, onClose: () -> Unit) {
    val colors = MiuixTheme.colorScheme
    val tapFeedback = rememberTeakTapFeedback()
    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.weight(1f).heightIn(min = 42.dp).clip(CircleShape)
                    .background(colors.surfaceContainerHigh).padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                AppGlyph(MiuixIcons.Symbol.Search, colors.onBackgroundVariant, size = 16.dp)
                BasicTextField(
                    state = queryState,
                    lineLimits = TextFieldLineLimits.SingleLine,
                    textStyle = TextStyle(color = colors.onBackground, fontSize = 14.sp),
                    cursorBrush = SolidColor(BdFunPalette.MediaAccent),
                    modifier = Modifier.weight(1f),
                    decorator = { inner ->
                        Box(contentAlignment = Alignment.CenterStart) {
                            if (queryState.text.isEmpty()) {
                                Text(
                                    text = "输入集号或关键词快速定位",
                                    color = colors.onBackgroundVariant,
                                    fontSize = 13.5.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            inner()
                        }
                    },
                )
                if (queryState.text.isNotEmpty()) {
                    Box(
                        modifier = Modifier.sizeIn(minWidth = 32.dp, minHeight = 32.dp).clip(CircleShape)
                            .clickable(interactionSource = null, indication = null) { tapFeedback(); queryState.clearText() },
                        contentAlignment = Alignment.Center,
                    ) {
                        AppGlyph(MiuixIcons.Symbol.Close1, colors.onBackgroundVariant, size = 16.dp, contentDescription = "清空搜索")
                    }
                }
            }
            Box(
                modifier = Modifier.heightIn(min = 36.dp).clip(CircleShape)
                    .clickable(interactionSource = null, indication = null) { tapFeedback(); onClose() }
                    .padding(horizontal = 6.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text("取消", color = colors.onBackgroundVariant, fontSize = 13.5.sp, fontWeight = FontWeight.Medium)
            }
        }
        if (queryState.text.isNotBlank()) {
            Text(text = "匹配 $filteredCount 条结果", color = colors.onBackgroundVariant, fontSize = 11.sp)
        }
    }
}

@Composable
private fun EpisodeSectionAndActionsRow(state: EpisodeHeaderControlsState, callbacks: EpisodeChromeCallbacks) {
    val colors = MiuixTheme.colorScheme
    val tapFeedback = rememberTeakTapFeedback()
    val rowState = rememberLazyListState()
    LaunchedEffect(state.selectedSectionIndex, state.sections.size) {
        if (state.selectedSectionIndex in state.sections.indices) rowState.animateScrollToItem(state.selectedSectionIndex)
    }
    Row(
        modifier = Modifier.fillMaxWidth().padding(end = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (state.sections.size > 1) {
            LazyRow(
                state = rowState,
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(start = 16.dp, end = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                itemsIndexed(state.sections, key = { idx, item -> "sec-${item.title}-$idx" }) { index, group ->
                    EpisodeFilterChip(
                        label = "${group.title} ${group.items.size}",
                        selected = index == state.selectedSectionIndex,
                        accentSelected = false,
                        onClick = { callbacks.onSelectSection(index) },
                    )
                }
            }
        } else {
            Text(
                text = "共 ${state.totalCount} 集",
                color = colors.onBackgroundVariant,
                fontSize = 12.sp,
                modifier = Modifier.weight(1f).padding(start = 16.dp),
            )
        }
        Row(
            modifier = Modifier.heightIn(min = 32.dp).clip(CircleShape)
                .clickable(interactionSource = null, indication = null) { tapFeedback(); callbacks.onToggleReverse() }
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            val reverseTint = if (state.reversed) BdFunPalette.MediaAccent else colors.onBackgroundVariant
            AppGlyph(MiuixIcons.Symbol.Sort1, reverseTint, size = 15.dp, contentDescription = if (state.reversed) "切回正序" else "倒序查看")
            Text(text = if (state.reversed) "倒序" else "正序", color = reverseTint, fontSize = 12.sp, fontWeight = FontWeight.Medium)
        }
        Box(
            modifier = Modifier.sizeIn(minWidth = 36.dp, minHeight = 36.dp).clip(CircleShape)
                .clickable(interactionSource = null, indication = null) { tapFeedback(); callbacks.onLocateCurrent() },
            contentAlignment = Alignment.Center,
        ) {
            AppGlyph(MiuixIcons.Symbol.LocationPositioning, colors.onBackgroundVariant, size = 16.dp, contentDescription = "定位当前集")
        }
    }
}

@Composable
private fun EpisodeFilterChip(
    label: String,
    selected: Boolean,
    accentSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MiuixTheme.colorScheme
    val isDark = colors.background.luminance() < 0.5f
    val tapFeedback = rememberTeakTapFeedback()
    val cardColor = hyperSheetCardColor()
    val container = when {
        selected && accentSelected -> BdFunPalette.MediaAccent.copy(alpha = if (isDark) 0.20f else 0.12f)
        selected && isDark -> colors.surfaceContainerHighest
        selected -> colors.onBackground.copy(alpha = 0.09f)
        else -> cardColor
    }
    val textColor = when {
        selected && accentSelected -> BdFunPalette.MediaAccent
        selected -> colors.onBackground
        else -> colors.onBackgroundVariant
    }
    Box(
        modifier = modifier.heightIn(min = 32.dp).clip(CircleShape).background(container)
            .clickable(interactionSource = null, indication = null) { tapFeedback(); onClick() }
            .padding(horizontal = 13.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = textColor,
            fontSize = 12.5.sp,
            lineHeight = 16.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

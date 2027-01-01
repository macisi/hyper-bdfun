package com.aritxonly.bdfun.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.aritxonly.bdfun.core.domain.EpisodeRangeBucket
import com.aritxonly.bdfun.design.HyperCornerShape
import com.aritxonly.teakui.icons.AppGlyph
import com.aritxonly.teakui.theme.rememberTeakTapFeedback
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.ChevronForward

internal data class EpisodeRangeRowStyle(
    val startPadding: Dp,
    val endPadding: Dp,
    val barEndMargin: Dp,
    val chipSpacing: Dp,
    val chevronButtonSize: Dp,
    val chevronIconSize: Dp,
    val chevronTint: Color,
    val collapseDescription: String = "收起区间",
    val expandDescription: String = "展开全部区间",
)

internal data class EpisodeRangePanelStyle(
    val outerPadding: PaddingValues,
    val cornerRadius: Dp,
    val background: Color,
    val maxHeight: Dp,
    val innerPadding: Dp,
    val spacing: Dp,
)

internal data class EpisodeRangeBarStyle(
    val row: EpisodeRangeRowStyle,
    val panel: EpisodeRangePanelStyle,
)

/** 选集弹层与全屏面板共用的分段区间栏与双列展开面板，仅通过样式与芯片槽位区分表面。 */
@Composable
internal fun EpisodeRangeBarWithExpandPanel(
    ranges: List<EpisodeRangeBucket>,
    activeRangeIndex: Int,
    expanded: Boolean,
    style: EpisodeRangeBarStyle,
    onSelectRange: (EpisodeRangeBucket) -> Unit,
    onToggleExpanded: () -> Unit,
    modifier: Modifier = Modifier,
    chip: @Composable (label: String, selected: Boolean, onClick: () -> Unit, chipModifier: Modifier) -> Unit,
) {
    val tapFeedback = rememberTeakTapFeedback()
    val rowState = rememberLazyListState()
    val arrowRotation by animateFloatAsState(if (expanded) -90f else 90f, label = "rangeArrow")
    LaunchedEffect(activeRangeIndex, ranges.size) {
        if (activeRangeIndex in ranges.indices) rowState.animateScrollToItem(activeRangeIndex)
    }
    val rowStyle = style.row
    val panelStyle = style.panel
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(end = rowStyle.barEndMargin),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            LazyRow(
                state = rowState,
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(start = rowStyle.startPadding, end = rowStyle.endPadding),
                horizontalArrangement = Arrangement.spacedBy(rowStyle.chipSpacing),
            ) {
                itemsIndexed(ranges, key = { _, bucket -> bucket.id }) { index, bucket ->
                    chip(bucket.label, index == activeRangeIndex, { onSelectRange(bucket) }, Modifier)
                }
            }
            Box(
                modifier = Modifier
                    .sizeIn(minWidth = rowStyle.chevronButtonSize, minHeight = rowStyle.chevronButtonSize)
                    .clip(CircleShape)
                    .clickable(interactionSource = null, indication = null) { tapFeedback(); onToggleExpanded() },
                contentAlignment = Alignment.Center,
            ) {
                AppGlyph(
                    MiuixIcons.Symbol.ChevronForward,
                    rowStyle.chevronTint,
                    size = rowStyle.chevronIconSize,
                    contentDescription = if (expanded) rowStyle.collapseDescription else rowStyle.expandDescription,
                    modifier = Modifier.graphicsLayer { rotationZ = arrowRotation },
                )
            }
        }
        AnimatedVisibility(visible = expanded) {
            val rows = ranges.withIndex().chunked(2)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(panelStyle.outerPadding)
                    .clip(HyperCornerShape(panelStyle.cornerRadius))
                    .background(panelStyle.background)
                    .heightIn(max = panelStyle.maxHeight)
                    .verticalScroll(rememberScrollState())
                    .padding(panelStyle.innerPadding),
                verticalArrangement = Arrangement.spacedBy(panelStyle.spacing),
            ) {
                rows.forEach { pair ->
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(panelStyle.spacing)) {
                        pair.forEach { indexed ->
                            chip(
                                indexed.value.label,
                                indexed.index == activeRangeIndex,
                                {
                                    onSelectRange(indexed.value)
                                    onToggleExpanded()
                                },
                                Modifier.weight(1f),
                            )
                        }
                        if (pair.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

package com.aritxonly.bdfun.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aritxonly.bdfun.core.domain.EpisodeCatalogItem
import com.aritxonly.bdfun.core.domain.EpisodeRangeBucket
import com.aritxonly.bdfun.core.domain.EpisodeSectionGroup
import com.aritxonly.bdfun.design.HyperCornerShape
import com.aritxonly.teakui.icons.AppGlyph
import com.aritxonly.teakui.theme.rememberTeakTapFeedback
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.GridView
import top.yukonga.miuix.kmp.icon.symbol.ListView
import top.yukonga.miuix.kmp.icon.symbol.Sort1
import top.yukonga.miuix.kmp.symbol.VariableSymbol

@Composable
internal fun FullscreenEpisodesHeaderBar(
    count: Int,
    gridMode: Boolean,
    reversed: Boolean,
    accentColor: Color,
    onToggleReverse: () -> Unit,
    onToggleGrid: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                start = PanelContentHorizontalInset,
                end = PanelContentHorizontalInset,
                top = PanelContentVerticalInset,
                bottom = 6.dp,
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = if (count <= 1) "当前视频为单集" else "共 $count 集",
            color = Color.White.copy(alpha = 0.65f),
            fontSize = 11.5.sp,
            modifier = Modifier.weight(1f),
        )
        if (count > 1) {
            FullscreenEpisodeToolButton(
                symbol = MiuixIcons.Symbol.Sort1,
                description = if (reversed) "切回正序" else "倒序查看",
                tint = if (reversed) accentColor else Color.White.copy(alpha = 0.85f),
                onClick = onToggleReverse,
            )
            FullscreenEpisodeToolButton(
                symbol = if (gridMode) MiuixIcons.Symbol.ListView else MiuixIcons.Symbol.GridView,
                description = if (gridMode) "切换列表视图" else "切换紧凑网格",
                tint = Color.White.copy(alpha = 0.85f),
                onClick = onToggleGrid,
            )
        }
    }
}

@Composable
private fun FullscreenEpisodeToolButton(
    symbol: VariableSymbol,
    description: String,
    tint: Color,
    onClick: () -> Unit,
) {
    val tapFeedback = rememberTeakTapFeedback()
    Box(
        modifier = Modifier
            .sizeIn(minWidth = 32.dp, minHeight = 32.dp)
            .clip(CircleShape)
            .clickable(interactionSource = null, indication = null) { tapFeedback(); onClick() },
        contentAlignment = Alignment.Center,
    ) {
        AppGlyph(symbol, tint, size = 16.dp, contentDescription = description)
    }
}

@Composable
internal fun FullscreenEpisodeSectionRow(
    sections: List<EpisodeSectionGroup>,
    selectedIndex: Int,
    accentColor: Color,
    onSelect: (Int) -> Unit,
) {
    val rowState = rememberLazyListState()
    LaunchedEffect(selectedIndex, sections.size) {
        if (selectedIndex in sections.indices) rowState.animateScrollToItem(selectedIndex)
    }
    LazyRow(
        state = rowState,
        modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp),
        contentPadding = PaddingValues(horizontal = PanelContentHorizontalInset),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        itemsIndexed(sections, key = { idx, s -> "fs-sec-${s.title}-$idx" }) { index, section ->
            FullscreenEpisodeChip(
                label = "${section.title} ${section.items.size}",
                selected = index == selectedIndex,
                accentColor = accentColor,
                onClick = { onSelect(index) },
            )
        }
    }
}

@Composable
internal fun FullscreenEpisodeRangeControls(
    ranges: List<EpisodeRangeBucket>,
    activeRangeIndex: Int,
    expanded: Boolean,
    accentColor: Color,
    onSelectRange: (EpisodeRangeBucket) -> Unit,
    onToggleExpanded: () -> Unit,
) {
    EpisodeRangeBarWithExpandPanel(
        ranges = ranges,
        activeRangeIndex = activeRangeIndex,
        expanded = expanded,
        style = EpisodeRangeBarStyle(
            row = EpisodeRangeRowStyle(
                startPadding = PanelContentHorizontalInset,
                endPadding = 4.dp,
                barEndMargin = 8.dp,
                chipSpacing = 6.dp,
                chevronButtonSize = 32.dp,
                chevronIconSize = 14.dp,
                chevronTint = Color.White.copy(alpha = 0.72f),
                collapseDescription = "收起区间",
                expandDescription = "展开全部区间",
            ),
            panel = EpisodeRangePanelStyle(
                outerPadding = PaddingValues(horizontal = PanelContentHorizontalInset, vertical = 4.dp),
                cornerRadius = 10.dp,
                background = Color.White.copy(alpha = 0.08f),
                maxHeight = 160.dp,
                innerPadding = 8.dp,
                spacing = 6.dp,
            ),
        ),
        onSelectRange = onSelectRange,
        onToggleExpanded = onToggleExpanded,
        modifier = Modifier.padding(bottom = 6.dp),
    ) { label, selected, onClick, chipModifier ->
        FullscreenEpisodeChip(
            label = label,
            selected = selected,
            accentColor = accentColor,
            onClick = onClick,
            modifier = chipModifier,
        )
    }
}

@Composable
internal fun FullscreenEpisodeGridCard(
    item: EpisodeCatalogItem,
    active: Boolean,
    accentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val tapFeedback = rememberTeakTapFeedback()
    val shape = HyperCornerShape(10.dp)
    val subLine = item.secondaryLabel.ifBlank { "${item.duration / 60}:${(item.duration % 60).toString().padStart(2, '0')}" }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .clip(shape)
            .background(if (active) accentColor.copy(alpha = 0.20f) else Color.White.copy(alpha = 0.07f))
            .then(if (active) Modifier.border(1.dp, accentColor.copy(alpha = 0.5f), shape) else Modifier)
            .clickable(interactionSource = null, indication = null) { tapFeedback(); onClick() }
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = item.primaryLabel,
                color = if (active) accentColor else Color.White,
                fontSize = 12.5.sp,
                lineHeight = 16.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (item.badge.isNotBlank()) {
                Text(
                    text = item.badge,
                    color = accentColor,
                    fontSize = 9.5.sp,
                    maxLines = 1,
                    modifier = Modifier
                        .clip(HyperCornerShape(4.dp))
                        .background(accentColor.copy(alpha = 0.16f))
                        .padding(horizontal = 4.dp, vertical = 1.dp),
                )
            }
        }
        Text(
            text = subLine,
            color = if (active) accentColor.copy(alpha = 0.85f) else Color.White.copy(alpha = 0.55f),
            fontSize = 10.5.sp,
            lineHeight = 14.sp,
            minLines = 1,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun FullscreenEpisodeChip(
    label: String,
    selected: Boolean,
    accentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val tapFeedback = rememberTeakTapFeedback()
    Box(
        modifier = modifier
            .heightIn(min = 30.dp)
            .clip(HyperCornerShape(8.dp))
            .background(if (selected) accentColor.copy(alpha = 0.24f) else Color.White.copy(alpha = 0.08f))
            .clickable(interactionSource = null, indication = null) { tapFeedback(); onClick() }
            .padding(horizontal = 10.dp, vertical = 5.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = if (selected) accentColor else Color.White.copy(alpha = 0.78f),
            fontSize = 11.5.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

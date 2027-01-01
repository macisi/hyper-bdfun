package com.aritxonly.bdfun.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aritxonly.bdfun.core.common.formatDuration
import com.aritxonly.bdfun.core.domain.EpisodeCatalogItem
import com.aritxonly.bdfun.core.domain.EpisodeRangeBucket
import com.aritxonly.bdfun.core.domain.EpisodeSectionGroup
import com.aritxonly.bdfun.core.domain.buildEpisodeRanges
import com.aritxonly.bdfun.core.domain.episodesToCatalogItems
import com.aritxonly.bdfun.core.domain.findRangeIndexForOffset
import com.aritxonly.bdfun.core.domain.pagesToCatalogItems
import com.aritxonly.bdfun.core.domain.partitionEpisodeSections
import com.aritxonly.bdfun.core.domain.resolveInitialSectionIndex
import com.aritxonly.bdfun.core.model.video.VideoPage
import com.aritxonly.bdfun.design.HyperCornerShape
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

private val EpisodeListTopInset = 6.dp
private val EpisodeListBottomExtraClearance = 56.dp

private class FullscreenEpisodesUiData(
    val sections: List<EpisodeSectionGroup>,
    val sectionIndex: Int,
    val activeSectionItems: List<EpisodeCatalogItem>,
    val orderedItems: List<EpisodeCatalogItem>,
    val ranges: List<EpisodeRangeBucket>,
    val activeRangeIndex: Int,
    val gridMode: Boolean,
    val reversed: Boolean,
    val rangesExpanded: Boolean,
)

private class FullscreenEpisodesUiState(
    val data: FullscreenEpisodesUiData,
    val onSelectSection: (Int) -> Unit,
    val onToggleGrid: () -> Unit,
    val onToggleReverse: () -> Unit,
    val onToggleRangesExpanded: () -> Unit,
    val listState: LazyListState,
    val gridState: LazyGridState,
    val scope: CoroutineScope,
)

@Composable
private fun rememberFullscreenEpisodesUiState(info: FullscreenPlayerInfo): FullscreenEpisodesUiState {
    val catalogItems = remember(info.pages, info.collectionMeta.episodes, info.partCount) {
        if (info.partCount <= 1 && info.collectionMeta.episodes.size > 1) {
            episodesToCatalogItems(info.collectionMeta.episodes)
        } else {
            pagesToCatalogItems(info.pages, info.cover, 0L)
        }
    }
    val sections = remember(catalogItems) { partitionEpisodeSections(catalogItems) }
    val initialSection = remember(sections, info.currentCid, info.comments.bvid) {
        resolveInitialSectionIndex(sections, info.currentCid, info.comments.bvid)
    }
    var sectionIndex by remember(initialSection) { mutableIntStateOf(initialSection) }
    val activeSectionItems = sections.getOrNull(sectionIndex)?.items ?: catalogItems
    var reversed by remember { mutableStateOf(false) }
    var gridMode by remember(sectionIndex) { mutableStateOf(activeSectionItems.size > 24) }
    var rangesExpanded by remember(sectionIndex) { mutableStateOf(false) }
    val orderedItems = remember(activeSectionItems, reversed) {
        if (reversed) activeSectionItems.asReversed() else activeSectionItems
    }
    val ranges = remember(activeSectionItems, reversed) { buildEpisodeRanges(activeSectionItems, reversed) }
    val currentOffset = orderedItems.indexOfFirst { it.cid == info.currentCid }
    val listState = rememberEpisodeListState(currentOffset, orderedItems.size)
    val gridState = rememberLazyGridState()
    LaunchedEffect(gridMode, currentOffset, sectionIndex, reversed) {
        if (gridMode && currentOffset >= 0 && orderedItems.isNotEmpty()) gridState.scrollToItem(currentOffset)
    }
    val firstVisible by remember(gridMode, ranges) {
        derivedStateOf { if (gridMode) gridState.firstVisibleItemIndex else listState.firstVisibleItemIndex }
    }
    val data = FullscreenEpisodesUiData(
        sections = sections, sectionIndex = sectionIndex, activeSectionItems = activeSectionItems,
        orderedItems = orderedItems, ranges = ranges, activeRangeIndex = findRangeIndexForOffset(ranges, firstVisible),
        gridMode = gridMode, reversed = reversed, rangesExpanded = rangesExpanded,
    )
    return FullscreenEpisodesUiState(
        data = data, onSelectSection = { sectionIndex = it },
        onToggleGrid = { gridMode = !gridMode }, onToggleReverse = { reversed = !reversed },
        onToggleRangesExpanded = { rangesExpanded = !rangesExpanded },
        listState = listState, gridState = gridState, scope = rememberCoroutineScope(),
    )
}

@Composable
internal fun EpisodesPanel(
    info: FullscreenPlayerInfo,
    actions: FullscreenActions,
    onClose: () -> Unit,
    accentColor: Color,
    playing: Boolean,
) {
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val state = rememberFullscreenEpisodesUiState(info)
    val data = state.data
    PanelCard(title = "选集", edgeToEdgeContent = true) {
        FullscreenEpisodesHeaderBar(
            count = data.activeSectionItems.size,
            gridMode = data.gridMode,
            reversed = data.reversed,
            accentColor = accentColor,
            onToggleReverse = state.onToggleReverse,
            onToggleGrid = state.onToggleGrid,
        )
        if (data.sections.size > 1) {
            FullscreenEpisodeSectionRow(data.sections, data.sectionIndex, accentColor, state.onSelectSection)
        }
        if (data.ranges.size > 1) {
            FullscreenEpisodeRangeControls(
                ranges = data.ranges,
                activeRangeIndex = data.activeRangeIndex,
                expanded = data.rangesExpanded,
                accentColor = accentColor,
                onSelectRange = { bucket ->
                    state.scope.launch {
                        if (data.gridMode) state.gridState.animateScrollToItem(bucket.startOffset)
                        else state.listState.animateScrollToItem(bucket.startOffset)
                    }
                },
                onToggleExpanded = state.onToggleRangesExpanded,
            )
        }
        Box(Modifier.fillMaxWidth().padding(horizontal = PanelContentHorizontalInset).height(0.5.dp).background(Color.White.copy(alpha = 0.08f)))
        val onItemSelect: (EpisodeCatalogItem) -> Unit = { item ->
            val target = info.pages.firstOrNull { it.cid == item.cid }
                ?: VideoPage(item.cid, item.index + 1, item.fullTitle, item.duration, item.cover)
            actions.onPageSelected(target)
            onClose()
        }
        val contentPadding = PaddingValues(
            start = PanelContentHorizontalInset, end = PanelContentHorizontalInset,
            top = EpisodeListTopInset, bottom = PanelContentVerticalInset + navBottom + EpisodeListBottomExtraClearance,
        )
        if (data.gridMode) FullscreenEpisodesGrid(data.orderedItems, info.currentCid, state.gridState, contentPadding, accentColor, onItemSelect, Modifier.weight(1f))
        else FullscreenEpisodesList(data.orderedItems, info.currentCid, state.listState, contentPadding, accentColor, playing, onItemSelect, Modifier.weight(1f))
    }
}

@Composable
private fun FullscreenEpisodesGrid(
    items: List<EpisodeCatalogItem>,
    currentCid: Long,
    gridState: LazyGridState,
    contentPadding: PaddingValues,
    accentColor: Color,
    onSelect: (EpisodeCatalogItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyVerticalGrid(
        columns = GridCells.Fixed(2),
        state = gridState,
        modifier = modifier.fillMaxWidth().clipToBounds(),
        contentPadding = contentPadding,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(items, key = { item -> "fs-grid-${item.cid}-${item.index}" }) { item ->
            FullscreenEpisodeGridCard(item, item.cid == currentCid, accentColor, { onSelect(item) })
        }
    }
}

@Composable
private fun FullscreenEpisodesList(
    items: List<EpisodeCatalogItem>,
    currentCid: Long,
    listState: LazyListState,
    contentPadding: PaddingValues,
    accentColor: Color,
    playing: Boolean,
    onSelect: (EpisodeCatalogItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        state = listState,
        modifier = modifier.fillMaxWidth().clipToBounds(),
        contentPadding = contentPadding,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        itemsIndexed(items, key = { idx, item -> "fs-ep-${item.cid}-$idx" }) { _, item ->
            EpisodeRow(item, item.cid == currentCid, accentColor, playing) { onSelect(item) }
        }
    }
}

@Composable
private fun EpisodeRow(
    item: EpisodeCatalogItem,
    active: Boolean,
    accentColor: Color,
    playing: Boolean,
    onClick: () -> Unit,
) {
    val label = item.secondaryLabel.ifBlank { item.fullTitle }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(HyperCornerShape(12.dp))
            .background(if (active) accentColor.copy(alpha = 0.18f) else Color.Transparent)
            .clickable(interactionSource = null, indication = null, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 10.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Text(
            text = item.primaryLabel,
            color = if (active) accentColor else Color.White.copy(alpha = 0.65f),
            fontSize = 12.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.width(68.dp).padding(top = 2.dp),
        )
        Spacer(Modifier.width(6.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(text = label, color = if (active) accentColor else Color.White, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(2.dp))
            Text(text = formatDuration(item.duration), color = Color.White.copy(alpha = 0.4f), fontSize = 10.sp)
        }
        if (active) Box(modifier = Modifier.align(Alignment.CenterVertically)) { CollectionPulse(accentColor, playing) }
    }
}

/** 打开面板时按整行边界对齐视口，避免首条可见分 P 的标题被顶部边缘半裁切。 */
@Composable
private fun rememberEpisodeListState(currentIndex: Int, episodeCount: Int): LazyListState {
    val state = rememberLazyListState()
    LaunchedEffect(currentIndex, episodeCount) {
        if (currentIndex < 0 || episodeCount <= 0) return@LaunchedEffect
        state.scrollToItem(currentIndex)
        val layout = snapshotFlow { state.layoutInfo }.first { it.visibleItemsInfo.isNotEmpty() }
        val item = layout.visibleItemsInfo.firstOrNull { it.index == currentIndex } ?: layout.visibleItemsInfo.first()
        val itemStep = (item.size + layout.mainAxisItemSpacing).coerceAtLeast(1)
        val usableHeight = (layout.viewportSize.height - layout.beforeContentPadding * 2).coerceAtLeast(itemStep)
        val fullVisibleCount = (usableHeight / itemStep).coerceAtLeast(1)
        val maxFirstIndex = (episodeCount - fullVisibleCount).coerceAtLeast(0)
        val targetFirst = (currentIndex - fullVisibleCount / 2).coerceIn(0, maxFirstIndex)
        state.scrollToItem(targetFirst, 0)
    }
    return state
}

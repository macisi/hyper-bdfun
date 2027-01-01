package com.aritxonly.bdfun.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.aritxonly.bdfun.core.domain.EpisodeCatalogItem
import com.aritxonly.bdfun.core.domain.EpisodeRangeBucket
import com.aritxonly.bdfun.core.domain.EpisodeSectionGroup
import com.aritxonly.bdfun.core.domain.EpisodeViewMode
import com.aritxonly.bdfun.core.domain.buildEpisodeRanges
import com.aritxonly.bdfun.core.domain.filterEpisodeItems
import com.aritxonly.bdfun.core.domain.isEpisodeCatalogItemActive
import com.aritxonly.bdfun.core.domain.partitionEpisodeSections
import com.aritxonly.bdfun.core.domain.resolveDefaultEpisodeViewMode
import com.aritxonly.bdfun.core.domain.resolveInitialSectionIndex
import com.aritxonly.bdfun.core.domain.resolveVisibleRangeIndex
import com.aritxonly.bdfun.design.HyperWindowBottomSheet
import com.aritxonly.teakui.modal.SheetHeight
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

internal data class EpisodeSelectorConfig(
    val title: String,
    val subtitle: String = "",
    val isPgc: Boolean = false,
    val currentCid: Long,
    val currentBvid: String = "",
)

private class EpisodeSelectorData(
    val sections: List<EpisodeSectionGroup>,
    val sectionIndex: Int,
    val activeSectionItems: List<EpisodeCatalogItem>,
    val viewMode: EpisodeViewMode,
    val reversed: Boolean,
    val searchOpen: Boolean,
    val rangesExpanded: Boolean,
    val queryState: TextFieldState,
    val ranges: List<EpisodeRangeBucket>,
    val activeRangeIndex: Int,
    val displayItems: List<EpisodeCatalogItem>,
    val currentOffset: Int,
)

private class EpisodeSelectorState(
    val data: EpisodeSelectorData,
    val actions: EpisodeChromeCallbacks,
    val onCycleViewMode: () -> Unit,
    val onToggleSearch: () -> Unit,
    val listState: LazyListState,
    val gridState: LazyGridState,
)

@Composable
private fun rememberEpisodeSelectorState(
    show: Boolean,
    config: EpisodeSelectorConfig,
    items: List<EpisodeCatalogItem>,
): EpisodeSelectorState {
    val sections = remember(items) { partitionEpisodeSections(items) }
    val initialSection = remember(sections, config.currentCid, config.currentBvid) {
        resolveInitialSectionIndex(sections, config.currentCid, config.currentBvid)
    }
    var sectionIndex by remember(show) { mutableIntStateOf(initialSection) }
    val activeSectionItems = sections.getOrNull(sectionIndex)?.items.orEmpty()
    val defaultMode = remember(config.isPgc, activeSectionItems) {
        resolveDefaultEpisodeViewMode(config.isPgc, activeSectionItems)
    }
    var viewMode by remember(show, sectionIndex) { mutableStateOf(defaultMode) }
    var reversed by remember(show) { mutableStateOf(false) }
    var searchOpen by remember(show) { mutableStateOf(false) }
    var rangesExpanded by remember(show, sectionIndex) { mutableStateOf(false) }
    val queryState = rememberTextFieldState()
    var queryText by remember(show) { mutableStateOf("") }
    LaunchedEffect(queryState) { snapshotFlow { queryState.text.toString() }.collect { queryText = it } }
    val ordered = remember(activeSectionItems, reversed) {
        if (reversed) activeSectionItems.asReversed() else activeSectionItems
    }
    val ranges = remember(activeSectionItems, reversed) { buildEpisodeRanges(activeSectionItems, reversed) }
    val displayItems = remember(ordered, searchOpen, queryText) {
        if (searchOpen && queryText.isNotBlank()) filterEpisodeItems(ordered, queryText) else ordered
    }
    val currentOffset = remember(displayItems, config.currentCid, config.currentBvid) {
        displayItems.indexOfFirst { isEpisodeCatalogItemActive(it, config.currentCid, config.currentBvid) }
    }
    val listState = rememberLazyListState()
    val gridState = rememberLazyGridState()
    LaunchedEffect(show, sectionIndex, viewMode, reversed) {
        if (show && currentOffset >= 0) {
            if (viewMode == EpisodeViewMode.CoverList) listState.scrollToItem(currentOffset)
            else gridState.scrollToItem(currentOffset)
        }
    }
    val activeRangeIndex = rememberActiveRangeIndex(viewMode, ranges, listState, gridState)
    val scope = rememberCoroutineScope()
    val scrollTo: (Int) -> Unit = { target ->
        scope.launch {
            if (viewMode == EpisodeViewMode.CoverList) listState.animateScrollToItem(target)
            else gridState.animateScrollToItem(target)
        }
    }
    val data = EpisodeSelectorData(
        sections = sections, sectionIndex = sectionIndex, activeSectionItems = activeSectionItems,
        viewMode = viewMode, reversed = reversed, searchOpen = searchOpen, rangesExpanded = rangesExpanded,
        queryState = queryState, ranges = ranges, activeRangeIndex = activeRangeIndex,
        displayItems = displayItems, currentOffset = currentOffset,
    )
    return EpisodeSelectorState(
        data = data,
        actions = EpisodeChromeCallbacks(
            onSelectSection = { sectionIndex = it },
            onSelectRange = { bucket -> scrollTo(bucket.startOffset) },
            onToggleRangesExpanded = { rangesExpanded = !rangesExpanded },
            onCloseSearch = { searchOpen = false; queryState.clearText() },
            onToggleReverse = { reversed = !reversed },
            onLocateCurrent = { scrollTo(currentOffset.coerceAtLeast(0)) },
        ),
        onCycleViewMode = {
            viewMode = if (viewMode == EpisodeViewMode.CoverList) resolveDefaultEpisodeViewMode(true, activeSectionItems)
            else EpisodeViewMode.CoverList
        },
        onToggleSearch = {
            searchOpen = !searchOpen
            if (!searchOpen) queryState.clearText()
            rangesExpanded = false
        },
        listState = listState, gridState = gridState,
    )
}

@Composable
internal fun EpisodeSelectorSheet(
    show: Boolean,
    config: EpisodeSelectorConfig,
    items: List<EpisodeCatalogItem>,
    maxBodyHeight: Dp,
    coverSlot: @Composable (String, Modifier) -> Unit,
    collectionRow: (@Composable (Int, Boolean, () -> Unit) -> Unit)? = null,
    startAction: (@Composable () -> Unit)? = null,
    onDismiss: () -> Unit,
    onSelect: (EpisodeCatalogItem) -> Unit,
) {
    val state = rememberEpisodeSelectorState(show, config, items)
    val data = state.data
    val sheetSubtitle = config.subtitle.ifBlank {
        if (data.sections.size > 1 && data.activeSectionItems.isNotEmpty()) {
            "共 ${data.activeSectionItems.size} 集"
        } else {
            ""
        }
    }
    HyperWindowBottomSheet(
        show = show,
        title = config.title,
        onDismissRequest = onDismiss,
        sheetHeight = SheetHeight.MEDIUM,
        maxBodyHeight = maxBodyHeight,
        startAction = startAction ?: { EpisodeSheetCloseButton(onDismiss) },
        enableWindowBlur = false,
        contentFadeHeight = 8.dp,
        headerContent = {
            EpisodeSelectorHeaderControls(
                state = EpisodeHeaderControlsState(
                    subtitle = sheetSubtitle,
                    sections = data.sections,
                    selectedSectionIndex = data.sectionIndex,
                    totalCount = data.activeSectionItems.size,
                    reversed = data.reversed,
                    ranges = data.ranges,
                    activeRangeIndex = data.activeRangeIndex,
                    rangesExpanded = data.rangesExpanded,
                    searchOpen = data.searchOpen,
                    queryState = data.queryState,
                    filteredCount = data.displayItems.size,
                ),
                callbacks = state.actions,
            )
        },
        endAction = {
            EpisodeSelectorToolbar(
                state = EpisodeSelectorToolbarState(
                    viewMode = data.viewMode,
                    canSearch = data.activeSectionItems.size > 24,
                    searchOpen = data.searchOpen,
                ),
                onToggleSearch = state.onToggleSearch,
                onCycleViewMode = state.onCycleViewMode,
            )
        },
    ) { padding ->
        EpisodeSelectorBody(state, config, padding, coverSlot, collectionRow, onSelect)
    }
}

@Composable
private fun EpisodeSelectorBody(
    state: EpisodeSelectorState,
    config: EpisodeSelectorConfig,
    padding: PaddingValues,
    coverSlot: @Composable (String, Modifier) -> Unit,
    collectionRow: (@Composable (Int, Boolean, () -> Unit) -> Unit)?,
    onSelect: (EpisodeCatalogItem) -> Unit,
) {
    val data = state.data
    if (data.viewMode == EpisodeViewMode.CoverList) {
        LazyColumn(
            state = state.listState,
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(start = 4.dp, end = 4.dp, top = padding.calculateTopPadding(), bottom = padding.calculateBottomPadding()),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(data.displayItems, key = { item -> "list-${item.cid}-${item.index}" }) { item ->
                val active = isEpisodeCatalogItemActive(item, config.currentCid, config.currentBvid)
                if (collectionRow != null) collectionRow(item.index, active) { onSelect(item) }
                else EpisodeCoverListRow(item, active, { onSelect(item) }, coverSlot)
            }
        }
        return
    }
    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val wide = maxWidth >= 480.dp
        val columns = if (data.viewMode == EpisodeViewMode.NumberGrid) if (wide) 6 else 4 else if (wide) 3 else 2
        LazyVerticalGrid(
            columns = GridCells.Fixed(columns),
            state = state.gridState,
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = padding.calculateTopPadding(), bottom = padding.calculateBottomPadding()),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            items(data.displayItems, key = { item -> "grid-${item.cid}-${item.index}" }) { item ->
                val active = isEpisodeCatalogItemActive(item, config.currentCid, config.currentBvid)
                if (data.viewMode == EpisodeViewMode.NumberGrid) EpisodeNumberGridCell(item, active, onClick = { onSelect(item) })
                else EpisodeCompactGridCard(item, active, onClick = { onSelect(item) })
            }
        }
    }
}

@Composable
private fun rememberActiveRangeIndex(
    viewMode: EpisodeViewMode,
    ranges: List<EpisodeRangeBucket>,
    listState: LazyListState,
    gridState: LazyGridState,
): Int {
    val active by remember(viewMode, ranges) {
        derivedStateOf {
            val isList = viewMode == EpisodeViewMode.CoverList
            val firstVisible = if (isList) listState.firstVisibleItemIndex else gridState.firstVisibleItemIndex
            val lastVisible = if (isList) {
                listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: firstVisible
            } else {
                gridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: firstVisible
            }
            val canScrollForward = if (isList) listState.canScrollForward else gridState.canScrollForward
            resolveVisibleRangeIndex(ranges, firstVisible, lastVisible, canScrollForward)
        }
    }
    return active
}

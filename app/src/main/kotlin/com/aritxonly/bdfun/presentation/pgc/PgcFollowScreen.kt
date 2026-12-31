package com.aritxonly.bdfun.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aritxonly.bdfun.core.model.pgc.PgcFollowStatus
import com.aritxonly.bdfun.core.model.pgc.PgcFollowType
import com.aritxonly.bdfun.design.BindLazyScrollLimitFeedback
import com.aritxonly.bdfun.design.HyperCornerShape
import com.aritxonly.bdfun.feature.home.presentation.AppPullToRefresh
import com.aritxonly.bdfun.feature.pgc.application.PgcFollowStateHolder
import com.aritxonly.bdfun.feature.pgc.application.PgcFollowTabState
import com.aritxonly.bdfun.feature.pgc.application.PgcFollowUiState
import com.aritxonly.bdfun.presentation.common.PagingFeedFooter
import com.aritxonly.bdfun.presentation.common.fullBleedHorizontal
import com.aritxonly.bdfun.presentation.pgc.BangumiCardItem
import com.aritxonly.bdfun.presentation.pgc.openBangumi
import com.aritxonly.teakui.chrome.TeakChromeDefaults
import com.aritxonly.teakui.chrome.TeakLargeTitle
import com.aritxonly.teakui.chrome.TeakLoadingArea
import com.aritxonly.teakui.chrome.TrackTeakPageScroll
import com.aritxonly.teakui.navigation.TeakChip
import com.aritxonly.teakui.navigation.TeakSlidingChipRow
import com.kyant.shapes.Capsule
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.overScrollVertical

@Composable
internal fun PgcFollowScreen(holder: PgcFollowStateHolder, loggedIn: Boolean, onNeedLogin: () -> Unit) {
    if (!loggedIn) {
        LibraryGuest(onNeedLogin = onNeedLogin, message = "登录后可查看追番与追剧")
        return
    }
    val state by holder.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val gridState = rememberLazyGridState()
    val statusBarTop = rememberStatusBarTop()
    val horizontalPadding = 12.dp

    PgcFollowEffects(holder = holder, state = state, gridState = gridState)

    val active = state.active
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val columns = when {
            maxWidth >= 840.dp -> 6
            maxWidth >= 600.dp -> 4
            else -> 3
        }
        AppPullToRefresh(
            isRefreshing = active.refreshing,
            onRefresh = { scope.launch { holder.refresh() } },
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = statusBarTop + TeakChromeDefaults.TopBarHeight),
        ) {
            PgcFollowGrid(
                state = state,
                active = active,
                columns = columns,
                gridState = gridState,
                horizontalPadding = horizontalPadding,
                statusBarTop = statusBarTop,
                onSelectType = { type -> scope.launch { holder.selectType(type) } },
                onSelectStatus = { status -> scope.launch { holder.selectStatus(status) } },
                onRetry = { scope.launch { holder.retry() } },
                onLoadMore = { scope.launch { holder.loadMore() } },
            )
        }
    }
}

@Composable
private fun PgcFollowEffects(
    holder: PgcFollowStateHolder,
    state: PgcFollowUiState,
    gridState: androidx.compose.foundation.lazy.grid.LazyGridState,
) {
    val scope = rememberCoroutineScope()
    TrackTeakPageScroll(gridState)
    BindLazyScrollLimitFeedback(gridState, isVertical = true)
    LaunchedEffect(holder) { holder.ensureLoaded() }

    var lastFilter by remember(holder) { mutableStateOf(state.activeType to state.activeStatus) }
    LaunchedEffect(holder, state.activeType, state.activeStatus) {
        val currentFilter = state.activeType to state.activeStatus
        if (lastFilter != currentFilter) {
            lastFilter = currentFilter
            gridState.scrollToItem(0)
        }
    }

    LaunchedEffect(holder, gridState, state.activeType, state.activeStatus) {
        snapshotFlow { gridState.layoutInfo.totalItemsCount to gridState.canScrollForward }
            .collect { (total, canScroll) ->
                val active = holder.state.value.active
                if (total > 0 && !canScroll && active.hasMore && !active.loading && !active.loadingMore && active.error == null) {
                    scope.launch { holder.loadMore() }
                }
            }
    }
}

@Composable
private fun PgcFollowGrid(
    state: PgcFollowUiState,
    active: PgcFollowTabState,
    columns: Int,
    gridState: androidx.compose.foundation.lazy.grid.LazyGridState,
    horizontalPadding: Dp,
    statusBarTop: Dp,
    onSelectType: (PgcFollowType) -> Unit,
    onSelectStatus: (PgcFollowStatus) -> Unit,
    onRetry: () -> Unit,
    onLoadMore: () -> Unit,
) {
    val context = LocalContext.current
    LazyVerticalGrid(
        state = gridState,
        columns = GridCells.Fixed(columns),
        modifier = Modifier.fillMaxSize().overScrollVertical(),
        overscrollEffect = null,
        contentPadding = PaddingValues(
            start = horizontalPadding,
            end = horizontalPadding,
            top = statusBarTop + TeakChromeDefaults.ContentTopPadding,
            bottom = TeakChromeDefaults.ContentBottomPadding,
        ),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item(key = "pgc-follow-header", span = { GridItemSpan(maxLineSpan) }) {
            PgcFollowHeader(
                state = state,
                horizontalBleed = horizontalPadding,
                onSelectType = onSelectType,
                onSelectStatus = onSelectStatus,
            )
        }
        if (active.loading && active.items.isEmpty()) {
            item(key = "pgc-follow-loading", span = { GridItemSpan(maxLineSpan) }) { TeakLoadingArea() }
        } else if (active.items.isEmpty()) {
            item(key = "pgc-follow-empty", span = { GridItemSpan(maxLineSpan) }) {
                PgcFollowEmpty(active.error ?: "暂无${state.activeType.label}记录", active.error != null, onRetry)
            }
        } else {
            items(active.items, key = { it.seasonId }) { item ->
                BangumiCardItem(item) { openBangumi(context, item.seasonId) }
            }
            item(key = "pgc-follow-footer", span = { GridItemSpan(maxLineSpan) }) {
                PgcFollowFooter(
                    tabKey = state.activeType to state.activeStatus,
                    active = active,
                    onLoadMore = onLoadMore,
                    onRetry = onRetry,
                )
            }
        }
    }
}

@Composable
private fun PgcFollowHeader(
    state: PgcFollowUiState,
    horizontalBleed: Dp,
    onSelectType: (PgcFollowType) -> Unit,
    onSelectStatus: (PgcFollowStatus) -> Unit,
) {
    val typeChips = remember(state.tabs, state.activeStatus) {
        PgcFollowType.entries.map { type ->
            val count = state.totalFor(type)
            val label = if (count > 0) "${type.label} $count" else type.label
            TeakChip(type.name, label)
        }
    }
    val typesByName = remember { PgcFollowType.entries.associateBy { it.name } }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(bottom = 4.dp)) {
        TeakLargeTitle(title = "追番与追剧")
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .fullBleedHorizontal(horizontalBleed),
        ) {
            TeakSlidingChipRow(
                chips = typeChips,
                selectedKey = state.activeType.name,
                onSelect = { chip -> typesByName[chip.key]?.let(onSelectType) },
                contentStartPadding = horizontalBleed,
                verticalPadding = 2.dp,
                elasticTravel = true,
            )
        }
        LazyRow(
            modifier = Modifier
                .fillMaxWidth()
                .fullBleedHorizontal(horizontalBleed),
            contentPadding = PaddingValues(horizontal = horizontalBleed, vertical = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(PgcFollowStatus.entries, key = { it.name }) { status ->
                PgcStatusCapsuleChip(
                    label = status.label,
                    selected = state.activeStatus == status,
                    onClick = { onSelectStatus(status) },
                )
            }
        }
    }
}

@Composable
private fun PgcStatusCapsuleChip(label: String, selected: Boolean, onClick: () -> Unit) {
    val colors = MiuixTheme.colorScheme
    val hairline = rememberFeedCardHairline()
    val shape = Capsule()
    val bg = if (selected) colors.primary.copy(alpha = 0.14f) else colors.surfaceContainer
    val border = if (selected) colors.primary.copy(alpha = 0.35f) else hairline
    val fg = if (selected) colors.primary else colors.onBackgroundVariant
    Text(
        text = label,
        color = fg,
        fontSize = 12.sp,
        fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
        modifier = Modifier
            .clip(shape)
            .background(bg)
            .border(0.5.dp, border, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 13.dp, vertical = 6.dp),
    )
}

@Composable
private fun PgcFollowFooter(
    tabKey: Pair<PgcFollowType, PgcFollowStatus>,
    active: PgcFollowTabState,
    onLoadMore: () -> Unit,
    onRetry: () -> Unit,
) {
    val latestOnLoadMore by rememberUpdatedState(onLoadMore)
    if (active.hasMore && !active.loadingMore && active.error == null) {
        LaunchedEffect(tabKey, active.items.size) { latestOnLoadMore() }
    }
    val footerError = active.error.takeIf { active.items.isNotEmpty() && !active.loadingMore }
    PagingFeedFooter(
        loadingMore = active.loadingMore,
        error = footerError,
        end = !active.hasMore,
        endText = "已展示全部 ${active.items.size} 部",
        onRetry = onRetry,
    )
}

@Composable
private fun PgcFollowEmpty(text: String, showRetry: Boolean, onRetry: () -> Unit) {
    val colors = MiuixTheme.colorScheme
    Column(
        modifier = Modifier.fillMaxWidth().padding(vertical = 80.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(text, color = colors.onBackgroundVariant, fontSize = 13.sp)
        if (showRetry) {
            Text(
                text = "重试",
                color = colors.primary,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier
                    .clip(HyperCornerShape(8.dp))
                    .clickable(onClick = onRetry)
                    .padding(horizontal = 12.dp, vertical = 6.dp),
            )
        }
    }
}

package com.aritxonly.bdfun.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aritxonly.bdfun.core.model.pgc.PgcFollowStatus
import com.aritxonly.bdfun.core.model.pgc.PgcFollowType
import com.aritxonly.bdfun.design.HyperCornerShape
import com.aritxonly.bdfun.feature.pgc.application.PgcFollowStateHolder
import com.aritxonly.bdfun.feature.pgc.application.PgcFollowUiState
import com.aritxonly.bdfun.presentation.pgc.BangumiCardItem
import com.aritxonly.bdfun.presentation.pgc.openBangumi
import com.aritxonly.teakui.chrome.TeakChromeDefaults
import com.aritxonly.teakui.chrome.TeakLargeTitle
import com.aritxonly.teakui.chrome.TeakLoadingArea
import com.aritxonly.teakui.chrome.TrackTeakPageScroll
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.InfiniteProgressIndicator
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
internal fun PgcFollowScreen(holder: PgcFollowStateHolder, loggedIn: Boolean, onNeedLogin: () -> Unit) {
    if (!loggedIn) { LibraryGuest(onNeedLogin); return }
    val state by holder.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val gridState = rememberLazyGridState()
    val statusBarTop = rememberStatusBarTop()
    TrackTeakPageScroll(gridState)

    LaunchedEffect(holder) { holder.ensureLoaded() }
    LaunchedEffect(gridState, state.activeType, state.activeStatus) {
        snapshotFlow { gridState.layoutInfo.totalItemsCount to gridState.canScrollForward }
            .collect { (total, canScroll) ->
                val active = holder.state.value.active
                if (total > 0 && !canScroll && active.hasMore && !active.loading && !active.loadingMore) {
                    scope.launch { holder.loadMore() }
                }
            }
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val columns = when {
            maxWidth >= 840.dp -> 6
            maxWidth >= 600.dp -> 4
            else -> 3
        }
        LazyVerticalGrid(
            state = gridState,
            columns = GridCells.Fixed(columns),
            contentPadding = PaddingValues(
                start = 12.dp,
                end = 12.dp,
                top = statusBarTop + TeakChromeDefaults.ContentTopPadding,
                bottom = TeakChromeDefaults.ContentBottomPadding,
            ),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item(key = "pgc-follow-header", span = { GridItemSpan(maxLineSpan) }) {
                PgcFollowHeader(
                    state = state,
                    onSelectType = { type -> scope.launch { holder.selectType(type) } },
                    onSelectStatus = { status -> scope.launch { holder.selectStatus(status) } },
                )
            }
            val active = state.active
            if (active.loading && active.items.isEmpty()) {
                item(key = "pgc-follow-loading", span = { GridItemSpan(maxLineSpan) }) { TeakLoadingArea() }
            } else if (active.items.isEmpty()) {
                item(key = "pgc-follow-empty", span = { GridItemSpan(maxLineSpan) }) {
                    PgcFollowEmpty(active.error ?: "暂无${state.activeType.label}记录", active.error != null) {
                        scope.launch { holder.refresh() }
                    }
                }
            } else {
                items(active.items, key = { it.seasonId }) { item ->
                    BangumiCardItem(item) { openBangumi(context, item.seasonId) }
                }
                if (active.loadingMore || active.hasMore) {
                    item(key = "pgc-follow-footer", span = { GridItemSpan(maxLineSpan) }) {
                        // 必须启动在页面级 scope 上，避免 loadingMore 切换重组取消正在进行的分页请求。
                        if (active.hasMore && !active.loadingMore) {
                            LaunchedEffect(active.items.size) {
                                scope.launch { holder.loadMore() }
                            }
                        }
                        if (active.loadingMore) {
                            Box(Modifier.fillMaxWidth().padding(vertical = 16.dp), contentAlignment = Alignment.Center) {
                                InfiniteProgressIndicator(size = 20.dp, strokeWidth = 2.dp)
                            }
                        } else {
                            Spacer(Modifier.height(1.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PgcFollowHeader(
    state: PgcFollowUiState,
    onSelectType: (PgcFollowType) -> Unit,
    onSelectStatus: (PgcFollowStatus) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(bottom = 4.dp)) {
        TeakLargeTitle(title = "追番与追剧")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PgcFollowType.entries.forEach { type ->
                val count = state.totalFor(type)
                val label = if (count > 0) "${type.label} $count" else type.label
                PgcFilterChip(label, state.activeType == type, primary = true) { onSelectType(type) }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PgcFollowStatus.entries.forEach { status ->
                PgcFilterChip(status.label, state.activeStatus == status, primary = false) { onSelectStatus(status) }
            }
        }
    }
}

@Composable
private fun PgcFilterChip(label: String, selected: Boolean, primary: Boolean, onClick: () -> Unit) {
    val colors = MiuixTheme.colorScheme
    val bg = when {
        selected && primary -> colors.primary
        selected -> colors.primary.copy(alpha = 0.14f)
        else -> colors.surfaceContainer
    }
    val fg = when {
        selected && primary -> colors.onPrimary
        selected -> colors.primary
        else -> colors.onBackgroundVariant
    }
    Text(
        text = label,
        color = fg,
        fontSize = if (primary) 13.sp else 12.sp,
        fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
        modifier = Modifier
            .clip(HyperCornerShape(10.dp))
            .background(bg)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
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

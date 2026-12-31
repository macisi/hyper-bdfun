package com.aritxonly.bdfun.presentation.popular

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.aritxonly.bdfun.design.HyperCornerShape
import com.aritxonly.bdfun.presentation.common.PagingFeedFooter
import com.aritxonly.bdfun.presentation.common.fullBleedHorizontal
import com.aritxonly.bdfun.presentation.common.rememberSkeletonPulseAlpha
import com.aritxonly.bdfun.ui.FeedCardShape
import com.aritxonly.teakui.navigation.TeakChip
import com.aritxonly.teakui.navigation.TeakSlidingChipRow
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.theme.MiuixTheme

internal val PopularGridHorizontalPadding: Dp = 10.dp

/** 热门顶部模式切换胶囊：仅提供「综合热门 / 全站排行榜」，不混入运营圆球。 */
@Composable
internal fun PopularModeChips(
    state: PopularPageStateHolder,
    scope: CoroutineScope,
    horizontalBleed: Dp = PopularGridHorizontalPadding,
) {
    val chips = remember {
        PopularTab.entries.map { TeakChip(it.key, it.label) }
    }
    val tabsByKey = remember { PopularTab.entries.associateBy { it.key } }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .fullBleedHorizontal(horizontalBleed),
    ) {
        TeakSlidingChipRow(
            chips = chips,
            selectedKey = state.activeTab.key,
            onSelect = { chip ->
                tabsByKey[chip.key]?.let { target ->
                    scope.launch { state.selectTab(target) }
                }
            },
            contentStartPadding = horizontalBleed,
            verticalPadding = 2.dp,
            elasticTravel = true,
        )
    }
}

/** 整页骨架屏共享单个 InfiniteTransition，避免每张卡片各自开动画时钟。 */
@Composable
internal fun PopularSkeletonGrid(columnCount: Int) {
    val cols = columnCount.coerceAtLeast(1)
    val rows = if (cols <= 1) 6 else 4
    val pulse = rememberSkeletonPulseAlpha("popular_skeleton_pulse")
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        repeat(rows) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                repeat(cols) {
                    PopularSkeletonCard(cols, pulse, Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun PopularSkeletonCard(columnCount: Int, pulse: Float, modifier: Modifier = Modifier) {
    val colors = MiuixTheme.colorScheme
    val barShape = RoundedCornerShape(4.dp)
    if (columnCount > 1) {
        Column(
            modifier = modifier
                .clip(FeedCardShape)
                .background(colors.surfaceContainer)
                .graphicsLayer { alpha = pulse },
        ) {
            Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).background(colors.surfaceContainerHigh))
            Column(Modifier.padding(start = 10.dp, end = 10.dp, top = 8.dp, bottom = 10.dp)) {
                Box(Modifier.fillMaxWidth(0.92f).height(13.dp).clip(barShape).background(colors.surfaceContainerHigh))
                Spacer(Modifier.height(6.dp))
                Box(Modifier.fillMaxWidth(0.62f).height(13.dp).clip(barShape).background(colors.surfaceContainerHigh))
                Spacer(Modifier.height(10.dp))
                Box(Modifier.fillMaxWidth(0.45f).height(11.dp).clip(barShape).background(colors.surfaceContainerHigh))
            }
        }
        return
    }
    val coverWidth = POPULAR_HORIZONTAL_COVER_WIDTH_DP.dp
    val coverHeight = coverWidth * 9f / 16f
    Row(
        modifier = modifier
            .clip(FeedCardShape)
            .background(colors.surfaceContainer)
            .graphicsLayer { alpha = pulse }
            .padding(8.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Box(
            modifier = Modifier
                .width(coverWidth)
                .height(coverHeight)
                .clip(HyperCornerShape(10.dp))
                .background(colors.surfaceContainerHigh),
        )
        Spacer(Modifier.width(10.dp))
        Column(
            modifier = Modifier.weight(1f).heightIn(min = coverHeight),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Column {
                Box(Modifier.fillMaxWidth(0.92f).height(13.dp).clip(barShape).background(colors.surfaceContainerHigh))
                Spacer(Modifier.height(6.dp))
                Box(Modifier.fillMaxWidth(0.58f).height(13.dp).clip(barShape).background(colors.surfaceContainerHigh))
            }
            Column {
                Box(Modifier.fillMaxWidth(0.45f).height(11.dp).clip(barShape).background(colors.surfaceContainerHigh))
                Spacer(Modifier.height(6.dp))
                Box(Modifier.fillMaxWidth(0.65f).height(10.dp).clip(barShape).background(colors.surfaceContainerHigh))
            }
        }
    }
}

@Composable
internal fun PopularFeedFooter(state: PopularPageStateHolder, onRetry: () -> Unit) {
    val footerError = state.error.takeIf { state.videos.isNotEmpty() && !state.loadingMore }
    val endText = if (state.activeTab == PopularTab.Ranking) {
        val total = state.rankingTotalCount.takeIf { it > 0 } ?: state.videos.size
        "已展示全站前 $total 名"
    } else {
        "没有更多了"
    }
    PagingFeedFooter(
        loadingMore = state.loadingMore,
        error = footerError,
        end = state.end,
        endText = endText,
        onRetry = onRetry,
        minHeight = 64.dp,
        verticalPadding = 10.dp,
    )
}

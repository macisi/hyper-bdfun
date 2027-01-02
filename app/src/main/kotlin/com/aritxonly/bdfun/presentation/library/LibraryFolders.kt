package com.aritxonly.bdfun.ui

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.aritxonly.bdfun.feature.library.application.*
import com.aritxonly.teakui.motion.TeakParticleBurstState
import com.aritxonly.teakui.navigation.TeakChip
import com.aritxonly.teakui.navigation.TeakSlidingChipRow

/** 网格内容边距：标签行要抵消它，才能铺到屏幕左右边缘。 */
private val LibraryGridInset = 12.dp

/** 收藏页主层顶部的两项切换：默认「视频」（默认收藏夹视频流）与「收藏夹」总览。 */
@Composable
internal fun LibraryFavoriteTabBar(
    selected: FavoriteViewTab,
    onSelect: (FavoriteViewTab) -> Unit,
) {
    val tabs = FavoriteViewTab.entries
    val chips = remember { tabs.map { TeakChip(it.name, it.label) } }
    LibraryChipRow(
        selectedKey = selected.name,
        onSelect = { chip -> tabs.firstOrNull { it.name == chip.key }?.let(onSelect) },
        chips = chips,
    )
}

/** 历史页分类胶囊：与收藏页切换同一套滑动指示器，只负责筛选当前已加载的历史条目。 */
@Composable
internal fun LibraryHistoryCategoryBar(
    selected: HistoryCategory,
    onSelect: (HistoryCategory) -> Unit,
) {
    val categories = HistoryCategory.entries
    val chips = remember { categories.map { TeakChip(it.name, it.label) } }
    LibraryChipRow(
        selectedKey = selected.name,
        onSelect = { chip -> categories.firstOrNull { it.name == chip.key }?.let(onSelect) },
        chips = chips,
    )
}

/**
 * 分类标签行：滚动/裁切区域左右各多出网格的 12dp，直接铺到屏幕边缘；
 * 起点用「两倍内容边距」把这段偏移补回来，所以第一枚标签仍停在原来的位置，
 * 只是右侧不再被截在内容区里。
 *
 * 以前用 `bleed = 12.dp` 让组件自己偏移，但那个偏移只把容器整体挪走，
 * 右边界还是停在内容区（比屏幕少 12dp），最后一枚胶囊就被截在那儿。
 */
@Composable
internal fun LibraryChipRow(
    chips: List<TeakChip>,
    selectedKey: Any?,
    onSelect: (TeakChip) -> Unit,
    inset: Dp = LibraryGridInset,
    onLongClick: ((TeakChip) -> Unit)? = null,
    particles: TeakParticleBurstState? = null,
    badge: (@Composable BoxScope.(TeakChip) -> Unit)? = null,
) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val fullWidth = maxWidth + inset * 2
        TeakSlidingChipRow(
            elasticTravel = true,
            chips = chips,
            selectedKey = selectedKey,
            onSelect = onSelect,
            bleed = 0.dp,
            // 容器整体左移了 inset，起点再补 2*inset：净位移 inset，和原来的首枚标签位置一致。
            contentStartPadding = inset * 2,
            verticalPadding = 6.dp,
            onLongClick = onLongClick,
            particles = particles,
            badge = badge,
            modifier = Modifier
                .offset(x = -inset)
                .requiredWidth(fullWidth)
                .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
                .drawWithContent {
                    drawContent()
                    // 右缘柔和渐隐：避免溢出的末枚胶囊在屏幕边缘被硬生生切掉半个字。
                    val fadePx = 22.dp.toPx().coerceAtMost(size.width)
                    if (fadePx > 0f) {
                        drawRect(
                            brush = Brush.horizontalGradient(
                                colors = listOf(Color.Black, Color.Transparent),
                                startX = size.width - fadePx,
                                endX = size.width,
                            ),
                            topLeft = Offset(size.width - fadePx, 0f),
                            size = Size(fadePx, size.height),
                            blendMode = BlendMode.DstIn,
                        )
                    }
                },
        )
    }
}

package com.aritxonly.bdfun.presentation.pgc

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.aritxonly.bdfun.core.model.pgc.BangumiRankEntry
import com.aritxonly.bdfun.design.HyperCornerShape
import com.aritxonly.bdfun.feature.pgc.application.BangumiRankSection
import com.aritxonly.bdfun.feature.pgc.application.BangumiRankStateHolder
import com.aritxonly.bdfun.feature.pgc.application.BangumiRankUiState
import com.aritxonly.bdfun.presentation.common.FullBleedRow
import com.aritxonly.bdfun.presentation.common.RankMedalBadge
import com.aritxonly.bdfun.presentation.common.fullBleedHorizontal
import com.aritxonly.bdfun.ui.FeedCardShape
import com.aritxonly.bdfun.ui.rememberFeedCardHairline
import com.aritxonly.bdfun.ui.rememberImageRequest
import com.aritxonly.bdfun.ui.rememberPressScale
import com.aritxonly.bdfun.ui.reuseMediaCardLayer
import com.aritxonly.teakui.chrome.TeakLoadingIndicator
import com.aritxonly.teakui.navigation.TeakChip
import com.aritxonly.teakui.navigation.TeakSlidingChipRow
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 方案 A：单一「热门排行榜」模块 + 顶部横滑胶囊芯片切榜。
 * 切换子榜即时加载并展示，避免多个同质榜单纵向重复占满首屏、把「推荐」网格埋到最底。
 */
internal fun LazyGridScope.bangumiHotRankModule(
    rankUi: BangumiRankUiState,
    holder: BangumiRankStateHolder,
    onOpenSeason: (Long) -> Unit,
    onOpenBoard: (BangumiRankSection) -> Unit,
    sidePadding: Dp = 10.dp,
    endPadding: Dp = 10.dp,
) {
    if (rankUi.sections.isEmpty()) {
        if (rankUi.loading) {
            item(key = "pgc-hot-rank-loading", span = { GridItemSpan(maxLineSpan) }, contentType = "pgc_rank_loading") {
                Box(Modifier.fillMaxWidth().height(120.dp), contentAlignment = Alignment.Center) {
                    TeakLoadingIndicator()
                }
            }
        }
        return
    }

    item(key = "pgc-hot-rank", span = { GridItemSpan(maxLineSpan) }, contentType = "pgc_hot_rank") {
        val activeIndex = rankUi.selectedIndex.coerceIn(rankUi.sections.indices)
        val activeSection = rankUi.sections[activeIndex]
        val chips = remember(rankUi.sections) {
            rankUi.sections.mapIndexed { index, section -> TeakChip(index, section.title) }
        }
        Column(Modifier.fillMaxWidth()) {
            PgcSectionHeader(
                title = "热门排行榜",
                accent = rankAccent(activeSection.title),
                actionLabel = "查看全部",
                onAction = { onOpenBoard(activeSection) },
            )
            Spacer(Modifier.height(4.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .fullBleedHorizontal(sidePadding),
            ) {
                TeakSlidingChipRow(
                    chips = chips,
                    selectedKey = activeIndex,
                    onSelect = { chip ->
                        (chip.key as? Int)?.let { holder.selectSection(it) }
                    },
                    contentStartPadding = sidePadding,
                    verticalPadding = 2.dp,
                    elasticTravel = true,
                )
            }
            Spacer(Modifier.height(8.dp))
            when {
                activeSection.entries.isEmpty() && activeSection.loading -> Box(
                    Modifier.fillMaxWidth().height(168.dp),
                    contentAlignment = Alignment.Center,
                ) { TeakLoadingIndicator() }

                activeSection.entries.isEmpty() -> RankErrorText(activeSection.error ?: "暂无内容") {
                    holder.retrySection(activeIndex)
                }

                else -> RankCardRow(
                    entries = activeSection.entries.take(HOT_RANK_PREVIEW_COUNT),
                    onOpenSeason = onOpenSeason,
                    sidePadding = sidePadding,
                    endPadding = endPadding,
                )
            }
            Spacer(Modifier.height(10.dp))
        }
    }
}

/** 榜单横滑到两端时把剩余横向 delta 吃掉，别传给外层翻页手势。 */
private object HorizontalOverscrollConsumer : NestedScrollConnection {
    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset =
        if (available.x == 0f) Offset.Zero else Offset(available.x, 0f)
}

@Composable
private fun RankCardRow(
    entries: List<BangumiRankEntry>,
    onOpenSeason: (Long) -> Unit,
    sidePadding: Dp,
    endPadding: Dp,
) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val cardWidth: Dp = ((maxWidth - 16.dp) / 3.35f).coerceIn(106.dp, 136.dp)
        FullBleedRow(
            sidePadding = sidePadding,
            endPadding = endPadding,
            modifier = Modifier.nestedScroll(HorizontalOverscrollConsumer),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalPadding = 1.dp,
        ) {
            items(entries, key = { it.seasonId }) { entry ->
                RankCard(entry, cardWidth) { onOpenSeason(entry.seasonId) }
            }
        }
    }
}

@Composable
private fun RankCard(entry: BangumiRankEntry, width: Dp, onClick: () -> Unit) {
    val colors = MiuixTheme.colorScheme
    val cardBorder = rememberFeedCardHairline()
    val interactionSource = remember { MutableInteractionSource() }
    val pressScale = rememberPressScale(interactionSource, pressedScale = 0.978f)
    Column(
        modifier = Modifier
            .width(width)
            .reuseMediaCardLayer()
            .graphicsLayer { scaleX = pressScale; scaleY = pressScale }
            .clip(FeedCardShape)
            .background(colors.surfaceContainer)
            .border(0.5.dp, cardBorder, FeedCardShape)
            .clickable(interactionSource = interactionSource, indication = null, onClick = onClick),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(3f / 4f)
                .background(colors.surfaceContainerHigh),
        ) {
            AsyncImage(
                model = rememberImageRequest(entry.cover),
                contentDescription = entry.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            // 底部渐变：压住浅色海报，保证「全X话」白字可读。
            Box(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(52.dp)
                    .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0x9E000000)))),
            )
            if (entry.rank > 0) {
                RankMedalBadge(entry.rank, Modifier.align(Alignment.TopStart).padding(6.dp))
            }
            if (entry.vip) RankVipBadge(Modifier.align(Alignment.TopEnd).padding(6.dp))
            if (entry.indexShow.isNotBlank()) {
                Text(
                    text = entry.indexShow,
                    color = Color.White,
                    fontSize = 10.5.sp,
                    lineHeight = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(start = 6.dp, end = 6.dp, bottom = 5.dp),
                )
            }
        }
        Column(Modifier.padding(start = 7.dp, end = 7.dp, top = 6.dp, bottom = 7.dp)) {
            Text(
                text = entry.title,
                color = colors.onBackground,
                minLines = 2,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                fontSize = 13.sp,
                lineHeight = 17.sp,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = entry.subtitle.ifBlank { " " },
                color = colors.onBackgroundVariant,
                minLines = 1,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                fontSize = 11.sp,
                lineHeight = 14.5.sp,
            )
        }
    }
}

/** 大会员角标：与「最近追番」卡片同款。 */
@Composable
internal fun RankVipBadge(modifier: Modifier = Modifier) {
    val bg = MiuixTheme.colorScheme.primary
    Box(
        modifier = modifier
            .clip(CircleShape)
            .background(bg)
            .padding(horizontal = 5.dp, vertical = 1.dp),
    ) {
        Text("大会员", color = com.aritxonly.bdfun.design.contrastOnAccent(bg), fontSize = 8.5.sp, lineHeight = 11.sp, maxLines = 1)
    }
}

@Composable
private fun RankErrorText(message: String, onRetry: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(vertical = 18.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(message, color = MiuixTheme.colorScheme.onBackgroundVariant, fontSize = 13.sp)
        Text(
            text = "点击重试",
            color = MiuixTheme.colorScheme.primary,
            fontSize = 13.sp,
            modifier = Modifier
                .clip(HyperCornerShape(8.dp))
                .clickable(onClick = onRetry)
                .padding(horizontal = 12.dp, vertical = 6.dp),
        )
    }
}

/** 每个子榜横条预展示条目数。 */
private const val HOT_RANK_PREVIEW_COUNT = 12

/** 榜单主题色：按榜名匹配，改榜名也不会掉色。 */
internal fun rankAccent(title: String): Color = when {
    title.contains("热门影视") -> Color(0xFFD81B60)
    title.contains("热门动画") || title.contains("番剧") -> Color(0xFFB3261E)
    title.contains("国创") -> Color(0xFFE65100)
    title.contains("搞笑") -> Color(0xFFFFC107)
    title.contains("喜剧") -> Color(0xFFF9A825)
    title.contains("热血") -> Color(0xFFFF3B30)
    title.contains("动作") -> Color(0xFFEF6C00)
    title.contains("奇幻") -> Color(0xFF34C759)
    title.contains("电影") -> Color(0xFFC62828)
    title.contains("动画") -> Color(0xFF00ACC1)
    title.contains("科幻") -> Color(0xFF3949AB)
    title.contains("惊悚") -> Color(0xFF6A1B9A)
    title.contains("悬疑") -> Color(0xFF1E88E5)
    title.contains("励志") -> Color(0xFFD4A017)
    title.contains("萌系") -> Color(0xFFFF8FAB)
    title.contains("运动") -> Color(0xFF2F80ED)
    title.contains("机战") -> Color(0xFF8E44AD)
    title.contains("小说改编") -> Color(0xFF8D6E63)
    title.contains("漫画改编") -> Color(0xFF26A69A)
    title.contains("原创") -> Color(0xFFFF8A00)
    title.contains("恋爱") -> Color(0xFFFF4F9A)
    title.contains("爱情") -> Color(0xFFFF7A9E)
    title.contains("纪录片") -> Color(0xFF558B2F)
    title.contains("电视剧") -> Color(0xFF1565C0)
    title.contains("综艺") -> Color(0xFFF4511E)
    title.contains("中国大陆") -> Color(0xFFAD1457)
    title.contains("战斗") -> Color(0xFFE64A19)
    title.contains("泡面") -> Color(0xFFF2C94C)
    title.contains("动态漫") -> Color(0xFF4DB6AC)
    else -> Color(0xFF9E9E9E)
}

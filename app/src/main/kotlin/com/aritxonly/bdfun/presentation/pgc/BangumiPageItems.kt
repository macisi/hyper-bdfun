package com.aritxonly.bdfun.presentation.pgc

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.aritxonly.bdfun.core.model.pgc.BangumiCard
import com.aritxonly.bdfun.design.HyperCornerShape
import com.aritxonly.bdfun.presentation.common.FullBleedRow
import com.aritxonly.bdfun.presentation.common.PagingFeedFooter
import com.aritxonly.bdfun.presentation.common.discover.DiscoverErrorState
import com.aritxonly.bdfun.ui.FeedCardShape
import com.aritxonly.bdfun.ui.openSeason
import com.aritxonly.bdfun.ui.rememberFeedCardHairline
import com.aritxonly.bdfun.ui.rememberImageRequest
import com.aritxonly.bdfun.ui.rememberOneTakeAnchor
import com.aritxonly.bdfun.ui.rememberPressScale
import com.aritxonly.bdfun.ui.reuseMediaCardLayer
import com.aritxonly.teakui.icons.AppGlyph
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.ChevronForward
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 统一分节标题：3dp 主题色竖条 + 18sp 粗体标题 + 可选右侧带箭头入口。
 * 最近追番、热门排行榜、推荐共用同一套版式语法。
 */
@Composable
internal fun PgcSectionHeader(
    title: String,
    accent: Color = MiuixTheme.colorScheme.primary,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    val colors = MiuixTheme.colorScheme
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp),
    ) {
        Box(
            Modifier
                .width(3.dp)
                .height(16.dp)
                .clip(HyperCornerShape(2.dp))
                .background(accent),
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = title,
            color = colors.onBackground,
            fontSize = 18.sp,
            lineHeight = 22.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (actionLabel != null && onAction != null) {
            Row(
                modifier = Modifier
                    .heightIn(min = 32.dp)
                    .clip(HyperCornerShape(8.dp))
                    .clickable(onClick = onAction)
                    .padding(horizontal = 6.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(actionLabel, color = colors.onBackgroundVariant, fontSize = 13.sp)
                Spacer(Modifier.width(2.dp))
                AppGlyph(
                    symbol = MiuixIcons.Symbol.ChevronForward,
                    tint = colors.onBackgroundVariant,
                    size = 14.dp,
                )
            }
        }
    }
}

/**
 * 最近追番/最近追剧横排：仅当存在追番数据时展示，避免未登录/空态留出孤立标题与空白断层。
 * 顶部扇形头图 `pgc-banner` 始终位于第 0 项，不会产生首项锚点漂移。
 */
internal fun LazyGridScope.bangumiFollowSection(
    state: BangumiPageStateHolder,
    context: android.content.Context,
    sidePadding: androidx.compose.ui.unit.Dp = 10.dp,
    title: String = "最近追番",
    endPadding: androidx.compose.ui.unit.Dp = sidePadding,
) {
    if (state.following.isEmpty()) return
    item(key = "pgc-follow", span = { GridItemSpan(maxLineSpan) }, contentType = "pgc_follow") {
        Column {
            PgcSectionHeader(
                title = title,
                accent = MiuixTheme.colorScheme.primary,
                actionLabel = "查看全部",
                onAction = {
                    com.aritxonly.bdfun.navigateToPgcFollow(context, if (title.contains("剧")) 1 else 0)
                },
            )
            Spacer(Modifier.height(4.dp))
            FullBleedRow(
                sidePadding = sidePadding,
                endPadding = endPadding,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalPadding = 1.dp,
            ) {
                items(state.following, key = { it.seasonId }, contentType = { "pgc_follow_card" }) { item ->
                    Box(Modifier.width(108.dp)) {
                        BangumiCardItem(item) { openBangumi(context, item.seasonId) }
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
        }
    }
}

internal fun LazyGridScope.bangumiPageStateItems(
    state: BangumiPageStateHolder,
    scope: kotlinx.coroutines.CoroutineScope,
) {
    if (state.cards.isEmpty() && state.loading) {
        item(key = "pgc-loading", span = { GridItemSpan(maxLineSpan) }, contentType = "pgc_loading") {
            com.aritxonly.teakui.chrome.TeakLoadingArea()
        }
    }
    state.error?.let { message ->
        if (state.cards.isNotEmpty()) return@let
        item(key = "pgc-error", span = { GridItemSpan(maxLineSpan) }, contentType = "pgc_error") {
            DiscoverErrorState(message) {
                state.retry()
                scope.launch { state.refresh() }
            }
        }
    }
    if (state.cards.isNotEmpty()) {
        item(key = "pgc-footer", span = { GridItemSpan(maxLineSpan) }, contentType = "pgc_footer") {
            BangumiFeedFooter(state) {
                scope.launch { state.loadMore() }
            }
        }
    }
}

@Composable
private fun BangumiFeedFooter(state: BangumiPageStateHolder, onRetry: () -> Unit) {
    val footerError = state.loadMoreError.takeIf { state.cards.isNotEmpty() && !state.loadingMore && !state.loading }
    PagingFeedFooter(
        loadingMore = state.loadingMore,
        error = footerError,
        end = state.end,
        endText = "没有更多了",
        onRetry = onRetry,
    )
}

/** 番剧/追番卡片：3:4 长封面 + 0.5dp 极细描边 + 按压缩放，适配系统字号缩放。 */
@Composable
internal fun BangumiCardItem(item: BangumiCard, onClick: () -> Unit) {
    val anchor = rememberOneTakeAnchor()
    val context = LocalContext.current
    val colors = MiuixTheme.colorScheme
    val cardBorder = rememberFeedCardHairline()
    val interactionSource = remember { MutableInteractionSource() }
    val pressScale = rememberPressScale(interactionSource, pressedScale = 0.978f)
    Column(
        modifier = Modifier
            .then(anchor.modifier)
            .reuseMediaCardLayer()
            .graphicsLayer { scaleX = pressScale; scaleY = pressScale }
            .clip(FeedCardShape)
            .background(colors.surfaceContainer)
            .border(0.5.dp, cardBorder, FeedCardShape)
            .clickable(interactionSource = interactionSource, indication = null) {
                anchor.openSeason(context, item.seasonId, fallback = onClick)
            },
    ) {
        BangumiCardCover(item)
        BangumiCardLabels(item)
    }
}

@Composable
private fun BangumiCardCover(item: BangumiCard) {
    val colors = MiuixTheme.colorScheme
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(3f / 4f)
            .background(colors.surfaceContainerHigh),
    ) {
        AsyncImage(
            model = rememberImageRequest(item.cover),
            contentDescription = item.title,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
        Box(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(52.dp)
                .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0x9E000000)))),
        )
        BangumiCardCoverFooter(item, Modifier.align(Alignment.BottomCenter))
        // 角标统一在右上；接口给了其它角标时优先显示它，顶掉大会员。
        val textBadge = item.badge.takeIf { it.isNotBlank() && !it.contains("会员") }
        if (textBadge != null) BangumiTextBadge(textBadge)
        else if (item.vip) BangumiVipBadge()
    }
}

@Composable
private fun BangumiCardCoverFooter(item: BangumiCard, modifier: Modifier = Modifier) {
    val showRightIndex = item.progress.isNotBlank() && item.indexShow.isNotBlank()
    if (item.followText.isBlank() && !showRightIndex) return
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 6.dp, vertical = 5.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (item.followText.isNotBlank()) {
            Text(
                text = item.followText,
                color = Color.White,
                fontSize = 10.sp,
                lineHeight = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
        } else if (showRightIndex) {
            Spacer(Modifier.weight(1f))
        }
        if (showRightIndex) {
            Text(
                text = item.indexShow,
                color = Color.White,
                fontSize = 10.sp,
                lineHeight = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun BangumiCardLabels(item: BangumiCard) {
    val colors = MiuixTheme.colorScheme
    Column(Modifier.padding(start = 7.dp, end = 7.dp, top = 6.dp, bottom = 7.dp)) {
        Text(
            text = item.title,
            color = colors.onBackground,
            minLines = 2,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            fontSize = 12.5.sp,
            lineHeight = 16.5.sp,
        )
        Spacer(Modifier.height(2.dp))
        val caption = item.progress.ifBlank { item.indexShow }
        Text(
            text = caption.ifBlank { " " },
            color = colors.onBackgroundVariant,
            fontSize = 10.5.sp,
            lineHeight = 14.sp,
            minLines = 1,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** 与个人主页完全同款：主题主色胶囊 + 高对比文字。 */
@Composable
internal fun androidx.compose.foundation.layout.BoxScope.BangumiVipBadge() {
    val bg = MiuixTheme.colorScheme.primary
    Box(
        modifier = Modifier
            .align(Alignment.TopEnd)
            .padding(6.dp)
            .clip(CircleShape)
            .background(bg)
            .padding(horizontal = 5.dp, vertical = 1.dp),
    ) {
        Text("大会员", color = com.aritxonly.bdfun.design.contrastOnAccent(bg), fontSize = 8.5.sp, lineHeight = 11.sp, maxLines = 1)
    }
}

/** 接口 badge（如「独家」）：与大会员角标同一套胶囊，只按文案换底色，避免两套样式。 */
@Composable
private fun androidx.compose.foundation.layout.BoxScope.BangumiTextBadge(text: String) {
    val bg = bangumiBadgeColor(text, MiuixTheme.colorScheme.primary)
    Box(
        modifier = Modifier
            .align(Alignment.TopEnd)
            .padding(6.dp)
            .clip(CircleShape)
            .background(bg)
            .padding(horizontal = 5.dp, vertical = 1.dp),
    ) {
        Text(text, color = com.aritxonly.bdfun.design.contrastOnAccent(bg), fontSize = 8.5.sp, lineHeight = 11.sp, maxLines = 1)
    }
}

private fun bangumiBadgeColor(text: String, primary: Color): Color = when {
    text.contains("独家") -> Color(0xFFE65100)
    text.contains("限免") || text.contains("免费") -> Color(0xFFC62828)
    text.contains("新作") -> Color(0xFF1565C0)
    text.contains("超前") -> Color(0xFF6A1B9A)
    text.contains("会员") -> primary
    else -> Color(0xFF00897B)
}

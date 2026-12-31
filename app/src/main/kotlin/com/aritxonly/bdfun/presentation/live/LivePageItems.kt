package com.aritxonly.bdfun.presentation.live

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.offset
import androidx.compose.ui.unit.sp
import com.aritxonly.bdfun.core.model.live.LiveArea
import com.aritxonly.bdfun.navigateToLogin
import com.aritxonly.bdfun.presentation.common.discover.DiscoverErrorState
import com.aritxonly.bdfun.ui.FeedCardShape
import com.aritxonly.bdfun.ui.LiveAvatar
import com.aritxonly.bdfun.ui.rememberFeedCardHairline
import com.aritxonly.bdfun.ui.rememberPressScale
import com.aritxonly.teakui.icons.AppGlyph
import com.aritxonly.teakui.navigation.TeakChip
import com.aritxonly.teakui.navigation.TeakSlidingChipRow
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.ChevronForward
import top.yukonga.miuix.kmp.icon.symbol.ContactsCircle
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 第一行：我的关注里正在直播的 UP。
 * 紧凑单行小标题带数量，圆角与描边对齐 1A 视频/直播卡片，留出更多首屏空间给直播流。
 */
internal fun LazyGridScope.liveFollowSection(state: LivePageStateHolder, onOpenRoom: (Long) -> Unit) {
    if (state.followers.isEmpty()) return
    item(key = "live-follow", span = { GridItemSpan(maxLineSpan) }, contentType = "live_follow") {
        val colors = MiuixTheme.colorScheme
        val borderColor = rememberFeedCardHairline()
        Column(Modifier.fillMaxWidth()) {
            Text(
                text = "正在直播 · ${state.followers.size}",
                color = colors.onBackgroundVariant,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(start = 2.dp, bottom = 6.dp),
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(FeedCardShape)
                    .background(colors.surfaceContainer)
                    .border(0.5.dp, borderColor, FeedCardShape),
            ) {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                ) {
                    items(state.followers, key = { it.roomId }, contentType = { "live_follow_avatar" }) { user ->
                        LiveAvatar(name = user.name, face = user.face, onClick = { onOpenRoom(user.roomId) })
                    }
                }
            }
        }
    }
}

/** 未登录且无关注直播时，把登录引导放在分区条上方，避免平板/长列表滑不到底看不见。 */
internal fun LazyGridScope.liveLoginPromptSection(loggedIn: Boolean, noFollowers: Boolean) {
    if (loggedIn || !noFollowers) return
    item(key = "live-login", span = { GridItemSpan(maxLineSpan) }, contentType = "live_login") {
        LiveLoginPromptCard()
    }
}

@Composable
private fun LiveLoginPromptCard() {
    val context = LocalContext.current
    val colors = MiuixTheme.colorScheme
    val borderColor = rememberFeedCardHairline()
    val interactionSource = remember { MutableInteractionSource() }
    val scale = rememberPressScale(interactionSource, pressedScale = 0.985f)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(FeedCardShape)
            .background(colors.surfaceContainer)
            .border(0.5.dp, borderColor, FeedCardShape)
            .clickable(interactionSource = interactionSource, indication = null) {
                navigateToLogin(context)
            }
            .padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AppGlyph(MiuixIcons.Symbol.ContactsCircle, colors.onBackgroundVariant, size = 18.dp)
        Text(
            text = "登录后查看关注的主播开播提醒",
            color = colors.onBackgroundVariant,
            fontSize = 13.sp,
            modifier = Modifier.weight(1f),
        )
        AppGlyph(MiuixIcons.Symbol.ChevronForward, colors.onBackgroundVariant.copy(alpha = 0.6f), size = 14.dp)
    }
}

/** 第二行：分区胶囊，形状/尺寸和顶栏分段指示器一致。 */
internal fun LazyGridScope.liveAreaSection(
    state: LivePageStateHolder,
    scope: CoroutineScope,
) {
    if (state.areas.isEmpty()) return
    item(key = "live-areas", span = { GridItemSpan(maxLineSpan) }, contentType = "live_areas") {
        Column {
            Spacer(Modifier.height(if (state.followers.isEmpty()) 0.dp else 2.dp))
            LiveAreaChips(state, scope)
        }
    }
}

/**
 * 分区标签：选中底色由 TeakUI 的分段同款弹簧在胶囊之间滑动，
 * 滚动视口扩到屏幕边缘并加右侧渐隐，避免胶囊在屏幕右端硬切。
 */
@Composable
private fun LiveAreaChips(state: LivePageStateHolder, scope: CoroutineScope) {
    val areas = state.areas
    val chips = remember(areas) {
        buildList {
            add(TeakChip(RecommendedAreaKey, "推荐"))
            areas.forEach { add(TeakChip(it.id, it.name)) }
        }
    }
    val areasById = remember(areas) { areas.associateBy { it.id } }
    val bg = MiuixTheme.colorScheme.background
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .layout { measurable, constraints ->
                val inset = 10.dp.roundToPx()
                val content = measurable.measure(constraints.offset(horizontal = inset * 2))
                layout(constraints.maxWidth, content.height) { content.placeRelative(-inset, 0) }
            },
    ) {
        TeakSlidingChipRow(
            chips = chips,
            selectedKey = state.selectedKey,
            onSelect = { chip ->
                scope.launch {
                    val from = chips.indexOfFirst { it.key == state.selectedKey }
                    val to = chips.indexOfFirst { it.key == chip.key }
                    state.selectArea(areasById[chip.key] ?: LiveArea(RecommendedAreaKey, "推荐"), to - from)
                }
            },
            contentStartPadding = 10.dp,
            verticalPadding = 2.dp,
            elasticTravel = true,
        )
        Box(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .width(22.dp)
                .height(36.dp)
                .background(Brush.horizontalGradient(listOf(Color.Transparent, bg))),
        )
    }
}

private const val RecommendedAreaKey = 0L

/** 网格里的首屏骨架屏 / 首屏错误 / 底部加载更多页脚。 */
internal fun LazyGridScope.livePageStateItems(
    state: LivePageStateHolder,
    scope: CoroutineScope,
    columnCount: Int,
) {
    if (state.cards.isEmpty() && state.loading) {
        liveSkeletonItems(columnCount)
        return
    }
    state.error?.let { message ->
        if (state.cards.isNotEmpty()) return@let
        item(key = "live-error", span = { GridItemSpan(maxLineSpan) }, contentType = "live_error") {
            DiscoverErrorState(message) {
                state.retry()
                scope.launch { state.refresh() }
            }
        }
        return
    }
    if (state.cards.isEmpty()) {
        item(key = "live-empty", span = { GridItemSpan(maxLineSpan) }, contentType = "live_empty") {
            DiscoverErrorState("当前分区暂无开播房间") {
                state.retry()
                scope.launch { state.refresh() }
            }
        }
        return
    }
    item(key = "live-footer", span = { GridItemSpan(maxLineSpan) }, contentType = "live_footer") {
        LiveFeedFooter(state, scope)
    }
}

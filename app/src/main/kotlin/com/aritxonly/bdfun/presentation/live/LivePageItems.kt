package com.aritxonly.bdfun.presentation.live

import com.aritxonly.teakui.teakContainerShape
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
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
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontWeight
import com.aritxonly.bdfun.design.HyperCornerShape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.offset
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.aritxonly.bdfun.core.model.live.LiveArea
import com.aritxonly.bdfun.core.model.live.LiveCard
import com.aritxonly.bdfun.presentation.live.LivePageStateHolder
import com.aritxonly.bdfun.presentation.common.discover.DiscoverErrorState
import com.aritxonly.bdfun.presentation.common.discover.DiscoverSectionTitle
import com.aritxonly.bdfun.navigateToLogin
import com.aritxonly.bdfun.ui.AnchorBadge
import com.aritxonly.bdfun.ui.FeedCardShape
import com.aritxonly.bdfun.ui.LiveAvatar
import com.aritxonly.bdfun.ui.rememberImageRequest
import com.aritxonly.teakui.navigation.TeakChip
import com.aritxonly.teakui.navigation.TeakSlidingChipRow
import kotlinx.coroutines.launch
import com.aritxonly.bdfun.ui.reuseMediaCardLayer
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 第一行：我的关注里正在直播的 UP。
 * 小标题在卡片外面（和番剧页「最近追番」同款大小/位置），圆角卡片只包住头像行。
 */
internal fun LazyGridScope.liveFollowSection(state: LivePageStateHolder, onOpenRoom: (Long) -> Unit) {
    if (state.followers.isEmpty()) return
    item(key = "live-follow", span = { GridItemSpan(maxLineSpan) }, contentType = "live_follow") {
        Column(Modifier.fillMaxWidth()) {
            // 和番剧页小节标题同一份实现（DiscoverSectionTitle：20sp Bold）。
            DiscoverSectionTitle("正在直播")
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(teakContainerShape(18.dp))
                    .background(MiuixTheme.colorScheme.surfaceContainer),
            ) {
                LazyRow(
                    // 和动态页顶部圆角卡内一致：14dp 内边距 + 12dp 头像间距。
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding = PaddingValues(14.dp),
                ) {
                    items(state.followers, key = { it.roomId }, contentType = { "live_follow_avatar" }) { user ->
                        LiveAvatar(name = user.name, face = user.face, onClick = { onOpenRoom(user.roomId) })
                    }
                }
            }
        }
    }
}

/** 第二行：分区胶囊，形状/尺寸和顶栏分段指示器一致。 */
internal fun LazyGridScope.liveAreaSection(
    state: LivePageStateHolder,
    scope: kotlinx.coroutines.CoroutineScope,
) {
    if (state.areas.isEmpty()) return
    item(key = "live-areas", span = { GridItemSpan(maxLineSpan) }, contentType = "live_areas") {
        Column {
            Spacer(Modifier.height(if (state.followers.isEmpty()) 0.dp else 4.dp))
            LiveAreaChips(state, scope)
        }
    }
}

/**
 * 分区标签：选中底色由 TeakUI 的分段同款弹簧在胶囊之间滑动，
 * 不再是「点谁谁瞬间变粉、上一个瞬间变白」的两段硬切。
 */
@Composable
private fun LiveAreaChips(state: LivePageStateHolder, scope: kotlinx.coroutines.CoroutineScope) {
    val areas = state.areas
    val chips = remember(areas) {
        buildList {
            add(TeakChip(RecommendedAreaKey, "推荐"))
            areas.forEach { add(TeakChip(it.id, it.name)) }
        }
    }
    val areasById = remember(areas) { areas.associateBy { it.id } }
    TeakSlidingChipRow(
        chips = chips,
        // LiveArea.id 已按「area_v2_id 为 0 时退回 parent id」保证唯一，直接当选中键用。
        selectedKey = state.selectedKey,
        onSelect = { chip ->
            scope.launch {
                val from = chips.indexOfFirst { it.key == state.selectedKey }
                val to = chips.indexOfFirst { it.key == chip.key }
                state.selectArea(areasById[chip.key] ?: LiveArea(RecommendedAreaKey, "推荐"), to - from)
            }
        },
        // 网格两侧各留 12dp。把标签的滚动视口扩到两端，只给首枚标签留起始间距。
        modifier = Modifier.layout { measurable, constraints ->
            val inset = 12.dp.roundToPx()
            val row = measurable.measure(constraints.offset(horizontal = inset * 2))
            layout(constraints.maxWidth, row.height) { row.placeRelative(-inset, 0) }
        },
        contentStartPadding = 12.dp,
        verticalPadding = 4.dp,
        elasticTravel = true,
    )
}

private const val RecommendedAreaKey = 0L

/** 网格里的加载 / 空态 / 未登录提示。 */
internal fun LazyGridScope.livePageStateItems(
    state: LivePageStateHolder,
    scope: kotlinx.coroutines.CoroutineScope,
    loggedIn: Boolean,
) {
    if (state.cards.isEmpty() && state.loading) {
        item(key = "live-loading", span = { GridItemSpan(maxLineSpan) }, contentType = "live_loading") {
            com.aritxonly.teakui.chrome.TeakLoadingArea()
        }
    }
    state.error?.let { message ->
        if (state.cards.isNotEmpty()) return@let
        item(key = "live-error", span = { GridItemSpan(maxLineSpan) }, contentType = "live_error") {
            DiscoverErrorState(message) {
                state.retry()
                scope.launch { state.refresh() }
            }
        }
    }
    state.loadMoreError?.let { message ->
        if (state.cards.isEmpty() || state.loading) return@let
        item(key = "live-load-more-error", span = { GridItemSpan(maxLineSpan) }, contentType = "live_error") {
            DiscoverErrorState("$message · 点击重试") {
                scope.launch { state.loadMore() }
            }
        }
    }
    if (!loggedIn && state.followers.isEmpty()) {
        item(key = "live-login", span = { GridItemSpan(maxLineSpan) }, contentType = "live_login") {
            val context = LocalContext.current
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(FeedCardShape)
                    .background(MiuixTheme.colorScheme.surfaceContainer)
                    .clickable(interactionSource = null, indication = null) {
                        navigateToLogin(context)
                    }
                    .padding(16.dp),
            ) {
                Text(
                    "登录后在这里看到关注的直播",
                    color = MiuixTheme.colorScheme.onBackgroundVariant,
                    fontSize = 13.sp,
                )
            }
        }
    }
}

/** 直播卡片：与首页视频卡统一无框规范（12dp 圆角封面 + 光学细描边 + 紧贴标题 + 单行主播·看过）。 */
@Composable
internal fun LiveGridCard(live: LiveCard, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val colors = MiuixTheme.colorScheme
    val coverShape = HyperCornerShape(12.dp)
    val isDark = colors.background.luminance() < 0.5f
    val hairline = if (isDark) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.05f)
    val metaStyle = TextStyle(
        fontSize = 11.5.sp,
        lineHeight = 15.sp,
        fontFeatureSettings = "tnum",
        platformStyle = PlatformTextStyle(includeFontPadding = false),
    )
    Column(
        modifier = modifier
            .reuseMediaCardLayer()
            .clickable(interactionSource = null, indication = null, onClick = onClick),
    ) {
        Box(
            Modifier.fillMaxWidth().aspectRatio(16f / 9f)
                .clip(coverShape)
                .border(0.5.dp, hairline, coverShape)
                .background(colors.surfaceContainerHigh),
        ) {
            AsyncImage(
                model = rememberImageRequest(live.cover),
                contentDescription = live.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            if (live.areaName.isNotBlank()) {
                Box(
                    Modifier.align(Alignment.BottomEnd).padding(end = 6.dp, bottom = 6.dp)
                        .clip(HyperCornerShape(6.dp)).background(Color(0xB809090B))
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                ) {
                    Text(live.areaName, color = Color.White, fontSize = 10.5.sp, fontWeight = FontWeight.Medium, lineHeight = 12.sp, maxLines = 1)
                }
            }
        }
        Column(Modifier.padding(start = 2.dp, end = 0.dp, top = 8.dp, bottom = 2.dp)) {
            Text(
                text = live.title,
                color = colors.onBackground,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                style = TextStyle(
                    fontSize = 13.5.sp, lineHeight = 18.5.sp, letterSpacing = (-0.15).sp,
                    fontWeight = FontWeight.Medium, platformStyle = PlatformTextStyle(includeFontPadding = false),
                ),
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(4.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(live.uname, color = colors.onBackgroundVariant, style = metaStyle,
                    maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                if (live.watchedText.isNotBlank()) {
                    Text(" · ${live.watchedText}", color = colors.onBackgroundVariant, style = metaStyle, maxLines = 1, softWrap = false)
                }
            }
        }
    }
}

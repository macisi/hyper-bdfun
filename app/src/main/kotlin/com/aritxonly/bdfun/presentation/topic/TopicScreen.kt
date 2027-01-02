package com.aritxonly.bdfun

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aritxonly.bdfun.core.model.feed.FeedItem
import com.aritxonly.bdfun.core.model.video.VideoItem
import com.aritxonly.bdfun.feature.home.presentation.AppPullToRefresh
import com.aritxonly.bdfun.feature.settings.presentation.SettingsBindings
import com.aritxonly.bdfun.feature.topic.application.TopicStateHolder
import com.aritxonly.bdfun.feature.topic.application.TopicUiState
import com.aritxonly.bdfun.ui.ActivityPageOptions
import com.aritxonly.bdfun.ui.ActivityPageSlots
import com.aritxonly.bdfun.ui.FeedCard
import com.aritxonly.bdfun.ui.FeedCardActions
import com.aritxonly.bdfun.ui.FeedCardPresentation
import com.aritxonly.bdfun.ui.LocalRichTextDependencies
import com.aritxonly.bdfun.ui.TeakActivityScaffold
import com.aritxonly.bdfun.ui.buildSystemShareChooserIntent
import com.aritxonly.bdfun.ui.showToast
import com.aritxonly.teakui.TeakIconButton
import com.aritxonly.teakui.chrome.TeakChromeDefaults
import com.aritxonly.teakui.chrome.TeakLoadingIndicator
import com.aritxonly.teakui.chrome.TrackTeakPageScroll
import com.aritxonly.teakui.chrome.centeredListWidth
import com.aritxonly.teakui.chrome.rememberTeakPageScrollState
import com.aritxonly.teakui.icons.AppGlyph
import com.aritxonly.teakui.navigation.TeakMorphMenuState
import com.aritxonly.teakui.theme.LocalTeakContentColors
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Share
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 话题详情页主体：保留 HyperOS 4 `#F3F3F3 / #000000` 默认画布以托起 `FeedCard` 卡片层次；
 * `limitContentWidth = false` 让顶部主题渐变头铺满全宽，头部正文与动态卡片单独 `.centeredListWidth()`。
 * 更多菜单/举报弹窗统一挂载在 `slots.menuOverlay` 中以防 `LayerBackdrop` 自采样闪退。
 */
@Composable
internal fun TopicScreen(
    holder: TopicStateHolder,
    settings: SettingsBindings,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val state by holder.state.collectAsStateWithLifecycle()
    val pageScroll = rememberTeakPageScrollState()
    val listState = rememberLazyListState()
    val menuState = remember { SpaceDynamicMenuState() }

    LaunchedEffect(holder) {
        launch { holder.loadDetail() }
        launch { holder.refreshFeed() }
    }
    BindTopicLoadMore(listState, state, holder::loadMore)

    val shareTopic: () -> Unit = {
        val url = state.detail?.shareUrl?.takeIf { it.isNotBlank() }
            ?: "https://m.bilibili.com/topic-detail?topic_id=${state.topicId}"
        context.startActivity(buildSystemShareChooserIntent(context, "#${state.displayTitle}#\n$url"))
    }
    TeakActivityScaffold(
        settings = settings,
        onBack = onBack,
        pageState = pageScroll,
        options = ActivityPageOptions(title = state.displayTitle, limitContentWidth = false, showScrollTop = true, backRevealed = null),
        slots = ActivityPageSlots(
            topBarActions = {
                TeakIconButton(onClick = shareTopic) {
                    AppGlyph(MiuixIcons.Symbol.Share, tint = MiuixTheme.colorScheme.onBackground, size = 20.dp)
                }
            },
            menuOverlay = {
                SpaceDynamicMenuHost(menuState) { item, reason ->
                    scope.launch { holder.reportDynamic(item, reason)?.let { context.showToast(it) } }
                }
            },
        ),
    ) {
        TopicFeedList(listState, state, menuState, holder, scope)
    }
}

@Composable
private fun BindTopicLoadMore(
    listState: LazyListState,
    state: TopicUiState,
    onLoadMore: suspend () -> Unit,
) {
    val currentOnLoadMore by rememberUpdatedState(onLoadMore)
    val shouldLoadMore by remember(listState) {
        derivedStateOf {
            val info = listState.layoutInfo
            val total = info.totalItemsCount
            val lastVisible = info.visibleItemsInfo.lastOrNull()?.index ?: 0
            total > 0 && lastVisible >= total - 3
        }
    }
    LaunchedEffect(shouldLoadMore, state.hasMore, state.loading, state.loadingMore, state.loadMoreError) {
        if (shouldLoadMore && state.hasMore && !state.loading && !state.loadingMore && state.loadMoreError == null) {
            currentOnLoadMore()
        }
    }
}

@Composable
private fun TopicFeedList(
    listState: LazyListState,
    state: TopicUiState,
    menuState: SpaceDynamicMenuState,
    holder: TopicStateHolder,
    scope: kotlinx.coroutines.CoroutineScope,
) {
    val context = LocalContext.current
    val richDeps = LocalRichTextDependencies.current
    LaunchedEffect(richDeps) { richDeps.emotes.ensure() }
    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + TeakChromeDefaults.TopOverlayHeight
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val canvasColor = LocalTeakContentColors.current.groupedBackground
    var showRefresh by remember { mutableStateOf(false) }
    TrackTeakPageScroll(listState)
    AppPullToRefresh(
        isRefreshing = showRefresh,
        onRefresh = {
            scope.launch {
                showRefresh = true
                try {
                    val d = launch { holder.loadDetail() }
                    val f = launch { holder.refreshFeed() }
                    d.join(); f.join()
                } finally {
                    showRefresh = false
                }
            }
        },
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = statusTop),
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = navBottom + 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item(key = "topic-hero") {
                TopicHeroHeader(
                    state = state,
                    topPadding = statusTop,
                    canvasColor = canvasColor,
                    onOpenCreator = { mid -> navigateToSpace(context, mid) },
                    onOpenRelatedTopic = { id, name -> navigateToTopic(context, id, name) },
                    onToggleLike = { scope.launch { holder.toggleTopicLike()?.let { context.showToast(it) } } },
                    onToggleFavorite = { scope.launch { holder.toggleTopicFavorite()?.let { context.showToast(it) } } },
                    onSelectSort = { sortBy -> scope.launch { holder.selectSort(sortBy) } },
                )
            }
            when {
                state.loading && state.items.isEmpty() -> item(key = "topic-loading") {
                    Box(Modifier.fillMaxWidth().padding(vertical = 48.dp), contentAlignment = Alignment.Center) {
                        TeakLoadingIndicator(label = "正在加载话题动态…")
                    }
                }
                state.error != null && state.items.isEmpty() -> item(key = "topic-error") {
                    TopicStateBlock(state.error!!, "重试") { scope.launch { holder.refreshFeed() } }
                }
                state.items.isEmpty() -> item(key = "topic-empty") {
                    TopicStateBlock("该话题下暂无动态", null, null)
                }
                else -> {
                    items(state.items, key = { it.id }) { item ->
                        TopicFeedCardRow(
                            item = item,
                            menuState = menuState,
                            onLike = { scope.launch { holder.toggleLike(item)?.let { context.showToast(it) } } },
                            onOpenFeed = { target -> navigateToFeed(context, target) },
                            onOpenVideo = { video -> navigateToVideo(context, video) },
                        )
                    }
                    item(key = "topic-footer") {
                        TopicFeedFooter(state.loadingMore, state.loadMoreError, state.hasMore) {
                            scope.launch { holder.loadMore() }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TopicFeedCardRow(
    item: FeedItem,
    menuState: SpaceDynamicMenuState,
    onLike: () -> Unit,
    onOpenFeed: (FeedItem) -> Unit,
    onOpenVideo: (VideoItem) -> Unit,
) {
    val morph = remember(item.id) { TeakMorphMenuState() }
    Box(modifier = Modifier.fillMaxWidth().centeredListWidth().padding(horizontal = 12.dp)) {
        FeedCard(
            item = item,
            presentation = FeedCardPresentation(liked = item.liked),
            actions = FeedCardActions(
                onOpen = { onOpenFeed(item) },
                onOpenVideo = onOpenVideo,
                onLike = onLike,
                onComment = { onOpenFeed(item) },
                onRepost = { onOpenFeed(item) },
                onOpenForwarded = onOpenFeed,
                moreMorphState = morph,
                onOriginalMore = { original, anchor -> menuState.open(original, anchor) },
                onMore = { menuState.open(item, morph) },
                onLongPressRect = { rect -> menuState.longPress(item, Offset(rect.left, rect.top)) },
            ),
        )
    }
}

@Composable
private fun TopicStateBlock(message: String, actionLabel: String?, onAction: (() -> Unit)?) {
    Column(
        modifier = Modifier.fillMaxWidth().centeredListWidth().padding(vertical = 48.dp, horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(text = message, color = MiuixTheme.colorScheme.onBackgroundVariant, fontSize = 14.sp)
        if (actionLabel != null && onAction != null) {
            Button(onClick = onAction, cornerRadius = 20.dp) {
                Text(actionLabel, fontSize = 14.sp)
            }
        }
    }
}

@Composable
private fun TopicFeedFooter(
    loadingMore: Boolean,
    error: String?,
    hasMore: Boolean,
    onRetry: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (error != null) Modifier.clickable(onClick = onRetry) else Modifier)
            .padding(vertical = 18.dp),
        contentAlignment = Alignment.Center,
    ) {
        when {
            loadingMore -> TeakLoadingIndicator(label = "加载更多…")
            error != null -> Text(error, color = MiuixTheme.colorScheme.onBackgroundVariant, fontSize = 13.sp)
            !hasMore -> Text("没有更多动态了", color = MiuixTheme.colorScheme.onBackgroundVariant, fontSize = 12.5.sp)
        }
    }
}

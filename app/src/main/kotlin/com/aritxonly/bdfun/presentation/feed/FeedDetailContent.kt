package com.aritxonly.bdfun

import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aritxonly.bdfun.ui.ActivityDiscOptions
import com.aritxonly.bdfun.ui.ActivityPageOptions
import com.aritxonly.bdfun.ui.ActivityPageSlots
import com.aritxonly.bdfun.ui.PageUnderlayOptions

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.aritxonly.teakui.chrome.TeakChromeDefaults
import com.aritxonly.teakui.chrome.TeakPageBottomShade
import com.aritxonly.teakui.chrome.centeredListWidth
import com.aritxonly.teakui.chrome.isWideFoldTopBar
import com.aritxonly.teakui.chrome.rememberTeakPageScrollState
import com.aritxonly.teakui.theme.LocalTeakContentColors
import top.yukonga.miuix.kmp.theme.MiuixTheme
import com.aritxonly.bdfun.core.model.feed.FeedItem
import com.aritxonly.bdfun.ui.CommentEditorScrim
import com.aritxonly.bdfun.ui.CommentReplyBar
import com.aritxonly.bdfun.ui.CommentThreadBackdropLayers
import com.aritxonly.bdfun.ui.CommentThreadOverlaySlot
import com.aritxonly.bdfun.ui.DynamicReportDialog
import com.aritxonly.bdfun.ui.FeedCardMenuHost
import com.aritxonly.bdfun.ui.LocalVideoPageState
import com.aritxonly.bdfun.ui.TeakActivityScaffold
import com.aritxonly.bdfun.ui.showToast
import com.aritxonly.teakui.navigation.TeakMorphMenuState

@Composable
internal fun FeedDetailContent(
    dynamic: FeedItem, onBack: () -> Unit,
    commentRoot: Long = 0L, commentTarget: Long = 0L,
) {
    val context = LocalContext.current
    val runtime = rememberFeedDetailRuntime(dynamic)
    val controller = runtime.controller
    val snapshot by key(controller) { controller.state.collectAsStateWithLifecycle() }
    val sessionMid = AppGraph.session.value?.mid
    LaunchedEffect(controller) { controller.load() }
    LaunchedEffect(controller, snapshot.detail.mid, snapshot.detail.ipLocation) { controller.loadIpLocation() }
    LaunchedEffect(controller, snapshot.detail.mid, sessionMid) { controller.loadFollow(sessionMid) }
    val actions = remember(runtime, context) { FeedDetailActions(controller, runtime.scope, context) }
    var commentScrollRequest by remember { mutableIntStateOf(0) }
    var menuItem by remember { mutableStateOf<FeedItem?>(null) }
    var menuState by remember { mutableStateOf<TeakMorphMenuState?>(null) }
    var reportItem by remember { mutableStateOf<FeedItem?>(null) }
    val pageScope = rememberCoroutineScope()
    val pageState = remember { AppGraph.videoPageState(pageScope) }
    val pageScrollState = rememberTeakPageScrollState()
    val authorReveal = rememberFeedDetailAuthorReveal(pageScrollState, snapshot.detail.name.isNotBlank())
    val wideTopBar = isWideFoldTopBar()
    // 楼中楼的页面级覆盖宿主：动态详情的评论页和视频页共用同一套顶层渲染。
    val commentThreadOverlayHost = remember { com.aritxonly.bdfun.ui.CommentThreadOverlayHost() }
    val onOpenAuthorSpace = remember(context, snapshot.detail.mid) {
        { if (snapshot.detail.mid > 0L) navigateToSpace(context, snapshot.detail.mid) }
    }
    val overlayBindings = FeedDetailOverlayBindings(
        menuItem = menuItem, menuState = menuState, reportItem = reportItem,
        onComment = { commentScrollRequest++ },
        onDismissMenu = { menuItem = null; menuState = null },
        onRequestReport = { reportItem = it },
        onDismissReport = { reportItem = null },
    )
    CompositionLocalProvider(
        LocalVideoPageState provides pageState,
        com.aritxonly.bdfun.ui.LocalCommentThreadOverlayHost provides commentThreadOverlayHost,
    ) {
        TeakActivityScaffold(
            settings = AppGraph.settings, onBack = onBack, pageState = pageScrollState,
            options = ActivityPageOptions(
                // 保持非空以启用居中阅读列，小标题改用 topBarCenter/topBarLeading 显示作者头像与昵称。
                title = "", customMorphMenuHost = true,
                underlay = PageUnderlayOptions(topBarAlpha = (1f - commentThreadOverlayHost.backdropProgress).coerceIn(0f, 1f)),
            ),
            disc = ActivityDiscOptions(discLift = com.aritxonly.bdfun.ui.BackgroundDiscDockLift, discEndPadding = 0.dp),
            slots = ActivityPageSlots(
                bottomShade = false,
                topBarLeading = { if (wideTopBar) FeedDetailWideTopBarLeading(snapshot.detail, authorReveal, onOpenAuthorSpace) },
                topBarCenter = { if (!wideTopBar) FeedDetailCompactTopBarCenter(snapshot.detail, authorReveal, onOpenAuthorSpace) },
                topOverlay = { FeedDetailTopOverlay(snapshot, actions, pageState, overlayBindings) },
            ),
        ) {
            FeedDetailBody(
                snapshot = snapshot, actions = actions,
                backdropProgress = commentThreadOverlayHost.backdropProgress,
                wideTopBar = wideTopBar, materialProgress = pageScrollState.materialProgress,
                commentRoot = commentRoot, commentTarget = commentTarget, commentScrollRequest = commentScrollRequest,
                onBack = onBack, onMore = { item, anchor -> menuItem = item; menuState = anchor },
            )
        }
    }
}

private data class FeedDetailOverlayBindings(
    val menuItem: FeedItem?,
    val menuState: TeakMorphMenuState?,
    val reportItem: FeedItem?,
    val onComment: () -> Unit,
    val onDismissMenu: () -> Unit,
    val onRequestReport: (FeedItem) -> Unit,
    val onDismissReport: () -> Unit,
)

@Composable
private fun rememberFeedDetailAuthorReveal(
    pageScrollState: com.aritxonly.teakui.chrome.TeakPageScrollState,
    hasAuthorName: Boolean,
): Float {
    val authorPassPx = with(LocalDensity.current) { 52.dp.roundToPx() }
    val showAuthorInTopBar by remember(pageScrollState, hasAuthorName, authorPassPx) {
        derivedStateOf {
            if (!hasAuthorName) return@derivedStateOf false
            val list = pageScrollState.scrollableState as? LazyListState
            if (list != null) {
                list.firstVisibleItemIndex > 1 ||
                    (list.firstVisibleItemIndex == 1 && list.firstVisibleItemScrollOffset >= authorPassPx)
            } else {
                pageScrollState.collapse > TeakChromeDefaults.SmallTitleThreshold
            }
        }
    }
    val reveal by animateFloatAsState(
        targetValue = if (showAuthorInTopBar) 1f else 0f,
        animationSpec = tween(durationMillis = 220),
        label = "feedDetailTopBarAuthorReveal",
    )
    return reveal
}

@Composable
private fun FeedDetailWideTopBarLeading(detail: FeedItem, authorReveal: Float, onOpenSpace: () -> Unit) {
    Box(Modifier.padding(start = 12.dp), contentAlignment = Alignment.CenterStart) {
        Text(
            text = "动态详情",
            color = MiuixTheme.colorScheme.onBackground,
            style = MiuixTheme.textStyles.title2,
            maxLines = 1,
            modifier = Modifier.graphicsLayer { alpha = (1f - authorReveal).coerceIn(0f, 1f) },
        )
        FeedDetailTopBarAuthor(detail = detail, reveal = authorReveal, compact = false, onOpenSpace = onOpenSpace)
    }
}

@Composable
private fun FeedDetailCompactTopBarCenter(detail: FeedItem, authorReveal: Float, onOpenSpace: () -> Unit) {
    Box(Modifier.padding(horizontal = 56.dp), contentAlignment = Alignment.Center) {
        FeedDetailTopBarAuthor(detail = detail, reveal = authorReveal, compact = true, onOpenSpace = onOpenSpace)
    }
}

@Composable
private fun androidx.compose.foundation.layout.BoxScope.FeedDetailTopOverlay(
    snapshot: com.aritxonly.bdfun.feature.feed.application.FeedDetailUiState,
    actions: FeedDetailActions,
    pageState: com.aritxonly.bdfun.ui.VideoPagePresentationState,
    bindings: FeedDetailOverlayBindings,
) {
    val pageBackground = LocalTeakContentColors.current.background
    // 与 CommentEditorSheet 的 bottomRaise 保持一致，避免宽屏开启抬高后间隙透字。
    val bottomLift = if (AppGraph.settings.bottomBarRaise) TeakChromeDefaults.RaisedBottomBarExtra else 0.dp
    CommentThreadBackdropLayers(pageState.commentThreadVisible, thread = { CommentThreadOverlaySlot() }) {
        TeakPageBottomShade(modifier = Modifier.centeredListWidth(), background = pageBackground, lift = bottomLift)
        val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .centeredListWidth()
                .height(navBottom + bottomLift + 68.dp)
                .background(
                    Brush.verticalGradient(
                        0f to pageBackground.copy(alpha = 0f),
                        0.38f to pageBackground.copy(alpha = 0.72f),
                        0.78f to pageBackground.copy(alpha = 0.94f),
                        1f to pageBackground.copy(alpha = 0.98f),
                    ),
                ),
        )
        CommentEditorScrim(pageState.replyEditing, pageState.replyAuxiliary, pageState.replyBackProgress) { pageState.dismissReply++ }
        CommentReplyBar(
            modifier = Modifier.align(Alignment.BottomCenter).centeredListWidth(),
            expandedVideoStyle = true,
            showSyncToDynamic = false,
            collapsedAction = if (pageState.commentThreadVisible) null else {
                { FeedDetailActionBar(snapshot, actions, bindings.onComment) }
            },
        )
        FeedDetailOverlays(
            detailMid = snapshot.detail.mid,
            following = snapshot.following,
            followBusy = snapshot.followBusy,
            actions = actions,
            bindings = bindings,
        )
    }
}

@Composable
private fun FeedDetailBody(
    snapshot: com.aritxonly.bdfun.feature.feed.application.FeedDetailUiState,
    actions: FeedDetailActions,
    backdropProgress: Float,
    wideTopBar: Boolean,
    materialProgress: Float,
    commentRoot: Long,
    commentTarget: Long,
    commentScrollRequest: Int,
    onBack: () -> Unit,
    onMore: (FeedItem, TeakMorphMenuState) -> Unit,
) {
    val pageBackground = LocalTeakContentColors.current.background
    // 和视频详情同款平铺底色：评论区、折叠回复的分组灰都基于这份白色，
    // 不然页面会落回外壳的 grouped 灰，折叠回复和背景同色看不见。
    Box(Modifier.fillMaxSize().background(pageBackground)) {
        FeedDetailScreen(
            snapshot = snapshot, actions = actions, onBack = onBack,
            onMore = onMore,
            commentRoot = commentRoot, commentTarget = commentTarget, commentScrollRequest = commentScrollRequest,
        )
        if (!wideTopBar && materialProgress > 0.001f) {
            val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
            Box(
                Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .height(statusTop + TeakChromeDefaults.TopOverlayHeight + 10.dp)
                    .graphicsLayer { alpha = materialProgress.coerceIn(0f, 1f) }
                    .background(
                        Brush.verticalGradient(
                            0f to pageBackground.copy(alpha = 0.94f),
                            0.62f to pageBackground.copy(alpha = 0.78f),
                            1f to pageBackground.copy(alpha = 0f),
                        ),
                    ),
            )
        }
        // 底色进入页面采样层，顶栏仍在其上绘制并渐进模糊；标题和列表位置保持不变。
        if (backdropProgress > 0f) {
            Box(Modifier.fillMaxSize().graphicsLayer {
                translationY = (1f - backdropProgress.coerceIn(0f, 1f)) * size.height
            }.background(pageBackground))
        }
    }
}

/** 详情页的玻璃形变菜单与举报弹窗，挂在采样树外避免 RenderNode 自采样。 */
@Composable
private fun FeedDetailOverlays(
    detailMid: Long,
    following: Boolean?,
    followBusy: Boolean,
    actions: FeedDetailActions,
    bindings: FeedDetailOverlayBindings,
) {
    val context = LocalContext.current
    val isDetailAuthor = bindings.menuItem != null && bindings.menuItem.mid == detailMid
    FeedCardMenuHost(
        item = bindings.menuItem,
        menuState = bindings.menuState,
        onDismiss = bindings.onDismissMenu,
        onReport = bindings.onRequestReport,
        onMessage = { context.showToast(it) },
        canUnfollowOverride = if (isDetailAuthor) (following == true && !followBusy) else null,
        onUnfollowOverride = if (isDetailAuthor) actions::unfollow else null,
    )
    com.aritxonly.teakui.navigation.LocalTeakMorphMenu.current?.let {
        com.aritxonly.teakui.navigation.TeakMorphMenuOverlay(it)
    }
    bindings.reportItem?.let { item ->
        DynamicReportDialog(
            item = item,
            onDismiss = bindings.onDismissReport,
            onSubmit = { reason -> actions.report(item, reason, bindings.onDismissReport) },
        )
    }
}

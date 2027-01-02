package com.aritxonly.bdfun.ui

import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.aritxonly.bdfun.core.model.feed.FeedItem
import com.aritxonly.bdfun.feature.feed.presentation.FeedState
import com.aritxonly.bdfun.feature.settings.presentation.LocalSettingsBindings
import com.aritxonly.teakui.interaction.blockTouches
import com.aritxonly.teakui.search.TeakSearchTransitionDefaults
import com.aritxonly.teakui.search.teakSearchUnderlay
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * 进入 UP 页的一套视觉参数与动作。
 *
 * 单独打包：主页面为它保留的组合期状态太多，直接铺在参数里会超过尺寸门槛，
 * 也让「转场」这件事只在一个地方解释。
 */
internal class FeedUpVisual(
    val upFocus: Boolean,
    val entryMid: Long?,
    val entrySequence: Int,
    /** 当前分类（all / video / pgc）：UP 页的卡片跟着它过滤。 */
    val tabKey: String,
    /** 0 → 1 的弹簧进度（搜索一镜到底同一条时间线）。 */
    val progress: () -> Float,
    /** UP 页从卡片原位升到顶栏的初始下移距离。 */
    val risePx: Float,
    /** 退让层要画的「切页前那一份列表」及其滚动位置。 */
    val underlayItems: List<FeedItem>,
    val underlayList: LazyStaggeredGridState,
    /** 动态页那张头像卡片用的环：固定停在「全部动态」，和 UP 页的动环是两份状态。 */
    val cardRing: FeedAvatarRingState,
    /** 顶部下拉退出手势：跟手倒放同一套一镜到底。 */
    val pull: FeedUpPullController,
    val enterUp: (Long) -> Unit,
    val exitUp: () -> Unit,
)

/**
 * UP 页的进出状态：点头像 → 上移开新页；点「全部动态」/返回键 → 原路退回。
 *
 * 分类列表在前后台始终使用同一份网格状态，回到分类时不换列表、不重置位置。
 */
@Composable
internal fun rememberFeedUpTransition(
    state: FeedState,
    scrollStates: FeedTabScrollStates,
    tabKey: String,
    loggedIn: Boolean,
    scope: CoroutineScope,
    /** 同一份一镜到底进度上报给主壳：顶部分段与内容必须共用一条时间线。 */
    onProgress: (Float) -> Unit = {},
    active: Boolean = true,
): FeedUpVisual {
    val upFocus = state.filterMid != null
    val control = rememberFeedUpControl(state, scrollStates, tabKey, loggedIn, scope, upFocus, onProgress, active)
    // 卡片顶上边距是「顶栏高 + 8dp」、内部还有 14dp，新顶栏只有 4dp：
    // 把 UP 页整块下移这个差值起步，头像看起来就是从列表里那张卡片升上来的。
    val risePx = with(LocalDensity.current) { (FeedTopBarHeight + 16.dp).toPx() }
    // 转场期间新旧两行头像同时在场：卡片静态环和 UP 页的动环必须是两份状态。
    val cardRing = remember { FeedAvatarRingState() }
    return FeedUpVisual(
        upFocus = upFocus,
        entryMid = control.entryMid,
        entrySequence = control.entrySequence,
        tabKey = tabKey,
        progress = control.progress,
        risePx = risePx,
        underlayItems = control.underlayItems,
        underlayList = control.underlayList,
        cardRing = cardRing,
        pull = control.pull,
        enterUp = control.enterUp,
        exitUp = control.exitUp,
    )
}

private class FeedUpControl(
    val entryMid: Long?,
    val entrySequence: Int,
    val progress: () -> Float,
    val pull: FeedUpPullController,
    val underlayItems: List<FeedItem>,
    val underlayList: LazyStaggeredGridState,
    val enterUp: (Long) -> Unit,
    val exitUp: () -> Unit,
)

/** 退让层、进入/退出动作和下拉跟手控制器；主转场函数只负责几何与分层。 */
@Composable
private fun rememberFeedUpControl(
    state: FeedState,
    scrollStates: FeedTabScrollStates,
    tabKey: String,
    loggedIn: Boolean,
    scope: CoroutineScope,
    upFocus: Boolean,
    onProgress: (Float) -> Unit,
    active: Boolean,
): FeedUpControl {
    var entryMid by remember(state) { mutableStateOf(state.filterMid) }
    var entrySequence by remember(state) { mutableIntStateOf(0) }
    var underlayItems by remember { mutableStateOf(state.items) }
    val underlayList = scrollStates.categoryList
    LaunchedEffect(state.items, upFocus) {
        if (!upFocus) underlayItems = state.items
    }
    // 从「全部动态」进入某个 UP：提交筛选后由 pager 直接组合出目标页。
    val enterUp: (Long) -> Unit = remember(state, scope, underlayList) {
        { mid ->
            scope.launch {
                underlayItems = state.items
                entryMid = mid
                entrySequence++
                state.filterTo(mid)
            }
        }
    }
    // 所有退出入口都先清筛选，切回当前分类，并留一份退场预览。
    val exit = remember(state, tabKey, loggedIn) {
        suspend {
            state.filterMid?.let { state.seedPreview(it, state.items) }
            state.exitUpFocus(tabKey, loggedIn)
        }
    }
    val exitUp: () -> Unit = remember(scope, exit) { { scope.launch { exit() }; Unit } }
    // 配置不变时保留控制器与动画任务，避免无关重组打断手势。
    val animationsEnabled = LocalSettingsBindings.current.animationsEnabled
    val spec: AnimationSpec<Float> = remember(animationsEnabled) {
        if (animationsEnabled) TeakSearchTransitionDefaults.spec() else tween(0)
    }
    var progress by remember { mutableFloatStateOf(if (upFocus) 1f else 0f) }
    // 主壳顶部 segment 不能自己跑一条补间：这里把内容正在用的进度原样上报。
    val reportProgress by rememberUpdatedState(onProgress)
    val readProgress = remember { { progress } }
    LaunchedEffect(readProgress, active) {
        // 邻页也保持组合，但只有落定且可见的分类可以控制主壳顶栏。
        if (active) snapshotFlow { readProgress() }.collect { reportProgress(it) }
    }
    val density = LocalDensity.current
    val distancePx = with(density) { FeedUpExitPullDistance.toPx() }
    val flingPx = with(density) { FeedUpExitFlingVelocity.toPx() }
    val pull = remember(scope, spec, state, tabKey, loggedIn, distancePx, flingPx) {
        FeedUpPullController(
            scope = scope,
            progress = { progress },
            setProgress = { progress = it },
            distancePx = distancePx,
            flingVelocityPx = flingPx,
            spec = spec,
            onComplete = exit,
        )
    }
    DisposableEffect(pull) { onDispose { pull.dispose() } }
    // 筛选变化（进入/返回键/底栏返回）时补间；手指按着拖拽条时让位给跟手进度。
    LaunchedEffect(upFocus, pull) {
        if (upFocus && pull.pressed) return@LaunchedEffect
        pull.animateTo(if (upFocus) 1f else 0f)
    }
    return FeedUpControl(entryMid, entrySequence, readProgress, pull, underlayItems, underlayList, enterUp, exitUp)
}

/**
 * 动态页的两层：底层分类列表（UP 页打开时退让）＋ UP 页本身。
 *
 * 底层用 [teakSearchUnderlay] 上移 106dp、模糊、淡出；UP 页整块从卡片原位升到顶栏，
 * 和搜索一镜到底的搜索页走同一条时间线。退场时同一条进度反向播。
 */
@Composable
internal fun FeedUpLayers(
    state: FeedState,
    scrollStates: FeedTabScrollStates,
    statusTop: Dp,
    actions: FeedActions,
    media: FeedMedia,
    up: FeedUpVisual,
    loggedIn: Boolean,
    showRefresh: androidx.compose.runtime.MutableState<Boolean>,
) {
    // alpha 一律是 1 - p：进场从 1 淡到 0，退场从 0 回到 1。
    val scope = rememberCoroutineScope()
    val showUnderlay by remember(up.progress) {
        derivedStateOf { up.progress() < 0.999f }
    }
    val showExit by remember(up.progress) { derivedStateOf { up.progress() > 0.001f } }
    if (!up.upFocus || showUnderlay) {
        val underlayMedia = remember(media, up.upFocus) {
            if (up.upFocus) media.copy(autoPlay = false) else media
        }
        val underlayAlpha = remember(up.progress) { { (1f - up.progress()).coerceIn(0f, 1f) } }
        Box(
            Modifier.fillMaxSize()
                // 进场动画期间底下的列表只是残影，不要接点击（它会露出点卡片/点头像）。
                .blockTouches(up.upFocus)
                .teakSearchUnderlay(up.progress, alpha = underlayAlpha),
        ) {
            // 进度归零后仅切换数据，保留刷新容器和卡片节点，避免重新加载封面闪一帧。
            com.aritxonly.bdfun.feature.home.presentation.AppPullToRefresh(
                isRefreshing = !up.upFocus && showRefresh.value && state.refreshing,
                onRefresh = {
                    if (!up.upFocus) scope.launch {
                        showRefresh.value = true
                        try { state.refresh(loggedIn) } finally { showRefresh.value = false }
                    }
                },
                modifier = Modifier.fillMaxSize(),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(top = statusTop + FeedTopBarHeight),
            ) {
                FeedContent(state, statusTop, actions, underlayMedia, up.cardRing, up.enterUp, up.exitUp,
                    items = if (up.upFocus) up.underlayItems else state.items,
                    listState = up.underlayList,
                    showAuthors = up.tabKey != com.aritxonly.bdfun.core.domain.DynamicFeedTab.Pgc.key)
            }
        }
    }
    // 退场时（upFocus 已为假、进度还没归零）继续留着这一页把它淡出去。
    val entryMid = up.entryMid ?: state.filterMid
    if (entryMid != null && (up.upFocus || showExit)) {
        Box(
            Modifier.fillMaxSize().graphicsLayer {
                val progress = up.progress()
                alpha = progress
                translationY = (1f - progress) * up.risePx
            },
        ) {
            key(state, up.entrySequence, entryMid) {
                val sessionRing = remember { FeedAvatarRingState() }
                FeedUpPagerLayout(
                    state = state, upListState = scrollStates.upList, ring = sessionRing, statusTop = statusTop, tabKey = up.tabKey,
                    actions = actions, media = media, loggedIn = loggedIn, pull = up.pull, onExitUp = up.exitUp,
                    // 退场中这一页只负责淡出，不能再改筛选/抢手势。
                    interactive = up.upFocus, entryMid = entryMid,
                )
            }
        }
    }
}

/** 零长度的线在 Round cap 下会画出一个圆点疙瘩，短于半个描边宽就直接不画。 */
internal fun androidx.compose.ui.graphics.drawscope.DrawScope.drawSegment(
    color: androidx.compose.ui.graphics.Color, strokePx: Float,
    x1: Float, y1: Float, x2: Float, y2: Float,
) {
    val dx = x2 - x1
    val dy = y2 - y1
    val minLength = strokePx * 0.5f
    if (dx * dx + dy * dy <= minLength * minLength) return
    drawLine(
        color = color,
        start = androidx.compose.ui.geometry.Offset(x1, y1),
        end = androidx.compose.ui.geometry.Offset(x2, y2),
        strokeWidth = strokePx,
        cap = androidx.compose.ui.graphics.StrokeCap.Round,
    )
}

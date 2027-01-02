package com.aritxonly.bdfun.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.aritxonly.bdfun.MineListActivity
import com.aritxonly.bdfun.core.domain.PlaybackCollectionSource
import com.aritxonly.bdfun.core.domain.PlaybackQueueLaunchMode
import com.aritxonly.bdfun.core.domain.PlaybackQueueOrigin
import com.aritxonly.bdfun.core.domain.supportsAutoContinue
import com.aritxonly.bdfun.core.model.settings.MineLayout
import com.aritxonly.bdfun.core.model.settings.MineSection
import com.aritxonly.bdfun.core.model.user.SentRecord
import com.aritxonly.bdfun.core.model.user.UserProfile
import com.aritxonly.bdfun.feature.mine.application.MinePreviewKind
import com.aritxonly.bdfun.feature.mine.application.MinePreviewUiState
import com.aritxonly.teakui.teakContainerShape
import com.aritxonly.teakui.theme.TeakUiStyle
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.overScrollVertical
import androidx.compose.material3.Text

@Composable
internal fun MineScreen(
    request: MineScreenRequest,
    navigation: MineNavigation,
    dependencies: MineDependencies,
    listState: LazyListState,
) {
    val controller = remember(dependencies, request.profile?.mid, request.sessionRevision) {
        dependencies.createData(request.profile)
    }
    val preview = remember(controller) { dependencies.createPreview(request.profile) }
    val recent by dependencies.recent.collectAsStateWithLifecycle()
    val state by controller.state.collectAsStateWithLifecycle()
    val previews by preview.state.collectAsStateWithLifecycle()
    val layout by dependencies.layout.state.collectAsStateWithLifecycle()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(controller, preview) {
        onDispose {
            controller.close()
            preview.close()
        }
    }
    LaunchedEffect(controller) { controller.load() }
    LaunchedEffect(preview, layout.history, layout.favorites, layout.watchLater, layout.recentLikes, lifecycle) {
        if (request.profile != null) {
            lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                preview.load(layout)
                awaitCancellation()
            }
        }
    }
    LaunchedEffect(
        request.visibleInShell,
        request.profile,
        request.loggedIn,
        request.sessionRestoreFailed,
        request.sessionLoading,
    ) {
        if (request.visibleInShell && request.profile == null && request.loggedIn &&
            request.sessionRestoreFailed && !request.sessionLoading
        ) {
            navigation.onRetrySession()
        }
    }
    val scope = rememberCoroutineScope()
    MinePage(
        request = request,
        shown = state.profile ?: request.profile,
        navigation = navigation,
        dependencies = dependencies,
        layout = layout,
        previews = previews,
        recent = recent.take(3),
        retry = { kind -> scope.launch { preview.retry(kind) } },
        listState = listState,
    )
}

@Composable
private fun MinePage(
    request: MineScreenRequest,
    shown: UserProfile?,
    navigation: MineNavigation,
    dependencies: MineDependencies,
    layout: MineLayout,
    previews: MinePreviewUiState,
    recent: List<SentRecord>,
    retry: (MinePreviewKind) -> Unit,
    listState: LazyListState,
) {
    val sections = layout.visibleSections(request.showSentHistory)
    val series = remember(shown?.mid, request.sessionRevision) { MineSeriesPages() }
    val shape = TeakUiStyle.design.cardShape(teakContainerShape(22.dp))
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = maxWidth >= 600.dp
        val statusBarTop = rememberStatusBarTop()
        val mineScrolled by remember(listState) {
            derivedStateOf { listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 140 }
        }
        if (request.profile == null && request.loggedIn && (request.sessionLoading || request.sessionRestoreFailed)) {
            SessionPendingState(
                loading = request.sessionLoading,
                statusBarTop = statusBarTop,
                onRetry = navigation.onRetrySession,
            )
            return@BoxWithConstraints
        }
        // 避让放进可滚动内容，视口本身铺满窗口，才能滚入状态栏下的渐进模糊层。
        LazyColumn(
            Modifier.fillMaxSize().overScrollVertical().nestedScroll(MineTopBoundary),
            state = listState,
            overscrollEffect = null,
            contentPadding = if (wide) {
                PaddingValues(start = 22.dp, top = statusBarTop + 25.dp, end = 22.dp, bottom = 110.dp)
            } else {
                PaddingValues(bottom = 110.dp)
            },
            verticalArrangement = Arrangement.spacedBy(TeakUiStyle.design.itemSpacing(16.dp, 8.dp)),
        ) {
            if (request.profile == null) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        MineHero(null, navigation, wide, request.visibleInShell, mineScrolled)
                        if (wide) MineSettingsCard(navigation.onOpenSettings)
                    }
                }
                if (request.showSentHistory) {
                    item { MineContentInset { MineRecent(shape, emptyList(), navigation) } }
                }
            } else if (shown != null) {
                if (wide) {
                    item {
                        MineWideLoggedInContent(
                            shown = shown,
                            sections = sections,
                            navigation = navigation,
                            dependencies = dependencies,
                            previews = previews,
                            recent = recent,
                            retry = retry,
                            series = series,
                            request = request,
                            scrolled = mineScrolled,
                        )
                    }
                } else {
                    item { MineHero(shown, navigation, visibleInShell = request.visibleInShell, scrolled = mineScrolled) }
                    sections.forEach { section ->
                        item(key = section.key) {
                            MineContentInset {
                                MineSectionContent(
                                    section = section,
                                    navigation = navigation,
                                    dependencies = dependencies,
                                    previews = previews,
                                    recent = recent,
                                    retry = retry,
                                    mid = shown.mid,
                                    sessionRevision = request.sessionRevision,
                                    series = series,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MineWideLoggedInContent(
    shown: UserProfile,
    sections: List<MineSection>,
    navigation: MineNavigation,
    dependencies: MineDependencies,
    previews: MinePreviewUiState,
    recent: List<SentRecord>,
    retry: (MinePreviewKind) -> Unit,
    series: MineSeriesPages,
    request: MineScreenRequest,
    scrolled: Boolean,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(22.dp)) {
        Column(Modifier.weight(0.45f), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            MineHero(shown, navigation, wide = true, visibleInShell = request.visibleInShell, scrolled = scrolled)
            MineSettingsCard(navigation.onOpenSettings)
        }
        Column(
            Modifier.weight(0.55f).padding(top = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            sections.forEach { section ->
                key(section) {
                    MineSectionContent(
                        section = section,
                        navigation = navigation,
                        dependencies = dependencies,
                        previews = previews,
                        recent = recent,
                        retry = retry,
                        mid = shown.mid,
                        sessionRevision = request.sessionRevision,
                        series = series,
                    )
                }
            }
        }
    }
}

// 在列表消费后、外层 MIUIX 回弹前只截住顶部余量。向上拖动或惯性触底时保留全部余量。
internal object MineTopBoundary : NestedScrollConnection {
    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource) =
        Offset(0f, available.y.coerceAtLeast(0f))

    override suspend fun onPostFling(consumed: Velocity, available: Velocity) =
        Velocity(0f, available.y.coerceAtLeast(0f))
}

@Composable
private fun MineSectionContent(
    section: MineSection,
    navigation: MineNavigation,
    dependencies: MineDependencies,
    previews: MinePreviewUiState,
    recent: List<SentRecord>,
    retry: (MinePreviewKind) -> Unit,
    mid: Long,
    sessionRevision: Long,
    series: MineSeriesPages,
) {
    val kind = when (section) {
        MineSection.Shortcuts -> return MineShortcuts(navigation)
        MineSection.Subscriptions, MineSection.Following ->
            return MineSubscriptions(section, mid, sessionRevision, dependencies, navigation, series)
        MineSection.Likes -> MinePreviewKind.Likes
        MineSection.Sent -> return MineRecent(
            TeakUiStyle.design.cardShape(teakContainerShape(22.dp)),
            recent,
            navigation,
        )
        MineSection.History -> MinePreviewKind.History
        MineSection.Favorites -> MinePreviewKind.Favorites
        MineSection.WatchLater -> MinePreviewKind.WatchLater
    }
    val context = LocalContext.current
    MinePreviewCard(
        kind = kind,
        section = previews[kind],
        navigation = navigation,
        prepareQueue = { items, bvid ->
            val (origin, launchMode, label, source) = when (kind) {
                MinePreviewKind.Likes -> Quadruple(
                    PlaybackQueueOrigin.Legacy,
                    PlaybackQueueLaunchMode.Default,
                    "最近点赞",
                    PlaybackCollectionSource.Likes,
                )
                MinePreviewKind.History -> Quadruple(
                    PlaybackQueueOrigin.History,
                    PlaybackQueueLaunchMode.HistorySingleItem,
                    "历史记录",
                    PlaybackCollectionSource.History,
                )
                MinePreviewKind.Favorites -> Quadruple(
                    PlaybackQueueOrigin.Favorites,
                    PlaybackQueueLaunchMode.Default,
                    "收藏夹",
                    PlaybackCollectionSource.Favorites,
                )
                MinePreviewKind.WatchLater -> Quadruple(
                    PlaybackQueueOrigin.WatchLater,
                    PlaybackQueueLaunchMode.Default,
                    "稍后再看",
                    PlaybackCollectionSource.WatchLater,
                )
            }
            dependencies.playbackQueue.set(items, bvid, "", source.supportsAutoContinue(), label, origin, launchMode)
        },
        openLikes = {
            val initial = previews[kind].takeIf { it.loaded }?.likes
            MineListActivity.open(context, section, mid, sessionRevision, likes = initial)
        },
        retry = { retry(kind) },
    )
}

private data class Quadruple<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)

@Composable
private fun MineContentInset(content: @Composable () -> Unit) {
    val inset = TeakUiStyle.design.contentInset(14.dp)
    Box(Modifier.padding(horizontal = inset)) { content() }
}

@Composable
private fun MineShortcuts(navigation: MineNavigation) {
    Column(verticalArrangement = Arrangement.spacedBy(TeakUiStyle.design.itemSpacing(12.dp, 6.dp))) {
        Text(
            "常用功能",
            Modifier.padding(horizontal = 7.dp),
            fontSize = 12.sp,
            color = MiuixTheme.colorScheme.onBackgroundVariant,
        )
        MineQuickActions(
            TeakUiStyle.design.cardShape(teakContainerShape(22.dp)),
            navigation,
        )
    }
}

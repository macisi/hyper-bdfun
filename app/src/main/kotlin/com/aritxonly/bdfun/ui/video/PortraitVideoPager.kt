package com.aritxonly.bdfun.ui

import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.zIndex
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.aritxonly.bdfun.core.model.video.VideoItem
import com.aritxonly.bdfun.design.rememberHyperScrollFeedback
import com.aritxonly.bdfun.feature.settings.presentation.SettingsBindings
import com.aritxonly.bdfun.feature.video.application.PortraitFeedStateHolder
import com.aritxonly.bdfun.feature.video.application.VideoBrowsingSession
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

@Composable
internal fun PortraitVideoPager(
    video: VideoItem, browsing: VideoBrowsingSession, pip: Boolean, cellular: () -> Boolean,
    settings: SettingsBindings, isLoggedIn: () -> Boolean,
    directFeed: PortraitFeedStateHolder?, onExit: () -> Unit, content: @Composable () -> Unit,
) {
    // 屏蔽竖屏模式：这一整块竖屏播放器（含信息流预加载、竖屏搜索入口）都不创建，
    // 直接渲染原有横屏内容。
    if (settings.portraitModeDisabled) {
        content()
        return
    }
    val context = LocalContext.current
    val dependencies = LocalVideoPageState.current.dependencies
    val mode = rememberPortraitMode(context, settings, directFeed != null, onExit)
    val pool = remember(mode) {
        PortraitPlayerPool(maxSize = PortraitPlayerPool.MAX_POOL_SIZE) {
            dependencies.createPlayback(context, settings.decoderMode)
        }
    }
    val feed = directFeed ?: remember { PortraitFeedStateHolder(dependencies.portrait.preloader.feed) }
    val items by feed.items.collectAsStateWithLifecycle()
    var shown by remember { mutableIntStateOf(0) }
    val active = mode.active && !pip
    val pager = rememberPagerState { maxOf(1, items.size + if (active) 1 else 0) }
    var retry by remember { mutableIntStateOf(0) }
    var appendFailed by remember { mutableStateOf(false) }
    BindPortraitPagerLifecycle(mode, pool, active, video, feed, items, pager, browsing, shown) { shown = it }
    val preparationScope = rememberCoroutineScope()
    if (active) {
        PortraitPagination(feed, shown, pager.settledPage, items, settings, cellular, mode, isLoggedIn(), preparationScope, retry) {
            appendFailed = it
        }
    }
    CompositionLocalProvider(LocalPortraitMode provides mode) {
        TeakBareTheme(settings) { _, _ ->
            VerticalPager(
                state = pager,
                modifier = Modifier.fillMaxSize(),
                pageNestedScrollConnection = remember { object : androidx.compose.ui.input.nestedscroll.NestedScrollConnection {} },
                userScrollEnabled = active && mode.detailTab == null &&
                    (!mode.blocked || mode.failedVideo == items.getOrNull(shown)?.bvid && mode.failedVideo != null),
                beyondViewportPageCount = if (active) 1 else 0,
            ) { index ->
                if (active && kotlin.math.abs(index - shown) > 1) return@VerticalPager
                if (active && index == items.size) {
                    Box(Modifier.fillMaxSize().background(Color.Black).clickable { retry++ }, contentAlignment = Alignment.Center) {
                        Text(if (appendFailed) "加载失败，点击重试" else "正在加载…", color = Color.White)
                    }
                } else {
                    PortraitPage(
                        index, items.getOrNull(index), mode, pool, active,
                        index == shown, index == shown + 1, video.bvid, settings, content,
                    )
                }
            }
        }
    }
}

@Composable
private fun rememberPortraitMode(
    context: android.content.Context,
    settings: SettingsBindings,
    directEntry: Boolean,
    onExit: () -> Unit,
): PortraitMode {
    val mode = remember(context) {
        PortraitMode(settings.bottomBarRaise, search = {
            context.startActivity(android.content.Intent(context, com.aritxonly.bdfun.PortraitSearchActivity::class.java))
        }, enteredFromDetail = !directEntry).apply {
            active = directEntry
            if (active) directExit = onExit
        }
    }
    SideEffect {
        mode.showEntry = settings.showPortraitEntry && !settings.portraitModeDisabled
    }
    return mode
}

@Composable
private fun BindPortraitPagerLifecycle(
    mode: PortraitMode,
    pool: PortraitPlayerPool,
    active: Boolean,
    video: VideoItem,
    feed: PortraitFeedStateHolder,
    items: List<VideoItem>,
    pager: androidx.compose.foundation.pager.PagerState,
    browsing: VideoBrowsingSession,
    shown: Int,
    onShownChanged: (Int) -> Unit,
) {
    LaunchedEffect(mode, active) { if (!active) mode.onLeavePortrait() }
    DisposableEffect(mode, pool) {
        onDispose {
            mode.onLeavePortrait()
            pool.releaseAll()
        }
    }
    LaunchedEffect(active, mode.failedVideo, shown, items.size) {
        val failed = mode.failedVideo
        if (active && failed != null && items.getOrNull(shown)?.bvid == failed && mode.consecutiveFailures < 3) {
            val next = shown + 1
            if (next < items.size) {
                mode.consecutiveFailures++
                mode.failedVideo = null
                pager.animateScrollToPage(next)
            }
        }
    }
    // 拖动中显示邻页预览，松手落定后再交接播放器、详情、手势和媒体会话。
    val page = pager.settledPage
    val scrollFeedback = rememberHyperScrollFeedback()
    LaunchedEffect(mode.active, video.bvid) {
        if (!mode.active && items.getOrNull(shown)?.bvid != video.bvid) {
            onShownChanged(0); pager.requestScrollToPage(0); mode.detailTab = null; feed.start(video)
        }
    }
    if (active) {
        LaunchedEffect(page, items.size) {
            if (shown != page) {
                val target = items.getOrNull(page) ?: return@LaunchedEffect
                scrollFeedback.onSnapToItem(isVertical = true)
                mode.foreground?.pause(); mode.onVideoSwitched()
                mode.selected = mode.prepared[target.bvid]?.takeIf { it.playable }
                browsing.replacePortrait(target); onShownChanged(page)
            }
        }
    }
}

@Composable
private fun PortraitPagination(
    feed: PortraitFeedStateHolder, page: Int, settledPage: Int, items: List<VideoItem>,
    settings: SettingsBindings, cellular: () -> Boolean, mode: PortraitMode, loggedIn: Boolean, scope: kotlinx.coroutines.CoroutineScope,
    retry: Int, onFailure: (Boolean) -> Unit,
) {
    val nearEnd = items.size - page <= 3
    LaunchedEffect(nearEnd, retry, items.size, settledPage == items.size) {
        if (nearEnd && items.isNotEmpty()) {
            onFailure(false)
            onFailure(!feed.append())
        }
    }
    val dependencies = LocalVideoPageState.current.dependencies
    val preloader = dependencies.portrait.preloader
    val foreground by androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle.currentStateFlow.collectAsState()
    DisposableEffect(mode) {
        onDispose {
            mode.prepared.values.forEach { if (it !== mode.selected) it.close() else it.loading?.cancel() }
            mode.prepared.clear()
            mode.selected = null
        }
    }
    val window = items.slice((page - 1).coerceAtLeast(0)..minOf(page + 1, items.lastIndex))
    LaunchedEffect(window, page, foreground, mode.bufferReady, loggedIn, settings.codecPreference, settings.cdnService,
        settings.wifiQualityPreference, settings.cellularQualityPreference,
    ) {
        val ids = window.map { it.bvid }
        for (id in mode.prepared.keys.toList()) {
            if (id !in ids) {
                mode.prepared.remove(id)?.let { if (it !== mode.selected) it.close() else it.loading?.cancel() }
            }
        }
        if (foreground != androidx.lifecycle.Lifecycle.State.RESUMED || !mode.bufferReady) return@LaunchedEffect
        val limited = cellular()
        val quality = if (limited) settings.cellularQualityPreference else settings.wifiQualityPreference
        for (item in window) {
            if (item.bvid == items.getOrNull(page)?.bvid || mode.residents[item.bvid]?.frame != null) continue
            val existing = mode.prepared[item.bvid]
            if (existing != null && existing.preferredQuality == quality &&
                (existing.playable || existing.loading?.isActive == true)
            ) continue
            if (existing != null) {
                mode.prepared.remove(item.bvid)
                if (existing !== mode.selected) existing.close() else existing.loading?.cancel()
            }
            if (dependencies.downloads.findPlayable(item.bvid, item.cid) != null) continue
            val pending = PortraitPreparedVideo(item, dependencies.controllers)
            mode.prepared[item.bvid] = pending
            pending.loading = scope.launch {
                pending.prepare(quality, settings.codecPreference, settings.cdnService, loggedIn) {}
            }
        }
        val second = items.getOrNull(page + 2) ?: return@LaunchedEffect
        delay(450)
        if (mode.bufferReady) {
            preloader.warm(second.bvid, second.cid, quality, settings.codecPreference, settings.cdnService, mode::awaitBuffer)
        }
    }
}

@Composable
private fun PortraitPage(
    index: Int, item: VideoItem?, mode: PortraitMode, pool: PortraitPlayerPool,
    active: Boolean, current: Boolean, next: Boolean, bvid: String,
    settings: SettingsBindings, content: @Composable () -> Unit,
) {
    val page = LocalVideoPageState.current
    val dependencies = page.dependencies
    val ownerKey = "page:$index"
    val reclaimed = remember(index) {
        if (current) dependencies.background.reclaim(bvid) else null
    }
    val slot = remember(index, pool) {
        val pagePool = if (reclaimed == null) pool else null
        PortraitPlaybackSlot(
            directAllowed = current && mode.enteredFromDetail,
            reclaimed = reclaimed,
            preferTextureOutput = !(current && mode.enteredFromDetail),
            releasePlayer = { player -> pagePool?.releaseOwner(ownerKey) ?: player.release() },
            onTransfer = { player -> pagePool?.detachPlayer(player) },
        ) { onEvict ->
            pagePool?.acquire(ownerKey, onEvict)
                ?: error("Reclaimed PortraitPlaybackSlot should not acquire a pooled player")
        }
    }
    DisposableEffect(slot) { onDispose { slot.dispose() } }
    DisposableEffect(item?.bvid, slot) {
        if (item != null) mode.residents[item.bvid] = slot
        onDispose { if (item != null) mode.residents.remove(item.bvid, slot) }
    }
    // 进入竖屏的瞬间 feed 可能还没把当前视频放进 items；当前页仍要保留详情内容，不能先黑屏。
    val ownsPage = current && (item == null || !active || item.bvid == bvid)
    DisposableEffect(ownsPage, active, slot, ownerKey) {
        if (ownsPage) {
            mode.foreground = slot
            if (reclaimed == null) pool.markActive(ownerKey)
            if (active) slot.activate(bvid)
        }
        // 当前页从详情页直接进竖屏时保留直连输出；滑走后再换成图层输出。
        if (!active && ownsPage) slot.directAllowed = true
        if (active && !ownsPage) slot.directAllowed = false
        onDispose { if (mode.foreground === slot) mode.foreground = null }
    }
    CompositionLocalProvider(LocalPortraitSlot provides slot) {
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            if (active && item != null && (ownsPage || next || slot.frame != null) && !(ownsPage && slot.directAllowed)) {
                slot.PinnedOutput()
            }
            if (active && ownsPage && !slot.directAllowed && slot.frame == null && item != null) {
                PortraitLoadingCover(item.cover)
            }
            if (ownsPage) content()
            if (!active || item == null) return@Box
            if (!ownsPage) {
                val pending = mode.prepared[item.bvid]
                val info = pending?.session?.state?.collectAsStateWithLifecycle()?.value?.read?.playInfo
                if (next && pending != null && info != null) {
                    val foreground by androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle.currentStateFlow.collectAsState()
                    LaunchedEffect(slot, item.bvid, pending, info, foreground, mode.bufferReady) {
                        if (foreground == androidx.lifecycle.Lifecycle.State.RESUMED && mode.bufferReady) {
                            dependencies.portrait.preloader.buildPlaybackSource(
                                info, pending.preferredQuality, item.bvid, pending.cid,
                            )?.let { slot.prepare(it.copy(autoPlay = false)) }
                        }
                    }
                }

                val previews by dependencies.portrait.preloader.previews.collectAsStateWithLifecycle()
                val chrome = rememberFullscreenChromeAssembly()
                PortraitPreview(item, previews[item.bvid], chrome.appearance, chrome.slots,
                    settings.danmakuOn, hasVideoFrame = slot.frame != null)
            }
        }
    }
}

@Composable
private fun PortraitLoadingCover(cover: String) {
    if (cover.isBlank()) return
    coil3.compose.AsyncImage(
        model = rememberImageRequest(cover, size = PLAYER_COVER_CACHE_SIZE),
        contentDescription = null,
        contentScale = androidx.compose.ui.layout.ContentScale.Crop,
        modifier = Modifier.fillMaxSize(),
    )
}

private suspend fun PortraitMode.awaitBuffer() {
    snapshotFlow { bufferReady }.first { it }
}

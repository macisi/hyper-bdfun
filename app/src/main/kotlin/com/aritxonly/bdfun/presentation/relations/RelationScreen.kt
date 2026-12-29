package com.aritxonly.bdfun.ui

import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aritxonly.teakui.icons.AdaptiveTeakUIIcons.Companion.current as teakIcons
import com.aritxonly.teakui.chrome.TeakChromeDefaults
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Icon
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import com.aritxonly.bdfun.ui.*
import com.aritxonly.teakui.chrome.*
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.theme.MiuixTheme

import com.aritxonly.bdfun.feature.relations.application.*
import com.aritxonly.bdfun.feature.settings.presentation.SettingsBindings

@Composable
internal fun RelationScreen(mid: Long, fans: Boolean, currentMid: Long?, settings: SettingsBindings,
    createController: (Boolean) -> RelationFeedStateHolder, onBack: () -> Unit, onOpenSpace: (Long) -> Unit) {
    val order = rememberSaveable(mid, fans, saver = RelationOrderStateHolder.Saver) { RelationOrderStateHolder(false) }
    val controller = remember(mid, fans, order.frequent, currentMid) { createController(order.frequent) }
    var searching by rememberSaveable(mid, fans) { mutableStateOf(false) }
    var lastVisitedMid by rememberSaveable(mid, fans, currentMid) { mutableStateOf<Long?>(null) }
    val openSpace: (Long) -> Unit = { targetMid ->
        lastVisitedMid = targetMid
        onOpenSpace(targetMid)
    }
    androidx.activity.compose.BackHandler(enabled = searching) { searching = false }
    val (transition, overlayVisible) = rememberLibrarySearchTransition(searching)
    RelationPageContent(controller, order, fans, currentMid, settings, onBack, openSpace,
        consumeVisitedMid = { lastVisitedMid.also { lastVisitedMid = null } },
        onSearch = { searching = true }, searchTransition = transition,
        searchOverlay = {
            if (overlayVisible) RelationSearchPage(createController, controller, currentMid, settings, openSpace,
                onBack = { searching = false }, transition = transition)
        })
}

@Composable
private fun RelationPageContent(controller: RelationFeedStateHolder, order: RelationOrderStateHolder,
    fans: Boolean, currentMid: Long?, settings: SettingsBindings, onBack: () -> Unit, onOpenSpace: (Long) -> Unit,
    consumeVisitedMid: () -> Long?,
    onSearch: () -> Unit, searchTransition: LibrarySearchTransition,
    searchOverlay: @Composable androidx.compose.foundation.layout.BoxScope.() -> Unit) {
    val context = LocalContext.current
    val parentScope = rememberCoroutineScope()
    val scope = remember(controller, parentScope) {
        kotlinx.coroutines.CoroutineScope(parentScope.coroutineContext + kotlinx.coroutines.SupervisorJob(parentScope.coroutineContext[kotlinx.coroutines.Job]))
    }
    val state by controller.state.collectAsStateWithLifecycle()
    var refreshing by remember(controller) { mutableStateOf(false) }
    val listState = rememberLazyListState()
    val title = if (fans) "粉丝" else "关注"
    DisposableEffect(controller, scope) { onDispose { controller.close(); scope.coroutineContext[kotlinx.coroutines.Job]?.cancel() } }
    LaunchedEffect(controller) { listState.scrollToItem(0); controller.fetch(reset = true) }
    MessageResumeEffect {
        val visited = consumeVisitedMid() ?: return@MessageResumeEffect
        controller.refreshRelation(visited)
    }
    TeakActivityScaffold(
        settings = settings,
        onBack = onBack,
        options = ActivityPageOptions(
            title = title,
            underlay = PageUnderlayOptions(progress = searchTransition.progress, alpha = searchTransition.underlayAlpha,
                blur = searchTransition.blur, topBarAlpha = searchTransition.topBarAlpha),
        ),
        slots = ActivityPageSlots(topBarActions = {
            if (!fans) com.aritxonly.teakui.chrome.TeakTopGlassButton(onClick = onSearch) { LibrarySearchGlyph() }
        }, topOverlay = searchOverlay),

    ) {
        val colors = MiuixTheme.colorScheme
        val dark = colors.background.luminance() < 0.5f
        SideEffect { context.findHostActivity()?.syncSystemBarIcons(dark) }
        TrackTeakPageScroll(listState)
        RegisterScrollTop(listState, "relations")
        com.aritxonly.bdfun.feature.home.presentation.AppPullToRefresh(
            isRefreshing = refreshing,
            onRefresh = { scope.launch { refreshing = true; try { controller.fetch(reset = true) } finally { refreshing = false } } },
            modifier = Modifier.fillMaxSize(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(
                top = androidx.compose.foundation.layout.WindowInsets.statusBars.asPaddingValues().calculateTopPadding()),
        ) {
            RelationFeedList(RelationScreenRuntime(controller, state, listState, scope, title, fans, order, currentMid, onOpenSpace))
        }
    }
}
internal class RelationOrderStateHolder(initial: Boolean) {
    var frequent by mutableStateOf(initial)
    companion object {
        val Saver = androidx.compose.runtime.saveable.Saver<RelationOrderStateHolder, Boolean>(
            save = { it.frequent }, restore = { RelationOrderStateHolder(it) })
    }
}
internal class RelationScreenRuntime(val controller: RelationFeedStateHolder, val state: RelationFeedState,
    val listState: androidx.compose.foundation.lazy.LazyListState, val scope: kotlinx.coroutines.CoroutineScope,
    val title: String, val fans: Boolean, val order: RelationOrderStateHolder, val currentMid: Long?, val onOpenSpace: (Long) -> Unit)

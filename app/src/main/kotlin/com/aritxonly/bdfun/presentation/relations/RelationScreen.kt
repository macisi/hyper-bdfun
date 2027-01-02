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
import com.aritxonly.bdfun.core.model.user.FollowingGroup
import com.aritxonly.bdfun.feature.relations.application.*
import com.aritxonly.bdfun.feature.settings.presentation.SettingsBindings
import com.aritxonly.bdfun.ui.*
import com.aritxonly.teakui.TeakMenuItem
import com.aritxonly.teakui.chrome.*
import com.aritxonly.teakui.navigation.TeakMorphMenuAnchor
import com.aritxonly.teakui.navigation.TeakMorphMenuHost
import com.aritxonly.teakui.navigation.TeakMorphMenuState
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
internal fun RelationScreen(mid: Long, fans: Boolean, currentMid: Long?, settings: SettingsBindings,
    createController: (Boolean) -> RelationFeedStateHolder, onBack: () -> Unit, onOpenSpace: (Long) -> Unit) {
    val order = rememberSaveable(mid, fans, currentMid, saver = RelationOrderStateHolder.Saver) { RelationOrderStateHolder(false) }
    val selected = order.selected
    val controller = remember(mid, fans, order.frequent, currentMid, selected?.id) {
        createController(order.frequent).also { it.selectGroup(selected) }
    }
    LaunchedEffect(controller, order.refreshTick) {
        if (order.loadedTick != order.refreshTick) controller.groups()?.let {
            order.updateGroups(it)
            order.loadedTick = order.refreshTick
        }
    }
    var searching by rememberSaveable(mid, fans) { mutableStateOf(false) }
    var lastVisitedMid by rememberSaveable(mid, fans, currentMid) { mutableStateOf<Long?>(null) }
    val openSpace: (Long) -> Unit = { targetMid ->
        lastVisitedMid = targetMid
        onOpenSpace(targetMid)
    }
    androidx.activity.compose.BackHandler(enabled = searching) { searching = false }
    val (transition, overlayVisible) = rememberLibrarySearchTransition(searching)
    val scope = rememberCoroutineScope()
    CompositionLocalProvider(LocalGroupsChanged provides {
        if (controller.ownFollowing) {
            order.refreshTick++
            if (order.selected != null) scope.launch { controller.fetch(reset = true) }
        }
    }) {
        RelationPageContent(controller, order, fans, currentMid, settings, onBack, openSpace,
            consumeVisitedMid = { lastVisitedMid.also { lastVisitedMid = null } },
            onSearch = { searching = true }, searchTransition = transition,
            searchOverlay = {
                if (overlayVisible) RelationSearchPage(createController, controller, currentMid, settings, openSpace,
                    onBack = { searching = false }, transition = transition)
            })
    }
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
    var creating by remember { mutableStateOf(false) }
    val menu = remember { TeakMorphMenuState() }
    val listState = rememberLazyListState()
    LaunchedEffect(state.total, state.nextPage, controller) {
        if (order.selected == null && state.nextPage != 1) order.allCount = state.total
    }
    val editor = rememberCollectionEditor(group = true)
    val editorState by editor.selection.state.collectAsState()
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
            title = if (editorState.active) "已选择${editorState.checked.size}项" else title,
            showBackButton = !editorState.active,
            showScrollTop = !editorState.active,
            underlay = PageUnderlayOptions(progress = searchTransition.progress, alpha = searchTransition.underlayAlpha,
                blur = searchTransition.blur, topBarAlpha = searchTransition.topBarAlpha),
        ),
        disc = ActivityDiscOptions(showBackgroundDisc = !editorState.active),
        slots = relationPageSlots(
            editor = editor,
            editing = editorState.active,
            fans = fans,
            ownFollowing = controller.ownFollowing,
            menu = menu,
            order = order,
            onSearch = onSearch,
            onCreateGroup = { creating = true },
            searchOverlay = searchOverlay,
        ),
    ) {
        val colors = MiuixTheme.colorScheme
        val dark = colors.background.luminance() < 0.5f
        SideEffect { context.findHostActivity()?.syncSystemBarIcons(dark) }
        TrackTeakPageScroll(listState)
        RegisterScrollTop(listState, "relations")
        CreateFollowGroupSheet(creating, onDismiss = { creating = false }) { id, name ->
            order.updateGroups(order.groups + FollowingGroup(id, name, 0))
            order.refreshTick++
        }
        com.aritxonly.bdfun.feature.home.presentation.AppPullToRefresh(
            isRefreshing = refreshing,
            onRefresh = { order.refreshTick++; scope.launch { refreshing = true; try { controller.fetch(reset = true) } finally { refreshing = false } } },
            modifier = Modifier.fillMaxSize(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(
                top = androidx.compose.foundation.layout.WindowInsets.statusBars.asPaddingValues().calculateTopPadding()),
        ) {
            CompositionLocalProvider(LocalCollectionEditor provides editor) {
                RelationFeedList(RelationScreenRuntime(controller, state, listState, scope, title, fans, order, currentMid, onOpenSpace))
            }
        }
    }
}

private fun relationPageSlots(
    editor: CollectionEditor,
    editing: Boolean,
    fans: Boolean,
    ownFollowing: Boolean,
    menu: TeakMorphMenuState,
    order: RelationOrderStateHolder,
    onSearch: () -> Unit,
    onCreateGroup: () -> Unit,
    searchOverlay: @Composable BoxScope.() -> Unit,
): ActivityPageSlots = ActivityPageSlots(
    topBarLeading = { if (editing) CollectionEditTopButton(true, editor) },
    overlay = { CollectionDeleteDock(editor) },
    topBarActions = {
        if (editing) {
            CollectionEditTopButton(false, editor)
        } else if (!fans) {
            TeakToolGroup {
                TeakTopGlassButton(onClick = onSearch) { LibrarySearchGlyph() }
                TeakMorphMenuAnchor(menu) { open ->
                    TeakTopGlassButton(onClick = open) {
                        Icon(teakIcons.More, "关注更多", Modifier.size(TeakChromeDefaults.currentTopBarIconSize),
                            tint = teakGlassGlyphColor())
                    }
                }
            }
        }
    },
    topOverlay = searchOverlay,
    menuOverlay = {
        if (!fans) TeakMorphMenuHost(menu) { dismiss ->
            if (ownFollowing) TeakMenuItem(text = "新建分组", onClick = { dismiss(onCreateGroup) })
            TeakMenuItem(text = "最近关注", selected = !order.frequent, onClick = { dismiss { order.frequent = false } })
            TeakMenuItem(text = "最常访问", selected = order.frequent, onClick = { dismiss { order.frequent = true } })
        }
    },
)
internal class RelationOrderStateHolder(initial: Boolean) {
    var frequent by mutableStateOf(initial)
    var loadedTick = -1
    var refreshTick by mutableIntStateOf(0)
    var allCount by mutableStateOf<Int?>(null)
    var groups by mutableStateOf(emptyList<FollowingGroup>())
        private set
    var selected by mutableStateOf<FollowingGroup?>(null)
    fun updateGroups(values: List<FollowingGroup>) {
        groups = values
        selected = values.firstOrNull { it.id == selected?.id }
    }
    companion object {
        val Saver = androidx.compose.runtime.saveable.Saver<RelationOrderStateHolder, Boolean>(
            save = { it.frequent }, restore = { RelationOrderStateHolder(it) })
    }
}
internal class RelationScreenRuntime(val controller: RelationFeedStateHolder, val state: RelationFeedState,
    val listState: androidx.compose.foundation.lazy.LazyListState, val scope: kotlinx.coroutines.CoroutineScope,
    val title: String, val fans: Boolean, val order: RelationOrderStateHolder, val currentMid: Long?, val onOpenSpace: (Long) -> Unit)

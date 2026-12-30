package com.aritxonly.bdfun.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.aritxonly.bdfun.feature.relations.application.RelationFeedStateHolder
import com.aritxonly.bdfun.feature.settings.presentation.SettingsBindings
import com.aritxonly.bdfun.input.dismissImeOnScroll
import com.aritxonly.teakui.chrome.*
import com.aritxonly.teakui.interaction.blockTouches
import com.aritxonly.teakui.material.LocalTeakBackdrop
import com.aritxonly.teakui.search.teakSearchForeground
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
internal fun RelationSearchPage(createController: (Boolean) -> RelationFeedStateHolder, baseController: RelationFeedStateHolder, currentMid: Long?,
    settings: SettingsBindings, onOpenSpace: (Long) -> Unit, onBack: () -> Unit, transition: LibrarySearchTransition) {
    var draft by rememberSaveable { mutableStateOf("") }
    val query = draft.trim()
    var activeQuery by rememberSaveable { mutableStateOf<String?>(null) }
    LaunchedEffect(query, activeQuery) {
        if (query.isNotEmpty() && activeQuery != query) {
            delay(200)
            activeQuery = query
        }
    }
    var history by remember { mutableStateOf(settings.searchHistory("relations")) }
    fun submit(value: String) {
        val word = value.trim()
        if (word.isEmpty()) return
        draft = word
        settings.addSearchHistory("relations", word)
        history = settings.searchHistory("relations")
        activeQuery = word
    }
    val colors = MiuixTheme.colorScheme
    val scroll = rememberTeakPageScrollState()
    val backdrop = rememberLayerBackdrop(onDrawUnderlay = { drawRect(colors.background) })
    Box(Modifier.fillMaxSize().graphicsLayer { alpha = transition.windowAlpha.coerceIn(0f, 1f) }) {
        Box(Modifier.matchParentSize().background(colors.background.copy(alpha = transition.maskAlpha.coerceIn(0f, 1f))))
        Box(Modifier.matchParentSize().blockTouches(true))
        TeakRootLayerPage(backdrop = backdrop, modifier = Modifier.fillMaxSize()
            .teakSearchForeground({ transition.progress }, { transition.contentAlpha })) {
            CompositionLocalProvider(LocalTeakBackdrop provides backdrop, LocalTeakPageScrollState provides scroll) {
                TeakPageSourceBox(Modifier.fillMaxSize().teakPageCapture().layerBackdrop(backdrop)) {
                    if (query.isEmpty()) SearchLanding(history, emptyList(), emptyList(), draft, emptyList(),
                        onPickKeyword = { submit(it) }, onClearHistory = {
                            settings.clearSearchHistory("relations"); history = emptyList()
                        }, style = SearchLandingStyle(topContentPadding = HomeTopBarHeight, flatHistory = true, roomyHistory = true))
                    else if (activeQuery != query) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            MiuixLoadingRow(verticalPadding = 0.dp, label = null)
                        }
                    } else key(query) {
                        RelationSearchResults(query, createController, baseController, currentMid, onOpenSpace)
                    }
                }
                FloatingStatusBarChrome(scrollProgress = scroll.materialProgress, modifier = Modifier.align(Alignment.TopCenter)) {
                    HomeTopBar(content = HomeTopBarContent(profile = null),
                        search = HomeTopBarSearch(active = true, query = draft, placeholder = "搜索关注"),
                        actions = HomeTopBarActions(onSearch = {}, onOpenMessages = {}, onOpenProfile = {},
                            onQueryChange = {
                                draft = it
                                if (it.trim() != activeQuery) activeQuery = null
                            }, onSubmitSearch = { submit(draft) },
                            onCancelSearch = onBack, onClearQuery = { draft = ""; activeQuery = null }))
                }
            }
        }
    }
}

@Composable
private fun RelationSearchResults(keyword: String, createController: (Boolean) -> RelationFeedStateHolder,
    baseController: RelationFeedStateHolder, currentMid: Long?, onOpenSpace: (Long) -> Unit) {
    val controller = remember(keyword) { createController(false).also { it.setSearchKeyword(keyword) } }
    val state by controller.state.collectAsState()
    val list = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var visitedMid by rememberSaveable(keyword) { mutableStateOf<Long?>(null) }
    DisposableEffect(controller) { onDispose { controller.close() } }
    LaunchedEffect(controller) { list.scrollToItem(0); controller.fetch(reset = true) }
    MessageResumeEffect {
        val mid = visitedMid ?: return@MessageResumeEffect
        visitedMid = null
        controller.refreshRelation(mid)
        controller.items.firstOrNull { it.mid == mid }?.attribute?.let {
            baseController.updateRelation(mid, it)
        }
    }
    TrackTeakPageScroll(list)
    LazyColumn(state = list, modifier = Modifier.fillMaxSize().dismissImeOnScroll(), contentPadding = PaddingValues(
        start = 16.dp, end = 16.dp,
        top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + HomeTopBarHeight + 6.dp,
        bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 24.dp)) {
        itemsIndexed(state.items, key = { _, user -> user.mid }, contentType = { _, _ -> "relation_user" }) { index, user ->
            if (user.attribute == null && user.mid != currentMid) LaunchedEffect(controller, user.mid, state.loading) {
                if (!state.loading) controller.resolveMissingRelation(user.mid)
            }
            Column {
                RelationUserRow(user, user.mid in state.busyUsers, user.mid != currentMid,
                    onOpen = { visitedMid = user.mid; onOpenSpace(user.mid) },
                    onFollow = { scope.launch {
                        controller.changeFollow(user)?.let(context::showToast)
                        controller.items.firstOrNull { it.mid == user.mid }?.attribute?.let {
                            baseController.updateRelation(user.mid, it)
                        }
                    } })
                if (index < state.items.lastIndex) TeakListDivider(Modifier.fillMaxWidth())
            }
        }
        item("footer", contentType = "relation_footer") { RelationFooter(controller, state, false, scope, searching = true) }
    }
}

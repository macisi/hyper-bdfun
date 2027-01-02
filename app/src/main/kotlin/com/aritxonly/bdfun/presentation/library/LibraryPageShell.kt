package com.aritxonly.bdfun.ui

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.updateTransition
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aritxonly.bdfun.AppGraph
import com.aritxonly.bdfun.LibraryScreenRoute
import com.aritxonly.bdfun.feature.library.application.FavoriteViewTab
import com.aritxonly.bdfun.feature.library.application.LibraryBackOutcome
import com.aritxonly.bdfun.feature.library.application.LibrarySession
import com.aritxonly.bdfun.feature.library.application.LibrarySessionEffect
import com.aritxonly.bdfun.feature.library.application.LibraryTopBarMode
import com.aritxonly.bdfun.feature.library.application.batchAction
import com.aritxonly.bdfun.feature.settings.presentation.SettingsBindings
import com.aritxonly.bdfun.navigateToLiveRoom
import com.aritxonly.bdfun.navigateToVideo
import com.aritxonly.bdfun.openInAppWebPage
import com.aritxonly.bdfun.widget.WidgetSnapshotSync
import com.aritxonly.teakui.navigation.TeakMorphMenuHost
import com.aritxonly.teakui.navigation.TeakMorphMenuState
import com.aritxonly.teakui.search.TeakSearchTransitionDefaults
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel

/** 媒体库搜索「一镜到底」的一条时间线，含义与首页底部搜索一致。 */
@Immutable
internal data class LibrarySearchTransition(
    val progress: Float,
    val underlayAlpha: Float,
    val blur: Float,
    val topBarAlpha: Float,
    val contentAlpha: Float,
    val maskAlpha: Float,
    val windowAlpha: Float,
)

/**
 * 收藏 / 历史 / 稍后再看共用的页面外壳：直接持有屏幕级 [LibrarySession]，
 * 统一托管顶栏投影、批量操作栏、形变菜单、搜索层与系统返回键优先级。
 */
@Composable
internal fun LibraryPageShell(
    context: Context,
    settings: SettingsBindings,
    title: String,
    fixedMode: Int,
    onBack: () -> Unit,
) {
    val menuState = remember { TeakMorphMenuState() }
    val session = rememberBoundLibrarySession(context, fixedMode)
    val state by session.state.collectAsStateWithLifecycle()
    val folderEditor = rememberCollectionEditor(group = false)
    val folderEditorState by folderEditor.selection.state.collectAsState()
    val editingFolders = folderEditorState.active && state.topBar.mode == LibraryTopBarMode.FoldersOverview
    LaunchedEffect(state.topBar.mode) {
        if (state.topBar.mode != LibraryTopBarMode.FoldersOverview) folderEditor.close()
    }
    val (search, overlayVisible) = rememberLibrarySearchTransition(state.interaction.searching)
    val handleBack = {
        if (editingFolders) {
            folderEditor.close()
        } else if (menuState.isOpen) {
            menuState.close()
        } else if (session.onBack(false) == LibraryBackOutcome.ExitPage) {
            onBack()
        }
    }
    val handlesBackInternally = editingFolders ||
        menuState.isOpen ||
        state.favoritesView.confirmDeleteFolderId != null ||
        state.favoritesView.editorTarget != null ||
        state.interaction.transferMode != null ||
        state.interaction.searching ||
        state.interaction.batchMode ||
        (state.mode == 0 && (state.collected.detail.activeItem != null || state.favoritesView.detailFolderId != null))
    BackHandler(enabled = handlesBackInternally, onBack = handleBack)
    TeakActivityScaffold(
        settings = settings,
        onBack = handleBack,
        options = ActivityPageOptions(
            title = if (editingFolders) "已选择${folderEditorState.checked.size}项"
            else state.topBar.titleOverride ?: title,
            showBackButton = !editingFolders,
            showScrollTop = !editingFolders,
            limitContentWidth = false,
            underlay = PageUnderlayOptions(
                progress = search.progress,
                alpha = search.underlayAlpha,
                blur = search.blur,
                topBarAlpha = search.topBarAlpha,
            ),
        ),
        disc = ActivityDiscOptions(showBackgroundDisc = !overlayVisible && !editingFolders),
        slots = libraryPageSlots(
            title = title,
            menuState = menuState,
            session = session,
            state = state,
            search = search,
            overlayVisible = overlayVisible,
            folderEditor = folderEditor,
            editingFolders = editingFolders,
        ),
    ) {
        CompositionLocalProvider(LocalCollectionEditor provides folderEditor) {
            LibraryScreenRoute(
                context = context,
                session = session,
                state = state,
                loggedIn = AppGraph.session.value != null,
                fixedMode = fixedMode,
                title = title,
            )
        }
    }
}

private fun libraryPageSlots(
    title: String,
    menuState: TeakMorphMenuState,
    session: LibrarySession,
    state: com.aritxonly.bdfun.feature.library.application.LibrarySessionState,
    search: LibrarySearchTransition,
    overlayVisible: Boolean,
    folderEditor: CollectionEditor,
    editingFolders: Boolean,
): ActivityPageSlots = ActivityPageSlots(
    topBarLeading = {
        if (editingFolders) CollectionEditTopButton(cancel = true, editor = folderEditor)
    },
    topBarActions = {
        if (editingFolders) {
            CollectionEditTopButton(cancel = false, editor = folderEditor)
        } else {
            LibraryTopActions(
                menuState = menuState,
                mode = state.topBar.mode,
                onSearch = session::toggleSearch,
                onCreateFolder = session::openCreateFolder,
            )
        }
    },
    overlay = {
        CollectionDeleteDock(folderEditor)
        LibraryBatchOverlay(
            visible = !editingFolders && state.interaction.batchMode,
            selectedCount = state.interaction.selected.size,
            canTransfer = state.mode == 0,
            onAction = session::batchAction,
        )
    },
    topOverlay = {
        if (overlayVisible) {
            LibrarySearchOverlay(
                session = session,
                state = state,
                title = state.topBar.titleOverride ?: title,
                windowAlpha = search.windowAlpha,
                maskAlpha = search.maskAlpha,
                contentAlpha = search.contentAlpha,
                rise = search.progress,
            )
        }
    },
    menuOverlay = {
        TeakMorphMenuHost(menuState) { dismiss ->
            LibraryMorphMenuContent(
                mode = state.mode,
                dismiss = dismiss,
                showFolderManage = state.topBar.mode == LibraryTopBarMode.FolderDetail,
                canDeleteFolder = state.topBar.detailCanDelete,
                onEditFolder = { state.detailFolder?.let(session::openEditFolder) },
                onDeleteFolder = {
                    state.detailFolder?.takeIf { !it.isDefault }?.let { session.requestDeleteFolder(it.id) }
                },
                onScrollTop = session::requestScrollTop,
                onToggleBatch = session::toggleBatch,
            )
        }
    },
)

@Composable
private fun rememberBoundLibrarySession(context: Context, fixedMode: Int?): LibrarySession {
    val owner = AppGraph.session.value?.mid
    val loggedIn = owner != null
    val sessionRevision = AppGraph.session.identity.revision
    val dependencies = AppGraph.libraryDependencies
    var savedTabName by rememberSaveable(owner, sessionRevision, fixedMode) {
        mutableStateOf(FavoriteViewTab.Videos.name)
    }
    var savedDetailFolderId by rememberSaveable(owner, sessionRevision, fixedMode) {
        mutableLongStateOf(-1L)
    }
    val parentScope = rememberCoroutineScope()
    val sessionScope = remember(dependencies, owner, loggedIn, sessionRevision, fixedMode) {
        CoroutineScope(parentScope.coroutineContext + SupervisorJob(parentScope.coroutineContext[Job]))
    }
    val session = remember(dependencies, owner, loggedIn, sessionRevision, fixedMode) {
        val restoredTab = runCatching { FavoriteViewTab.valueOf(savedTabName) }
            .getOrDefault(FavoriteViewTab.Videos)
        val restoredDetail = savedDetailFolderId.takeIf { it >= 0L }
        dependencies.createSession(sessionScope, fixedMode) { mode ->
            libraryAutoContinue(context, mode)
        }.also {
            it.restoreView(restoredTab, restoredDetail)
        }
    }
    val state by session.state.collectAsStateWithLifecycle()
    LaunchedEffect(state.favoritesView.tab, state.favoritesView.detailFolderId) {
        savedTabName = state.favoritesView.tab.name
        savedDetailFolderId = state.favoritesView.detailFolderId ?: -1L
    }
    DisposableEffect(session, sessionScope) {
        onDispose {
            session.close()
            sessionScope.cancel()
        }
    }
    LaunchedEffect(session, loggedIn, fixedMode) {
        session.start(loggedIn, fixedMode)
    }
    LaunchedEffect(session, context) {
        session.effects.collect { effect ->
            when (effect) {
                is LibrarySessionEffect.ShowToast -> context.showToast(effect.message)
                is LibrarySessionEffect.OpenVideo -> navigateToVideo(context, effect.video)
                is LibrarySessionEffect.OpenLiveRoom -> navigateToLiveRoom(context, effect.roomId)
                is LibrarySessionEffect.OpenExternalWeb -> openInAppWebPage(context, effect.url)
                is LibrarySessionEffect.WatchLaterLoaded ->
                    WidgetSnapshotSync.onWatchLaterLoaded(context, effect.items)
                is LibrarySessionEffect.HistoryLoaded ->
                    WidgetSnapshotSync.onHistoryLoaded(context, effect.items)
            }
        }
    }
    return session
}

/**
 * 搜索展开的一条时间线。这里刻意不把 [LibrarySearchTransition] 放进 StateHolder：
 * 动画全部由 `searching` 这一个开关驱动，Activity 重组时直接读到最新帧。
 *
 * 返回值第二项是搜索层是否还需要留在组合里（含退场动画），
 * 关闭动画播完才卸载，避免透明层继续吞掉页面滑动。
 */
@Composable
internal fun rememberLibrarySearchTransition(searching: Boolean): Pair<LibrarySearchTransition, Boolean> {
    val transition = updateTransition(searching, label = "library-search")
    val progress by transition.animateFloat(
        transitionSpec = { TeakSearchTransitionDefaults.spec() },
        label = "library-search-progress",
    ) { if (it) 1f else 0f }
    val underlayAlpha by transition.animateFloat(
        transitionSpec = { tween(TeakSearchTransitionDefaults.UnderlayAlphaMs, easing = LinearEasing) },
        label = "library-search-underlay-alpha",
    ) { if (it) 0f else 1f }
    val blur by transition.animateFloat(
        transitionSpec = { tween(TeakSearchTransitionDefaults.UnderlayBlurMs, easing = LinearEasing) },
        label = "library-search-blur",
    ) { if (it) 1f else 0f }
    val topBarAlpha by transition.animateFloat(
        transitionSpec = {
            if (targetState) tween(90, easing = LinearEasing)
            else tween(TeakSearchTransitionDefaults.UnderlayAlphaMs, easing = LinearEasing)
        },
        label = "library-search-topbar-alpha",
    ) { if (it) 0f else 1f }
    val contentAlpha by transition.animateFloat(
        transitionSpec = { TeakSearchTransitionDefaults.contentFadeSpec(targetState) },
        label = "library-search-content-alpha",
    ) { if (it) 1f else 0f }
    val windowAlpha by transition.animateFloat(
        transitionSpec = {
            if (targetState) TeakSearchTransitionDefaults.windowInSpec()
            else TeakSearchTransitionDefaults.windowOutSpec()
        },
        label = "library-search-window-alpha",
    ) { if (it) 1f else 0f }
    val maskAlpha by transition.animateFloat(
        transitionSpec = {
            tween(
                TeakSearchTransitionDefaults.ChromeFadeMs,
                delayMillis = TeakSearchTransitionDefaults.ChromeFadeDelayMs,
                easing = LinearEasing,
            )
        },
        label = "library-search-mask-alpha",
    ) { if (it) 1f else 0f }
    return LibrarySearchTransition(
        progress = progress,
        underlayAlpha = underlayAlpha,
        blur = blur,
        topBarAlpha = topBarAlpha,
        contentAlpha = contentAlpha,
        maskAlpha = maskAlpha,
        windowAlpha = windowAlpha,
    ) to (searching || progress > 0.001f)
}

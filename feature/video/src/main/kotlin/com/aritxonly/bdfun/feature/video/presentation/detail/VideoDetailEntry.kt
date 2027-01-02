package com.aritxonly.bdfun.ui

import androidx.compose.foundation.pager.PagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.unit.dp
import com.aritxonly.bdfun.feature.video.application.VideoDetailSession
import com.aritxonly.bdfun.feature.video.application.VideoDetailSessionEffect
import com.aritxonly.bdfun.feature.video.application.VideoDetailSessionState

@Composable
fun VideoDetailEntry(
    isLoggedIn: () -> Boolean,
    request: VideoScreenRequest,
    presentation: VideoScreenPresentation,
    events: VideoScreenEvents,
    pager: PagerState,
    ports: VideoDetailScreenPorts,
) {
    val holders = rememberVideoScreenStateHolders(isLoggedIn, request, ports)
    val session = holders.session
    val sessionState by session.state.collectAsState()
    BindVideoDetailSessionLifecycle(request, holders, session, sessionState, events, ports)
    VideoDetailSessionHost(request, presentation, events, pager, ports, holders, sessionState)
}

@Composable
private fun BindVideoDetailSessionLifecycle(
    request: VideoScreenRequest,
    holders: VideoScreenStateHolders,
    session: VideoDetailSession,
    sessionState: VideoDetailSessionState,
    events: VideoScreenEvents,
    ports: VideoDetailScreenPorts,
) {
    val localCollection = ports.localCollectionFor(request.video.bvid)
    val latestEvents by rememberUpdatedState(events)
    val latestPorts by rememberUpdatedState(ports)
    DisposableEffect(session) {
        onDispose { session.close() }
    }
    LaunchedEffect(session, request.video.bvid, localCollection.first, localCollection.second) {
        session.setLocalCollection(localCollection.first, localCollection.second)
    }
    LaunchedEffect(session, request.video.bvid, request.epId, request.seasonId) {
        session.start(portraitActive = false)
    }
    val portraitMode = LocalPortraitMode.current
    LaunchedEffect(session, request.video.bvid, sessionState.portraitLoadFailed, portraitMode) {
        if (portraitMode?.active == true && sessionState.portraitLoadFailed) {
            portraitMode.failedVideo = request.video.bvid
        }
    }
    LaunchedEffect(holders.ui, sessionState.metaReady) { holders.ui.metaReady.value = sessionState.metaReady }
    LaunchedEffect(holders.ui, sessionState.failedSwitchPage) {
        holders.ui.statsBridge.failedSwitchPage.value = sessionState.failedSwitchPage
    }
    LaunchedEffect(sessionState.selection.bvid) { latestPorts.publishBvid(sessionState.selection.bvid) }
    val commentCount = sessionState.read.detail?.reply ?: 0L
    LaunchedEffect(commentCount) { latestEvents.onCommentCount(commentCount) }
    LaunchedEffect(holders.description, sessionState.read.detail?.bvid) {
        if (sessionState.read.detail != null) holders.description.reset()
    }
    LaunchedEffect(session) {
        session.effects.collect { effect ->
            val actionHost = latestPorts.actionHost
            when (effect) {
                is VideoDetailSessionEffect.ShowToast -> actionHost.showToast(effect.message)
                VideoDetailSessionEffect.OpenCoinSheet -> holders.ui.coinSheet.value = true
                VideoDetailSessionEffect.OpenFavSheet -> holders.ui.favSheet.value = true
                VideoDetailSessionEffect.CloseFavSheet -> holders.ui.favSheet.value = false
                VideoDetailSessionEffect.ResetPlaybackProgress -> actionHost.progressMs = 0L
                is VideoDetailSessionEffect.Share -> actionHost.share(effect.text, effect.aid, effect.epId)
            }
        }
    }
}

@Composable
private fun VideoDetailSessionHost(
    request: VideoScreenRequest,
    presentation: VideoScreenPresentation,
    events: VideoScreenEvents,
    pager: PagerState,
    ports: VideoDetailScreenPorts,
    holders: VideoScreenStateHolders,
    sessionState: VideoDetailSessionState,
) {
    val playing by holders.ui.playing
    val videoAspectRatio = resolveVideoAspectRatio(sessionState.quality, sessionState.read.detail, request.video)
    val hasExternalChapterStrip = !presentation.paneLayout.isSplit && !presentation.paneLayout.isTheaterWindow &&
        presentation.chapterProgressAlwaysVisible &&
        sessionState.metadata.chapterCid == sessionState.selection.cid &&
        sessionState.metadata.chapters.isNotEmpty()
    val inlineLayout = rememberVideoInlineLayout(
        sessionState.selection.bvid,
        playing,
        pager.currentPage,
        presentation.paneLayout,
        presentation.immersiveStatusBar,
        presentation.statusBarTop,
        ports.collapse,
        videoAspectRatio,
        extraBottomHeight = if (hasExternalChapterStrip) 26.dp else 0.dp,
    )
    val scope = rememberCoroutineScope()
    val actions = rememberVideoDetailActions(request, holders, events.onBack, ports.actionHost)
    val content = VideoScreenContent(
        request.video,
        sessionState.read,
        sessionState.selection,
        sessionState.interaction,
        sessionState.metadata,
        sessionState.quality,
        sessionState.loggedIn,
    )
    val portraitVideo = isPortraitAspectRatio(videoAspectRatio) || presentation.observedPortraitVideo
    BindVideoDetailEffects(request, content, holders, pager, ports.effects, portraitVideo)
    ports.slots.layout(
        VideoDetailLayoutContent(
            request,
            presentation,
            events,
            pager,
            inlineLayout,
            holders,
            content,
            actions,
            scope,
        ),
    )
    ports.slots.sheets(VideoDetailSheetInput(holders.ui, content, holders.session, actions, events.onBrowseRelated))
}

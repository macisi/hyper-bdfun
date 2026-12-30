package com.aritxonly.bdfun.ui

import android.app.Activity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.aritxonly.bdfun.core.application.EffectiveMediaQueue
import com.aritxonly.bdfun.core.application.ForegroundPlaybackAttachment
import com.aritxonly.bdfun.core.application.PlaybackController
import com.aritxonly.bdfun.core.application.PlaybackQueueState
import com.aritxonly.bdfun.core.domain.ListenListSelection
import com.aritxonly.bdfun.core.domain.playbackIntentIsPlaying
import com.aritxonly.bdfun.feature.video.presentation.VideoPlaybackPlatform
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

private class ProjectedQueueHolder {
    var current: EffectiveMediaQueue = EffectiveMediaQueue(emptyList(), 0, isCrossVideoQueue = false)
}

@Composable
fun BindPlayerMediaBridge(
    playback: VideoPlaybackPlatform,
    media: VideoMediaInput,
    presentation: VideoPlayerPresentation,
    actions: VideoPlayerActions,
    ui: VideoPlayerUiStateHolder,
    background: ForegroundPlaybackAttachment,
    boostDefaultSpeed: () -> Float,
    queue: StateFlow<PlaybackQueueState> = MutableStateFlow(PlaybackQueueState()),
    listen: PlayerListenPorts = PlayerListenPorts(),
) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val title = media.title
    val author = media.author
    val cover = media.cover
    val fullscreenInfo = presentation.fullscreenInfo
    val queueState by queue.collectAsState()
    val explicitSelection by listen.queue.scope.selection.collectAsState()
    val projectedHolder = remember { ProjectedQueueHolder() }
    var mediaSession by ui.mediaSession
    val sessionMode = ui.toSessionModeState(media.bvid, fullscreenInfo.currentCid)
    SideEffect {
        if (lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
            listen.continuation.syncForegroundMode(sessionMode, playback)
        }
    }
    val latestSelectQueue by rememberUpdatedState<(Int) -> Unit> { index ->
        listen.continuation.syncForegroundMode(ui.toSessionModeState(media.bvid, fullscreenInfo.currentCid), playback)
        val nav = foregroundTrackNavigator(
            actions.transport.onPageSelected, actions.navigation.onRelatedClick, actions.transport.onReloadDetail,
        )
        listen.continuation.selectForegroundQueueIndex(
            index, fullscreenInfo.toListenCurrentMedia(media.bvid), fullscreenInfo.pages, nav, projectedHolder.current,
        )
    }
    val latestStepTrack = rememberStepTrack(playback, ui, fullscreenInfo, media.bvid, actions, listen)
    val shareUrl = remember(media.bvid) {
        media.bvid.takeIf { it.isNotBlank() }?.let { "https://www.bilibili.com/video/$it" }.orEmpty()
    }
    DisposableEffect(playback, context) {
        val session = playback.createMediaSession(
            context, title, author, cover, shareUrl,
            onQueueSelected = { index -> latestSelectQueue(index) },
            onNext = { latestStepTrack(1) },
            onPrevious = { latestStepTrack(-1) },
        )
        mediaSession = session
        onDispose {
            session.release()
            if (mediaSession === session) mediaSession = null
        }
    }

    SideEffect { mediaSession?.updateMedia(title, author, cover, shareUrl) }

    LaunchedEffect(
        fullscreenInfo.pages, fullscreenInfo.collectionMeta, fullscreenInfo.currentCid,
        queueState, media.bvid, sessionMode, explicitSelection, mediaSession,
    ) {
        if (!lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED) ||
            !listen.continuation.syncForegroundMode(sessionMode, playback)
        ) {
            return@LaunchedEffect
        }
        val effective = listen.continuation.projectMediaQueue(
            media = fullscreenInfo.toListenCurrentMedia(media.bvid),
            pages = fullscreenInfo.pages,
        )
        projectedHolder.current = effective
        if (effective.entries.isNotEmpty()) {
            mediaSession?.updateQueue(effective.entries, effective.currentIndex)
        }
    }

    BindPlayerBackgroundBridge(
        playback = playback,
        media = media,
        presentation = presentation,
        actions = actions,
        ui = ui,
        background = background,
        boostDefaultSpeed = boostDefaultSpeed,
        projectedHolder = projectedHolder,
        listen = listen,
    )
}

@Composable
private fun BindPlayerBackgroundBridge(
    playback: PlaybackController,
    media: VideoMediaInput,
    presentation: VideoPlayerPresentation,
    actions: VideoPlayerActions,
    ui: VideoPlayerUiStateHolder,
    background: ForegroundPlaybackAttachment,
    boostDefaultSpeed: () -> Float,
    projectedHolder: ProjectedQueueHolder,
    listen: PlayerListenPorts,
) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val host = remember(context) { foregroundHost(context) }
    val bgToken = remember(host) { com.aritxonly.bdfun.core.application.ForegroundPlaybackOwner(host) }
    val bgFullscreen by rememberUpdatedState(presentation.fullscreen)
    val latestBvid by rememberUpdatedState(media.bvid)
    val latestCid by rememberUpdatedState(presentation.fullscreenInfo.currentCid)
    LaunchedEffect(bgToken, presentation.fullscreen) { background.updateFullscreen(bgToken, presentation.fullscreen) }
    val controls = rememberForegroundBridgeControls(
        playback = playback,
        media = media,
        presentation = presentation,
        actions = actions,
        ui = ui,
        projectedHolder = projectedHolder,
        listen = listen,
        boostDefaultSpeed = boostDefaultSpeed,
        host = host,
    )
    val latestControls by rememberUpdatedState(controls)
    LaunchedEffect(bgToken, playback, controls, lifecycle) {
        if (lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
            background.attach(bgToken, playback, controls)
            background.updateFullscreen(bgToken, bgFullscreen)
            listen.continuation.syncForegroundMode(ui.toSessionModeState(latestBvid, latestCid), playback)
        }
    }
    DisposableEffect(bgToken, playback, lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                background.attach(bgToken, playback, latestControls)
                background.updateFullscreen(bgToken, bgFullscreen)
                listen.continuation.syncForegroundMode(ui.toSessionModeState(latestBvid, latestCid), playback)
            }
        }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            background.updateFullscreen(bgToken, false)
            background.detach(bgToken)
        }
    }
}

@Composable
private fun rememberForegroundBridgeControls(
    playback: PlaybackController,
    media: VideoMediaInput,
    presentation: VideoPlayerPresentation,
    actions: VideoPlayerActions,
    ui: VideoPlayerUiStateHolder,
    projectedHolder: ProjectedQueueHolder,
    listen: PlayerListenPorts,
    boostDefaultSpeed: () -> Float,
    host: android.content.Context,
): ForegroundPlaybackAttachment.Actions {
    val bgInfo by rememberUpdatedState(presentation.fullscreenInfo)
    val bgBvid by rememberUpdatedState(media.bvid)
    val bgSpeed by rememberUpdatedState(ui.speed.floatValue)
    val latestBoostDefaultSpeed by rememberUpdatedState(boostDefaultSpeed)
    return remember(playback, host, actions, ui, listen, projectedHolder) {
        object : ForegroundPlaybackAttachment.Actions {
            override fun next() = stepTrack(1)
            override fun previous() = stepTrack(-1)

            private fun stepTrack(delta: Int) {
                listen.continuation.syncForegroundMode(ui.toSessionModeState(bgBvid, bgInfo.currentCid), playback)
                listen.continuation.stepForeground(
                    delta = delta,
                    media = bgInfo.toListenCurrentMedia(bgBvid),
                    navigator = foregroundTrackNavigator(
                        onPageSelected = actions.transport.onPageSelected,
                        onOpenVideo = actions.navigation.onRelatedClick,
                        onReloadDetail = actions.transport.onReloadDetail,
                    ),
                )
            }

            override fun selectQueueItem(index: Int) {
                listen.continuation.syncForegroundMode(ui.toSessionModeState(bgBvid, bgInfo.currentCid), playback)
                listen.continuation.selectForegroundQueueIndex(
                    index = index,
                    media = bgInfo.toListenCurrentMedia(bgBvid),
                    pages = bgInfo.pages,
                    navigator = foregroundTrackNavigator(
                        onPageSelected = actions.transport.onPageSelected,
                        onOpenVideo = actions.navigation.onRelatedClick,
                        onReloadDetail = actions.transport.onReloadDetail,
                    ),
                    projected = projectedHolder.current,
                )
            }

            override fun togglePlayPause() {
                val tick = playback.refresh()
                if (playbackIntentIsPlaying(tick.ended, tick.playWhenReady)) playback.pause() else playback.play()
            }

            override fun boostStart() {
                if (!playback.refresh().playing) return
                ui.boostSpeed.floatValue = latestBoostDefaultSpeed()
                playback.setSpeed(ui.boostSpeed.floatValue)
                ui.boosting.value = true
            }

            override fun boostEnd() {
                if (!ui.boosting.value) return
                playback.setSpeed(bgSpeed)
                ui.boosting.value = false
            }

            override fun seekTo(ms: Long) { playback.seekTo(ms) }

            override fun exit() {
                playback.pause()
                (host as? Activity)?.finish()
            }
        }
    }
}

@Composable
private fun rememberStepTrack(
    playback: PlaybackController,
    ui: VideoPlayerUiStateHolder,
    fullscreenInfo: FullscreenPlayerInfo,
    bvid: String,
    actions: VideoPlayerActions,
    listen: PlayerListenPorts,
): (Int) -> Unit {
    val latestInfo by rememberUpdatedState(fullscreenInfo)
    val latestBvid by rememberUpdatedState(bvid)
    return remember(playback, ui, actions, listen) {
        { delta ->
            listen.continuation.syncForegroundMode(ui.toSessionModeState(latestBvid, latestInfo.currentCid), playback)
            listen.continuation.stepForeground(
                delta = delta,
                media = latestInfo.toListenCurrentMedia(latestBvid),
                navigator = foregroundTrackNavigator(
                    onPageSelected = actions.transport.onPageSelected,
                    onOpenVideo = actions.navigation.onRelatedClick,
                    onReloadDetail = actions.transport.onReloadDetail,
                ),
            )
        }
    }
}

private fun foregroundHost(context: android.content.Context): android.content.Context {
    var host = context
    while (host is android.content.ContextWrapper && host !is Activity) {
        val base = host.baseContext
        if (base === host) break
        host = base
    }
    return host
}

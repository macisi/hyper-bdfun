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
import com.aritxonly.bdfun.core.application.buildEffectiveMediaQueue
import com.aritxonly.bdfun.core.domain.ListenEffectiveScope
import com.aritxonly.bdfun.core.domain.ListenListSelection
import com.aritxonly.bdfun.core.domain.ListenModeInput
import com.aritxonly.bdfun.core.domain.ListenTrackKey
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
    val title = media.title
    val author = media.author
    val cover = media.cover
    val fullscreenInfo = presentation.fullscreenInfo
    val queueState by queue.collectAsState()
    val explicitSelection by listen.queue.scope.selection.collectAsState()
    val projectedHolder = remember { ProjectedQueueHolder() }
    var mediaSession by ui.mediaSession
    val latestSelectQueue by rememberUpdatedState<(Int) -> Unit> { index ->
        selectUnifiedQueueIndex(
            index = index,
            projected = projectedHolder.current,
            info = fullscreenInfo,
            queueState = queueState,
            audioOnly = ui.fsAudioOnly.value,
            actions = actions,
            listen = listen,
        )
    }
    val latestStepTrack = rememberStepTrack(
        ui, fullscreenInfo, media.bvid, queueState, explicitSelection, actions, listen,
    )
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

    val listenMode = ui.toListenModeInput()
    LaunchedEffect(
        fullscreenInfo.pages, fullscreenInfo.collectionMeta, fullscreenInfo.currentCid,
        queueState, media.bvid, listenMode, explicitSelection, mediaSession,
    ) {
        val effective = buildEffectiveMediaQueue(
            mode = listenMode,
            media = fullscreenInfo.toListenCurrentMedia(media.bvid),
            pages = fullscreenInfo.pages,
            queueState = queueState,
            explicit = explicitSelection,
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
        queueState = queueState,
        explicitSelection = explicitSelection,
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
    queueState: PlaybackQueueState,
    explicitSelection: ListenListSelection,
    projectedHolder: ProjectedQueueHolder,
    listen: PlayerListenPorts,
) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val host = remember(context) { foregroundHost(context) }
    val bgToken = remember(host) { com.aritxonly.bdfun.core.application.ForegroundPlaybackOwner(host) }
    val bgFullscreen by rememberUpdatedState(presentation.fullscreen)
    LaunchedEffect(bgToken, presentation.fullscreen) { background.updateFullscreen(bgToken, presentation.fullscreen) }
    val controls = rememberForegroundBridgeControls(
        playback = playback,
        media = media,
        presentation = presentation,
        actions = actions,
        ui = ui,
        queueState = queueState,
        explicitSelection = explicitSelection,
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
        }
    }
    DisposableEffect(bgToken, playback, lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                background.attach(bgToken, playback, latestControls)
                background.updateFullscreen(bgToken, bgFullscreen)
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
    queueState: PlaybackQueueState,
    explicitSelection: ListenListSelection,
    projectedHolder: ProjectedQueueHolder,
    listen: PlayerListenPorts,
    boostDefaultSpeed: () -> Float,
    host: android.content.Context,
): ForegroundPlaybackAttachment.Actions {
    val bgInfo by rememberUpdatedState(presentation.fullscreenInfo)
    val bgQueue by rememberUpdatedState(queueState)
    val bgExplicit by rememberUpdatedState(explicitSelection)
    val bgBvid by rememberUpdatedState(media.bvid)
    val bgSpeed by rememberUpdatedState(ui.speed.floatValue)
    val latestBoostDefaultSpeed by rememberUpdatedState(boostDefaultSpeed)
    return remember(playback, host, actions, ui, listen, projectedHolder) {
        object : ForegroundPlaybackAttachment.Actions {
            override fun next() = stepTrack(1)
            override fun previous() = stepTrack(-1)

            private fun stepTrack(delta: Int) = executeListenStep(
                delta = delta,
                mode = ui.toListenModeInput(),
                info = bgInfo,
                bvid = bgBvid,
                queueState = bgQueue,
                explicit = bgExplicit,
                onPageSelected = actions.transport.onPageSelected,
                onOpenVideo = actions.navigation.onRelatedClick,
                listen = listen,
                onReloadDetail = actions.transport.onReloadDetail,
            )

            override fun selectQueueItem(index: Int) {
                selectUnifiedQueueIndex(
                    index = index,
                    projected = projectedHolder.current,
                    info = bgInfo,
                    queueState = bgQueue,
                    audioOnly = ui.fsAudioOnly.value,
                    actions = actions,
                    listen = listen,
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

private fun selectUnifiedQueueIndex(
    index: Int,
    projected: EffectiveMediaQueue,
    info: FullscreenPlayerInfo,
    queueState: PlaybackQueueState,
    audioOnly: Boolean,
    actions: VideoPlayerActions,
    listen: PlayerListenPorts,
) {
    val expectedKey = projected.targetKeys.getOrNull(index)
    when (projected.scope) {
        ListenEffectiveScope.NativeCollection -> {
            val episode = if (expectedKey != null && expectedKey.bvid.isNotBlank()) {
                info.collectionMeta.episodes.firstOrNull { expectedKey.matches(it.bvid, it.cid) }
            } else {
                info.collectionMeta.episodes.getOrNull(index)
            } ?: return
            actions.transport.onPageSelected(episode.toSwitchPage(index))
        }
        ListenEffectiveScope.SourceQueue -> {
            val resolved = resolveLiveSourceQueueTarget(queueState, index, expectedKey) ?: return
            val targetKey = ListenTrackKey(resolved.second.bvid, resolved.second.cid)
            val target = normalizeListenQueueVideo(resolved.second, audioOnly)
            val sameTrack = target.bvid == info.comments.bvid && (target.cid <= 0L || target.cid == info.currentCid)
            if (sameTrack) {
                listen.queue.commitTarget(targetKey, resolved.first)
            } else if (actions.navigation.onRelatedClick(target)) {
                if (audioOnly) listen.queue.requestNextEntryAudioOnly()
                listen.queue.commitTarget(targetKey, resolved.first)
            }
        }
        ListenEffectiveScope.CurrentVideoOnly -> {
            val page = if (expectedKey != null && expectedKey.cid > 0L) {
                info.pages.firstOrNull { it.cid == expectedKey.cid }
            } else {
                info.pages.getOrNull(index)
            } ?: return
            actions.transport.onPageSelected(page)
        }
    }
}

private fun resolveLiveSourceQueueTarget(
    queueState: PlaybackQueueState,
    index: Int,
    expectedKey: ListenTrackKey?,
): Pair<Int, com.aritxonly.bdfun.core.model.video.VideoItem>? {
    if (expectedKey != null && expectedKey.bvid.isNotBlank()) {
        val matched = queueState.items.indexOfFirst { expectedKey.matches(it.bvid, it.cid) }
        return if (matched >= 0) matched to queueState.items[matched] else null
    }
    return queueState.items.getOrNull(index)?.let { index to it }
}

@Composable
private fun rememberStepTrack(
    ui: VideoPlayerUiStateHolder,
    fullscreenInfo: FullscreenPlayerInfo,
    bvid: String,
    queueState: PlaybackQueueState,
    explicitSelection: ListenListSelection,
    actions: VideoPlayerActions,
    listen: PlayerListenPorts,
): (Int) -> Unit {
    val latestInfo by rememberUpdatedState(fullscreenInfo)
    val latestBvid by rememberUpdatedState(bvid)
    val latestQueue by rememberUpdatedState(queueState)
    val latestExplicit by rememberUpdatedState(explicitSelection)
    return remember(ui, actions, listen) {
        { delta ->
            executeListenStep(
                delta = delta,
                mode = ui.toListenModeInput(),
                info = latestInfo,
                bvid = latestBvid,
                queueState = latestQueue,
                explicit = latestExplicit,
                onPageSelected = actions.transport.onPageSelected,
                onOpenVideo = actions.navigation.onRelatedClick,
                listen = listen,
                onReloadDetail = actions.transport.onReloadDetail,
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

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
import com.aritxonly.bdfun.core.application.ForegroundPlaybackAttachment
import com.aritxonly.bdfun.core.application.PlaybackController
import com.aritxonly.bdfun.core.application.PlaybackQueueState
import com.aritxonly.bdfun.core.application.buildEffectiveMediaQueue
import com.aritxonly.bdfun.core.domain.playbackIntentIsPlaying
import com.aritxonly.bdfun.feature.video.presentation.VideoPlaybackPlatform
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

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
    var mediaSession by ui.mediaSession
    val latestSelectQueue by rememberUpdatedState<(Int) -> Unit> { index ->
        selectUnifiedQueueIndex(
            index = index,
            pages = fullscreenInfo.pages,
            currentCid = fullscreenInfo.currentCid,
            queueState = queueState,
            currentBvid = media.bvid,
            audioOnly = ui.fsAudioOnly.value,
            actions = actions,
            listen = listen,
        )
    }
    val shareUrl = remember(media.bvid) {
        media.bvid.takeIf { it.isNotBlank() }?.let { "https://www.bilibili.com/video/$it" }.orEmpty()
    }
    DisposableEffect(playback, context) {
        val session = playback.createMediaSession(
            context = context,
            title = title,
            artist = author,
            artworkUrl = cover,
            shareUrl = shareUrl,
            onQueueSelected = { index -> latestSelectQueue(index) },
        )
        mediaSession = session
        onDispose {
            session.release()
            if (mediaSession === session) mediaSession = null
        }
    }

    SideEffect {
        mediaSession?.updateMedia(title, author, cover, shareUrl)
    }

    // 系统媒体控件与蓝牙 AVRCP 的队列同步：兼顾同稿件分 P 与跨稿件歌单队列。
    LaunchedEffect(fullscreenInfo.pages, fullscreenInfo.currentCid, queueState, media.bvid, mediaSession) {
        val effective = buildEffectiveMediaQueue(
            pages = fullscreenInfo.pages,
            currentCid = fullscreenInfo.currentCid,
            queueState = queueState,
            currentBvid = media.bvid,
        )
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
        listen = listen,
        boostDefaultSpeed = boostDefaultSpeed,
        host = host,
    )
    DisposableEffect(bgToken, playback, lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                background.attach(bgToken, playback, controls)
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
    listen: PlayerListenPorts,
    boostDefaultSpeed: () -> Float,
    host: android.content.Context,
): ForegroundPlaybackAttachment.Actions {
    val bgInfo by rememberUpdatedState(presentation.fullscreenInfo)
    val bgQueue by rememberUpdatedState(queueState)
    val bgBvid by rememberUpdatedState(media.bvid)
    val bgSpeed by rememberUpdatedState(ui.speed.floatValue)
    return remember(playback, host, actions, ui, listen) {
        object : ForegroundPlaybackAttachment.Actions {
            override fun next() {
                stepAudioOrPageTrack(
                    delta = 1,
                    pages = bgInfo.pages,
                    currentCid = bgInfo.currentCid,
                    loopList = ui.fsLoopMode.intValue == 2,
                    audioOnly = ui.fsAudioOnly.value,
                    onPageSelected = actions.transport.onPageSelected,
                    onOpenVideo = { item -> actions.navigation.onRelatedClick(item) },
                    listen = listen,
                )
            }

            override fun previous() {
                stepAudioOrPageTrack(
                    delta = -1,
                    pages = bgInfo.pages,
                    currentCid = bgInfo.currentCid,
                    loopList = ui.fsLoopMode.intValue == 2,
                    audioOnly = ui.fsAudioOnly.value,
                    onPageSelected = actions.transport.onPageSelected,
                    onOpenVideo = { item -> actions.navigation.onRelatedClick(item) },
                    listen = listen,
                )
            }

            override fun selectQueueItem(index: Int) {
                selectUnifiedQueueIndex(
                    index = index,
                    pages = bgInfo.pages,
                    currentCid = bgInfo.currentCid,
                    queueState = bgQueue,
                    currentBvid = bgBvid,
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
                ui.boostSpeed.floatValue = boostDefaultSpeed()
                playback.setSpeed(ui.boostSpeed.floatValue)
                ui.boosting.value = true
            }

            override fun boostEnd() {
                if (!ui.boosting.value) return
                playback.setSpeed(bgSpeed)
                ui.boosting.value = false
            }

            override fun seekTo(ms: Long) {
                playback.seekTo(ms)
            }

            override fun exit() {
                playback.pause()
                (host as? Activity)?.finish()
            }
        }
    }
}

internal fun stepAudioOrPageTrack(
    delta: Int,
    pages: List<com.aritxonly.bdfun.core.model.video.VideoPage>,
    currentCid: Long,
    loopList: Boolean,
    audioOnly: Boolean,
    onPageSelected: (com.aritxonly.bdfun.core.model.video.VideoPage) -> Unit,
    onOpenVideo: (com.aritxonly.bdfun.core.model.video.VideoItem) -> Unit,
    listen: PlayerListenPorts,
) {
    val index = pages.indexOfFirst { it.cid == currentCid }
    val targetPage = if (index >= 0) pages.getOrNull(index + delta) else null
    if (targetPage != null) {
        onPageSelected(targetPage)
        return
    }
    val nextVideo = if (delta > 0) listen.queue.next(loopList) else listen.queue.previous(loopList)
    if (nextVideo != null) {
        if (audioOnly) listen.queue.requestNextEntryAudioOnly()
        onOpenVideo(nextVideo)
    }
}

private fun selectUnifiedQueueIndex(
    index: Int,
    pages: List<com.aritxonly.bdfun.core.model.video.VideoPage>,
    currentCid: Long,
    queueState: PlaybackQueueState,
    currentBvid: String,
    audioOnly: Boolean,
    actions: VideoPlayerActions,
    listen: PlayerListenPorts,
) {
    val effective = buildEffectiveMediaQueue(pages, currentCid, queueState, currentBvid)
    if (effective.isCrossVideoQueue) {
        val target = listen.queue.playAt(index) ?: return
        if (audioOnly) listen.queue.requestNextEntryAudioOnly()
        actions.navigation.onRelatedClick(target)
    } else {
        pages.getOrNull(index)?.let(actions.transport.onPageSelected)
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

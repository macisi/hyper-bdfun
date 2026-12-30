package com.aritxonly.bdfun.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import com.aritxonly.bdfun.core.application.PlaybackController
import com.aritxonly.bdfun.core.application.PlaybackQueueState
import com.aritxonly.bdfun.core.application.toListenQueueInput
import com.aritxonly.bdfun.core.domain.ListenCollectionLoadStatus
import com.aritxonly.bdfun.core.domain.ListenTrackDecision
import com.aritxonly.bdfun.core.domain.SleepTimerMode
import com.aritxonly.bdfun.core.domain.resolveListenNaturalEnd
import com.aritxonly.bdfun.core.model.video.VideoPage
import kotlinx.coroutines.flow.StateFlow

@Composable
fun BindPlayerContinuation(
    playback: PlaybackController,
    bvid: String,
    fullscreenInfo: FullscreenPlayerInfo,
    onPageSelected: (VideoPage) -> Unit,
    ui: VideoPlayerUiStateHolder, page: PlayerPageHost,
    queue: StateFlow<PlaybackQueueState>,
    listen: PlayerListenPorts = PlayerListenPorts(),
    onReloadDetail: () -> Unit = {},
    onToast: (String) -> Unit = {},
): Boolean {
    val state = playback.state.collectAsState()
    val queueState by queue.collectAsState()
    val sleepTimer by listen.sleepTimer.state.collectAsState()
    val explicitSelection by listen.queue.scope.selection.collectAsState()
    val ended by remember(playback) { derivedStateOf { state.value.ended } }
    val playerViewRef by ui.playerViewRef
    val fsResizeMode by ui.fsResizeMode
    val fsAudioOnly by ui.fsAudioOnly
    val media = fullscreenInfo.toListenCurrentMedia(bvid)
    val partIdx = media.parts.indexOfFirst { it.cid == media.cid }
    val hasNextPart = media.parts.size > 1 && partIdx >= 0 && partIdx + 1 < media.parts.size
    val latestHasNextPart by rememberUpdatedState(hasNextPart)
    val latestOnPageSelected by rememberUpdatedState(onPageSelected)
    val latestOnReloadDetail by rememberUpdatedState(onReloadDetail)
    val latestOnToast by rememberUpdatedState(onToast)
    LaunchedEffect(playerViewRef, fsResizeMode) { playerViewRef?.resizeMode = fsResizeMode }
    LaunchedEffect(sleepTimer) {
        ui.fsSleepAt.longValue = if (sleepTimer.mode == SleepTimerMode.Countdown) sleepTimer.deadlineMs else 0L
    }
    val mode = ui.toListenModeInput()
    val decision = resolveListenNaturalEnd(mode, media, queueState.toListenQueueInput(), explicitSelection)
    var dispatched by remember(playback, bvid, fullscreenInfo.currentCid, ended) { mutableStateOf(false) }
    var reloadedMediaKey by remember(bvid, fullscreenInfo.currentCid) { mutableStateOf<String?>(null) }
    LaunchedEffect(playback, bvid, fullscreenInfo.currentCid, ended, decision) {
        if (!ended || dispatched || !playback.state.value.ended) return@LaunchedEffect
        if (listen.sleepTimer.consumeTrackEndStop(latestHasNextPart)) {
            dispatched = false
            playback.pause()
            playback.setVolume(1f)
            return@LaunchedEffect
        }
        val mediaKey = "$bvid:${fullscreenInfo.currentCid}"
        if (decision == ListenTrackDecision.ReloadCollection) {
            if (reloadedMediaKey != mediaKey) {
                reloadedMediaKey = mediaKey
                dispatched = false
                latestOnReloadDetail()
            }
            return@LaunchedEffect
        }
        dispatched = decision != ListenTrackDecision.Stop &&
            decision != ListenTrackDecision.WaitForQueue &&
            decision != ListenTrackDecision.WaitForCollection &&
            decision != ListenTrackDecision.StopWithCollectionRetry
        dispatchListenEndDecision(
            decision, playback, media.episodes, fsAudioOnly, mode.singleTrackPlay,
            latestOnPageSelected, page, listen, latestOnToast,
        )
    }
    val willContinue = dispatched || (
        decision != ListenTrackDecision.Stop && decision != ListenTrackDecision.StopWithCollectionRetry
    )
    return ended && willContinue
}

private fun dispatchListenEndDecision(
    decision: ListenTrackDecision,
    playback: PlaybackController,
    episodes: List<com.aritxonly.bdfun.core.model.video.VideoEpisode>,
    fsAudioOnly: Boolean,
    singleTrackPlay: Boolean,
    onPageSelected: (VideoPage) -> Unit,
    page: PlayerPageHost,
    listen: PlayerListenPorts,
    onToast: (String) -> Unit,
) {
    when (decision) {
        ListenTrackDecision.RepeatSingle -> {
            playback.seekTo(0L)
            playback.play()
            playback.acknowledgeEnd()
        }
        is ListenTrackDecision.PlayPart -> onPageSelected(decision.page)
        is ListenTrackDecision.PlayEpisode -> {
            val idx = episodes.indexOfFirst { it.bvid == decision.episode.bvid && it.cid == decision.episode.cid }
                .coerceAtLeast(0)
            onPageSelected(decision.episode.toSwitchPage(idx))
        }
        is ListenTrackDecision.PlayQueueItem -> {
            val next = normalizeListenQueueVideo(decision.item, fsAudioOnly)
            playback.acknowledgeEnd()
            page.requestAutoNextTarget(AutoNextTarget(next, decision.trackKey, decision.targetIndex))
        }
        ListenTrackDecision.StopWithCollectionRetry -> {
            if (playback.state.value.playWhenReady) playback.pause()
            onToast("合集信息加载失败，点击重试后再继续连播")
        }
        ListenTrackDecision.Stop -> if (singleTrackPlay && playback.state.value.playWhenReady) {
            playback.pause()
        }
        ListenTrackDecision.WaitForQueue,
        ListenTrackDecision.WaitForCollection,
        ListenTrackDecision.ReloadCollection -> Unit
    }
}

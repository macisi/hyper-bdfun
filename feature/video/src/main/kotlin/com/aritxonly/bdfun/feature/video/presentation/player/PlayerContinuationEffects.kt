package com.aritxonly.bdfun.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.aritxonly.bdfun.core.application.PlaybackController
import com.aritxonly.bdfun.core.application.PlaybackQueueState
import com.aritxonly.bdfun.core.domain.SleepTimerMode
import com.aritxonly.bdfun.core.model.video.VideoPage
import kotlinx.coroutines.flow.StateFlow

@Composable
fun BindPlayerContinuation(
    playback: PlaybackController,
    bvid: String,
    fullscreenInfo: FullscreenPlayerInfo,
    onPageSelected: (VideoPage) -> Unit,
    ui: VideoPlayerUiStateHolder,
    page: PlayerPageHost,
    queue: StateFlow<PlaybackQueueState>,
    listen: PlayerListenPorts = PlayerListenPorts(),
    onReloadDetail: () -> Unit = {},
    onToast: (String) -> Unit = {},
): Boolean {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val state = playback.state.collectAsState()
    val queueState by queue.collectAsState()
    val sleepTimer by listen.sleepTimer.state.collectAsState()
    val explicitSelection by listen.queue.scope.selection.collectAsState()
    val ended by remember(playback) { derivedStateOf { state.value.ended } }
    val playerViewRef by ui.playerViewRef
    val fsResizeMode by ui.fsResizeMode
    val media = fullscreenInfo.toListenCurrentMedia(bvid)
    val sessionMode = ui.toSessionModeState(bvid, fullscreenInfo.currentCid)
    val latestOnPageSelected by rememberUpdatedState(onPageSelected)
    val latestOnReloadDetail by rememberUpdatedState(onReloadDetail)
    val latestOnToast by rememberUpdatedState(onToast)
    LaunchedEffect(playerViewRef, fsResizeMode) { playerViewRef?.resizeMode = fsResizeMode }
    LaunchedEffect(sleepTimer) {
        ui.fsSleepAt.longValue = if (sleepTimer.mode == SleepTimerMode.Countdown) sleepTimer.deadlineMs else 0L
    }
    val continuation = listen.continuation
    LaunchedEffect(
        playback, bvid, fullscreenInfo.currentCid, ended, media,
        sessionMode, queueState, explicitSelection, sleepTimer,
    ) {
        if (!lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED) ||
            !continuation.syncForegroundMode(sessionMode, playback)
        ) {
            return@LaunchedEffect
        }
        continuation.handleForegroundTrackEnd(
            controller = playback,
            media = media,
            navigator = foregroundTrackNavigator(
                onPageSelected = latestOnPageSelected,
                onReloadDetail = latestOnReloadDetail,
                onAutoNextTarget = page::requestAutoNextTarget,
            ),
            toast = latestOnToast,
        )
    }
    return continuation.willContinueOnEnd(ended, media, sessionMode.toModeInput())
}

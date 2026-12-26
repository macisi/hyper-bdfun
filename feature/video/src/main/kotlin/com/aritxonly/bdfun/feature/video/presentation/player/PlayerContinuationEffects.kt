package com.aritxonly.bdfun.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.aritxonly.bdfun.core.application.PlaybackController
import com.aritxonly.bdfun.core.domain.PlaybackContinuation
import com.aritxonly.bdfun.core.domain.SleepTimerMode
import com.aritxonly.bdfun.core.domain.playbackContinuation
import com.aritxonly.bdfun.core.domain.resolveNextQueueIndex

@Composable
fun BindPlayerContinuation(
    playback: PlaybackController,
    fullscreenInfo: FullscreenPlayerInfo,
    onPageSelected: (com.aritxonly.bdfun.core.model.video.VideoPage) -> Unit,
    ui: VideoPlayerUiStateHolder, page: PlayerPageHost,
    queue: kotlinx.coroutines.flow.StateFlow<com.aritxonly.bdfun.core.application.PlaybackQueueState>,
    listen: PlayerListenPorts = PlayerListenPorts(),
): Boolean {
    val state = playback.state.collectAsState()
    val queueState by queue.collectAsState()
    val sleepTimer by listen.sleepTimer.state.collectAsState()
    val ended by remember(playback) { derivedStateOf { state.value.ended } }
    val playerViewRef by ui.playerViewRef
    val fsResizeMode by ui.fsResizeMode
    val fsLoopMode by ui.fsLoopMode
    val fsAutoPlayNext by ui.fsAutoPlayNext
    val fsAudioOnly by ui.fsAudioOnly
    val fsAudioSingleTrackPlay by ui.fsAudioSingleTrackPlay
    val fsAudioAutoPlayOverride by ui.fsAudioAutoPlayOverride
    val fsHasNext = run {
        val pages = fullscreenInfo.pages
        val index = pages.indexOfFirst { it.cid == fullscreenInfo.currentCid }
        pages.size > 1 && index >= 0 && index + 1 < pages.size
    }
    // 分 P 属于同一个稿件，下一项仍是分 P 时才算“同稿件的下一集”；
    // 越过 partCount 之后就是合集里的别的稿件，不能当分 P 处理。
    val fsHasNextPart = run {
        val index = fullscreenInfo.pages.indexOfFirst { it.cid == fullscreenInfo.currentCid }
        fsHasNext && index >= 0 && index + 1 < fullscreenInfo.partCount
    }
    // 有合集才谈得上“合集放完回到合集开头”，单集视频仍然走来源列表。
    val fsHasCollection = fullscreenInfo.collectionStartIndex >= 0 && fullscreenInfo.pages.size > 1
    val fsCollectionStart = fullscreenInfo.collectionStartIndex.coerceIn(0, fullscreenInfo.pages.lastIndex.coerceAtLeast(0))
    LaunchedEffect(fsResizeMode) {
        playerViewRef?.resizeMode = fsResizeMode
    }
    LaunchedEffect(sleepTimer) {
        ui.fsSleepAt.longValue = if (sleepTimer.mode == SleepTimerMode.Countdown) sleepTimer.deadlineMs else 0L
    }

    // 播完往哪走由「循环播放」与听视频「单曲播放」策略决定，策略在 core:domain 里单独测过。
    val queued = queueState.autoContinue && resolveNextQueueIndex(
        currentIndex = queueState.index,
        itemCount = queueState.items.size,
        loopList = fsLoopMode == 2,
        shuffleEnabled = queueState.shuffleEnabled,
        shuffledOrder = queueState.shuffledOrder,
    ) != null
    val singleTrackPlay = fsAudioOnly && fsAudioSingleTrackPlay
    val continuation = resolvePlayerContinuation(
        loopMode = fsLoopMode,
        autoPlayNext = fsAutoPlayNext,
        hasNextPage = fsHasNext,
        hasNextPart = fsHasNextPart,
        hasNextInQueue = queued,
        hasCollection = fsHasCollection,
        queueLoading = queueState.autoContinue && queueState.index >= 0 && queueState.loadingMore,
        audio = AudioContinuationInputs(fsAudioOnly, fsAudioSingleTrackPlay, fsAudioAutoPlayOverride),
    )
    var dispatched by remember(playback, ended) { mutableStateOf(false) }
    LaunchedEffect(ended, continuation) {
        if (!ended || dispatched || !playback.state.value.ended) return@LaunchedEffect
        if (listen.sleepTimer.consumeTrackEndStop(fsHasNextPart)) {
            dispatched = false
            playback.pause()
            playback.setVolume(1f)
            return@LaunchedEffect
        }
        dispatched = continuation != PlaybackContinuation.Stop && continuation != PlaybackContinuation.WaitForQueue
        dispatchPlayerContinuation(
            continuation = continuation,
            playback = playback,
            fullscreenInfo = fullscreenInfo,
            fsCollectionStart = fsCollectionStart,
            fsAudioOnly = fsAudioOnly,
            singleTrackPlay = singleTrackPlay,
            onPageSelected = onPageSelected,
            page = page,
            listen = listen,
        )
    }
    return ended && (dispatched || continuation != PlaybackContinuation.Stop)
}

private fun dispatchPlayerContinuation(
    continuation: PlaybackContinuation,
    playback: PlaybackController,
    fullscreenInfo: FullscreenPlayerInfo,
    fsCollectionStart: Int,
    fsAudioOnly: Boolean,
    singleTrackPlay: Boolean,
    onPageSelected: (com.aritxonly.bdfun.core.model.video.VideoPage) -> Unit,
    page: PlayerPageHost,
    listen: PlayerListenPorts,
) {
    when (continuation) {
        PlaybackContinuation.RepeatSingle -> {
            playback.seekTo(0L)
            playback.play()
            playback.acknowledgeEnd()
        }
        PlaybackContinuation.NextPage -> onPageSelected(
            fullscreenInfo.pages[
                (fullscreenInfo.pages.indexOfFirst { it.cid == fullscreenInfo.currentCid } + 1)
                    .coerceAtMost(fullscreenInfo.pages.lastIndex)
            ],
        )
        PlaybackContinuation.RestartCollection -> onPageSelected(fullscreenInfo.pages[fsCollectionStart])
        PlaybackContinuation.NextInQueue -> {
            if (fsAudioOnly) listen.queue.requestNextEntryAudioOnly()
            playback.acknowledgeEnd()
            page.requestAutoNext()
        }
        PlaybackContinuation.Stop -> if (singleTrackPlay && playback.state.value.playWhenReady) {
            playback.pause()
        }
        PlaybackContinuation.WaitForQueue -> Unit
    }
}

internal data class AudioContinuationInputs(
    val audioOnly: Boolean,
    val singleTrackPlay: Boolean,
    val audioAutoPlayOverride: Boolean,
)

internal fun resolvePlayerContinuation(
    loopMode: Int,
    autoPlayNext: Boolean,
    hasNextPage: Boolean,
    hasNextPart: Boolean,
    hasNextInQueue: Boolean,
    hasCollection: Boolean,
    queueLoading: Boolean,
    audio: AudioContinuationInputs,
): PlaybackContinuation {
    val singleTrackPlay = audio.audioOnly && audio.singleTrackPlay
    val effectiveAutoPlayNext = if (audio.audioOnly) (autoPlayNext || audio.audioAutoPlayOverride) else autoPlayNext
    return playbackContinuation(
        loopMode = loopMode,
        autoPlayNext = effectiveAutoPlayNext,
        hasNextPage = hasNextPage,
        hasNextPart = hasNextPart,
        hasNextInQueue = hasNextInQueue,
        hasCollection = hasCollection,
        queueLoading = queueLoading,
        singleTrackPlay = singleTrackPlay,
    )
}

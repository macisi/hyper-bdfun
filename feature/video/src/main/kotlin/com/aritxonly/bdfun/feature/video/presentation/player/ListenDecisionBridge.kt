package com.aritxonly.bdfun.ui

import com.aritxonly.bdfun.core.application.PlaybackQueueState
import com.aritxonly.bdfun.core.application.toListenQueueInput
import com.aritxonly.bdfun.core.domain.ListenCollectionLoadStatus
import com.aritxonly.bdfun.core.domain.ListenCurrentMedia
import com.aritxonly.bdfun.core.domain.ListenEffectiveScope
import com.aritxonly.bdfun.core.domain.ListenListSelection
import com.aritxonly.bdfun.core.domain.ListenModeInput
import com.aritxonly.bdfun.core.domain.ListenTrackDecision
import com.aritxonly.bdfun.core.domain.isPlayableTarget
import com.aritxonly.bdfun.core.domain.resolveListenEffectiveScope
import com.aritxonly.bdfun.core.domain.resolveListenLoopScopeLabel
import com.aritxonly.bdfun.core.domain.resolveListenManualStep
import com.aritxonly.bdfun.core.model.video.VideoEpisode
import com.aritxonly.bdfun.core.model.video.VideoItem
import com.aritxonly.bdfun.core.model.video.VideoPage

internal fun FullscreenPlayerInfo.toListenCurrentMedia(bvid: String): ListenCurrentMedia {
    val meta = collectionMeta
    val resolvedParts = when {
        meta.parts.isNotEmpty() -> meta.parts
        meta.collectionStatus == ListenCollectionLoadStatus.ConfirmedNone && collectionStartIndex < 0 -> pages
        partCount > 0 -> pages.take(partCount.coerceAtMost(pages.size))
        else -> emptyList()
    }
    return ListenCurrentMedia(
        bvid = bvid.ifBlank { comments.bvid },
        cid = currentCid,
        parts = resolvedParts,
        episodes = meta.episodes,
        collectionId = meta.collectionId,
        collectionTitle = meta.collectionTitle.ifBlank { video.seasonTitle },
        collectionStatus = meta.collectionStatus,
    )
}

internal fun VideoPlayerUiStateHolder.toListenModeInput(): ListenModeInput {
    val audioOnly = fsAudioOnly.value
    val autoPlayNext = if (audioOnly) fsAutoPlayNext.value || fsAudioAutoPlayOverride.value else fsAutoPlayNext.value
    return ListenModeInput(
        audioOnly = audioOnly,
        loopMode = fsLoopMode.intValue,
        autoPlayNext = autoPlayNext,
        singleTrackPlay = audioOnly && fsAudioSingleTrackPlay.value,
    )
}

internal fun FullscreenPlaybackState.toListenModeInput(): ListenModeInput {
    val audioOnly = options.audioOnly
    val autoPlayNext = if (audioOnly) {
        options.autoPlayNext || listenPlayMode.mode != com.aritxonly.bdfun.core.domain.ListenPlayMode.SinglePlay
    } else {
        options.autoPlayNext
    }
    return ListenModeInput(
        audioOnly = audioOnly,
        loopMode = options.loopMode,
        autoPlayNext = autoPlayNext,
        singleTrackPlay = audioOnly && listenPlayMode.mode == com.aritxonly.bdfun.core.domain.ListenPlayMode.SinglePlay,
    )
}

internal fun VideoEpisode.toSwitchPage(index: Int = 0): VideoPage = VideoPage(
    cid = cid,
    page = index + 1,
    part = title,
    duration = duration,
)

internal fun normalizeListenQueueVideo(item: VideoItem, audioOnly: Boolean): VideoItem =
    if (!audioOnly) item else item.copy(extras = item.extras.copy(startPosition = com.aritxonly.bdfun.core.model.video.VideoStartPosition()))

internal fun resolveAudioEffectiveScope(
    mode: ListenModeInput,
    info: FullscreenPlayerInfo,
    bvid: String,
    queueState: PlaybackQueueState,
    explicit: ListenListSelection,
): ListenEffectiveScope = resolveListenEffectiveScope(
    mode = mode,
    media = info.toListenCurrentMedia(bvid),
    queue = queueState.toListenQueueInput(),
    explicit = explicit,
)

internal fun resolveAudioScopeLabel(
    mode: ListenModeInput,
    info: FullscreenPlayerInfo,
    bvid: String,
    queueState: PlaybackQueueState,
    explicit: ListenListSelection,
): String? = resolveListenLoopScopeLabel(
    mode = mode,
    media = info.toListenCurrentMedia(bvid),
    queue = queueState.toListenQueueInput(),
    explicit = explicit,
)

internal fun resolveAudioHasPrevious(
    mode: ListenModeInput,
    info: FullscreenPlayerInfo,
    bvid: String,
    queueState: PlaybackQueueState,
    explicit: ListenListSelection,
): Boolean = resolveListenManualStep(
    delta = -1,
    mode = mode,
    media = info.toListenCurrentMedia(bvid),
    queue = queueState.toListenQueueInput(),
    explicit = explicit,
).isPlayableTarget()

internal fun resolveAudioHasNext(
    mode: ListenModeInput,
    info: FullscreenPlayerInfo,
    bvid: String,
    queueState: PlaybackQueueState,
    explicit: ListenListSelection,
): Boolean = resolveListenManualStep(
    delta = 1,
    mode = mode,
    media = info.toListenCurrentMedia(bvid),
    queue = queueState.toListenQueueInput(),
    explicit = explicit,
).isPlayableTarget()

internal fun executeListenStep(
    delta: Int,
    mode: ListenModeInput,
    info: FullscreenPlayerInfo,
    bvid: String,
    queueState: PlaybackQueueState,
    explicit: ListenListSelection,
    onPageSelected: (VideoPage) -> Unit,
    onOpenVideo: (VideoItem) -> Boolean,
    listen: PlayerListenPorts,
    onReloadDetail: () -> Unit = {},
) {
    val media = info.toListenCurrentMedia(bvid)
    when (val decision = resolveListenManualStep(delta, mode, media, queueState.toListenQueueInput(), explicit)) {
        is ListenTrackDecision.PlayPart -> onPageSelected(decision.page)
        is ListenTrackDecision.PlayEpisode -> {
            val idx = media.episodes.indexOfFirst { it.bvid == decision.episode.bvid && it.cid == decision.episode.cid }
                .coerceAtLeast(0)
            onPageSelected(decision.episode.toSwitchPage(idx))
        }
        is ListenTrackDecision.PlayQueueItem -> {
            val normalized = normalizeListenQueueVideo(decision.item, mode.audioOnly)
            val sameTrack = normalized.bvid == media.bvid && (normalized.cid <= 0L || normalized.cid == media.cid)
            if (sameTrack) {
                listen.queue.commitTarget(decision.trackKey, decision.targetIndex)
            } else if (onOpenVideo(normalized)) {
                if (mode.audioOnly) listen.queue.requestNextEntryAudioOnly()
                listen.queue.commitTarget(decision.trackKey, decision.targetIndex)
            }
        }
        ListenTrackDecision.ReloadCollection -> onReloadDetail()
        else -> Unit
    }
}

package com.aritxonly.bdfun.ui

import com.aritxonly.bdfun.core.application.ForegroundTrackNavigator
import com.aritxonly.bdfun.core.application.ListenAutoNextTarget
import com.aritxonly.bdfun.core.application.PlaybackQueueState
import com.aritxonly.bdfun.core.application.normalizeListenQueueVideo as coreNormalizeListenQueueVideo
import com.aritxonly.bdfun.core.application.toListenQueueInput
import com.aritxonly.bdfun.core.application.toListenSwitchPage
import com.aritxonly.bdfun.core.domain.ListenCollectionLoadStatus
import com.aritxonly.bdfun.core.domain.ListenCurrentMedia
import com.aritxonly.bdfun.core.domain.ListenEffectiveScope
import com.aritxonly.bdfun.core.domain.ListenListSelection
import com.aritxonly.bdfun.core.domain.ListenModeInput
import com.aritxonly.bdfun.core.domain.isPlayableTarget
import com.aritxonly.bdfun.core.domain.resolveListenEffectiveScope
import com.aritxonly.bdfun.core.domain.resolveListenLoopScopeLabel
import com.aritxonly.bdfun.core.domain.resolveListenManualStep
import com.aritxonly.bdfun.core.model.video.VideoEpisode
import com.aritxonly.bdfun.core.model.video.VideoItem
import com.aritxonly.bdfun.core.model.video.VideoPage

fun FullscreenPlayerInfo.toListenCurrentMedia(bvid: String): ListenCurrentMedia {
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

internal fun VideoEpisode.toSwitchPage(index: Int = 0): VideoPage = toListenSwitchPage(index)

internal fun normalizeListenQueueVideo(item: VideoItem, audioOnly: Boolean): VideoItem =
    coreNormalizeListenQueueVideo(item, audioOnly)

fun foregroundTrackNavigator(
    onPageSelected: (VideoPage) -> Unit,
    onOpenVideo: (VideoItem) -> Boolean = { false },
    onReloadDetail: () -> Unit = {},
    onAutoNextTarget: ((AutoNextTarget) -> Unit)? = null,
): ForegroundTrackNavigator = object : ForegroundTrackNavigator {
    override fun selectPage(page: VideoPage) = onPageSelected(page)
    override fun openVideo(item: VideoItem): Boolean = onOpenVideo(item)
    override fun requestAutoNextTarget(target: ListenAutoNextTarget) {
        if (onAutoNextTarget != null) {
            onAutoNextTarget(AutoNextTarget(target.item, target.trackKey, target.targetIndex))
        } else {
            openVideo(target.item)
        }
    }
    override fun reloadDetail() = onReloadDetail()
}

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
    val decision = resolveListenManualStep(delta, mode, media, queueState.toListenQueueInput(), explicit)
    listen.continuation.dispatchForegroundDecision(
        decision = decision,
        media = media,
        navigator = foregroundTrackNavigator(
            onPageSelected = onPageSelected,
            onOpenVideo = onOpenVideo,
            onReloadDetail = onReloadDetail,
        ),
        audioOnly = mode.audioOnly,
    )
}

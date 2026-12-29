package com.aritxonly.bdfun.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.aritxonly.bdfun.core.application.PlaybackController
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

@Composable
fun VideoPlayerEntry(
    media: VideoMediaInput, presentation: VideoPlayerPresentation,
    actions: VideoPlayerActions, modifier: Modifier = Modifier, ports: PlayerEntryPorts,
    halfMoreOpen: MutableState<Boolean>,
    statsBridge: VideoPlayerStatsBridge = remember { VideoPlayerStatsBridge() },
) {
    val slot = LocalPortraitSlot.current
    val (ui, reclaimed) = rememberVideoPlayerUiState(slot, media, presentation, ports, halfMoreOpen, statsBridge)
    val playback = remember(slot) {
        slot?.player ?: (reclaimed?.controller as? com.aritxonly.bdfun.feature.video.presentation.VideoPlaybackPlatform)
            ?: ports.createPlayback()
    }
    BindPlayerPageSeekPort(playback, presentation, ports.engine.page)
    val observed = rememberPlayerObservedState(playback)
    BindPlayerAutoFullscreen(media.bvid, presentation, observed, actions.navigation)
    BindPlayerInitialEffects(playback, media, ui, ports.engine)
    val tracking = remember { ports.tracking() }
    val sponsor = rememberPlayerSponsor(media.bvid, presentation.fullscreenInfo.currentCid, tracking, observed, ports.sponsorSkipMode)
    val story = LocalPortraitMode.current?.active == true
    val metadataPortrait = isPortraitAspectRatio(resolveVideoAspectRatio(media.quality, media.detail, null))
    val effectivePortraitVideo = observed.portraitVideo.value || metadataPortrait
    val portraitFullscreen = com.aritxonly.bdfun.core.domain.shouldUsePortraitFullscreen(
        effectivePortraitVideo, presentation.portraitVideoFullscreenPortrait, storyMode = story,
    )
    BindPlayerPresentationSetup(media, presentation, ui, ports.engine, portraitFullscreen)
    val latencyMs = ports.bluetoothLatency()
    val continuing = !story && BindPlayerContinuation(
        playback = playback,
        bvid = media.bvid,
        fullscreenInfo = presentation.fullscreenInfo,
        onPageSelected = actions.transport.onPageSelected,
        ui = ui,
        page = ports.engine.page,
        queue = ports.queue,
        listen = ports.engine.listen,
        onReloadDetail = actions.transport.onReloadDetail,
        onToast = ports.engine.diagnostics.toast,
    )
    BindPlayerEngineEffects(playback, observed, media, presentation, actions, ui, tracking, ports.engine, ports.queue)
    val audioOnly by ui.fsAudioOnly
    val usingFallback by ui.usingFallback
    androidx.compose.runtime.SideEffect {
        ports.engine.page.audioOnly = audioOnly
        ports.engine.page.portraitVideo = effectivePortraitVideo
        statsBridge.audioOnly.value = audioOnly
        statsBridge.fallbackActive.value = usingFallback
    }
    val sheetOpen = story && (LocalPortraitMode.current?.detailTab != null || LocalPortraitSheetHeight.current > 0f)
    val danmakuVisible = !sheetOpen && !audioOnly && ports.danmakuOn() && media.danmaku.isNotEmpty()
    val playing by observed.playing
    BindPlayerHotDanmaku(playback, danmakuVisible, ui)
    BindPlayerDanmakuClock(playback, playing, danmakuVisible, ui, media.danmakuCid)
    BindPlayerSystemBars(presentation.fullscreen, presentation.immersiveStatusBar, ui, portraitFullscreen, presentation.autoRotate)
    BindPlayerWindowBrightness(media.bvid, media.danmakuCid, presentation.pictureInPicture, presentation.fullscreen)
    val autoPlayEnabled = ports.engine.settings.autoPlay()
    val confirmedQualityId = rememberConfirmedVideoQuality(playback, media.bvid, presentation.fullscreenInfo.currentCid)
        .takeUnless { audioOnly }
    val visiblePresentation = presentation
        .withConfirmedQuality(confirmedQualityId)
        .copy(autoPlay = autoPlayEnabled)

    val listenUi = rememberAudioListenUi(
        ui = ui,
        fullscreen = presentation.fullscreen,
        bvid = media.bvid,
        fullscreenInfo = presentation.fullscreenInfo,
        queue = ports.queue,
        listen = ports.engine.listen,
        onOpenQueueVideo = { item -> actions.navigation.onRelatedClick(item) },
    )
    androidx.compose.runtime.CompositionLocalProvider(
        LocalSponsorSegments provides sponsor.segments,
        LocalAudioListenUi provides listenUi,
        LocalAudioRetryBanner provides rememberListenRetryBanner(ui, presentation.fullscreenInfo, listenUi, actions.transport),
    ) {
        VideoPlayerLayout(playback, observed, media, visiblePresentation, actions, ui, danmakuVisible, latencyMs, sponsor, modifier,
            ports.render(playback, media, visiblePresentation, actions, ui), continuing)
    }
}

@Composable
private fun rememberConfirmedVideoQuality(playback: PlaybackController, bvid: String, cid: Long): Int? {
    val mediaKey = "$bvid:$cid"
    val quality = remember(playback, mediaKey) {
        playback.telemetry.map { it.videoQuality?.takeIf { current -> current.mediaKey == mediaKey }?.qualityId }
            .distinctUntilChanged()
    }
    return key(playback, mediaKey) { quality.collectAsState(initial = null).value }
}

@Composable
private fun BindPlayerPageSeekPort(
    playback: com.aritxonly.bdfun.feature.video.presentation.VideoPlaybackPlatform,
    presentation: VideoPlayerPresentation,
    page: PlayerPageHost,
) {
    // 评论区时间点需要页面级的 seek 端口；播放器组合/释放时同步登记与清理。
    val latestPresentation by androidx.compose.runtime.rememberUpdatedState(presentation)
    androidx.compose.runtime.DisposableEffect(playback, page) {
        page.seekAction = { positionMs ->
            // 画中画里看不到评论面板，任何触发都只跳进度，避免视频在后台被评论误拉起播。
            if (latestPresentation.pictureInPicture) playback.seekTo(positionMs)
            else playback.seekToAndPlay(positionMs)
        }
        onDispose { page.seekAction = null }
    }
}

private fun VideoPlayerPresentation.withConfirmedQuality(confirmedId: Int?): VideoPlayerPresentation {
    val media = fullscreenInfo.media
    if (media.confirmedQualityId == confirmedId) return this
    return copy(fullscreenInfo = fullscreenInfo.copy(media = media.copy(confirmedQualityId = confirmedId)))
}

@Composable
private fun rememberVideoPlayerUiState(
    slot: PortraitPlaybackSlot?,
    media: VideoMediaInput,
    presentation: VideoPlayerPresentation,
    ports: PlayerEntryPorts,
    halfMoreOpen: MutableState<Boolean>,
    statsBridge: VideoPlayerStatsBridge,
): Pair<VideoPlayerUiStateHolder, com.aritxonly.bdfun.core.application.ReclaimedPlayback?> {
    val reclaimed = remember(slot) {
        if (slot == null) ports.engine.exit.reclaim(media.bvid) else null
    }
    val saved = reclaimed?.state ?: slot?.handedOffState
    val ui = remember(halfMoreOpen, statsBridge) {
        VideoPlayerUiStateHolder(
            initialSpeed = saved?.speed ?: ports.defaultSpeed(),
            initialAutoPlayNext = ports.autoPlayNext(),
            initialLoopMode = saved?.loopMode ?: ports.loopMode(),
            initialFullscreen = presentation.fullscreen,
            halfMoreOpen = halfMoreOpen,
            initialAudioOnly = saved?.audioOnly ?: (
                ports.engine.listen.queue.consumeNextEntryAudioOnly() || ports.initialAudioOnly()
            ),
            statsBridge = statsBridge,
            initialAudioPreference = saved?.audioPreference ?: ports.engine.settings.defaultAudioPreference(),
        ).apply {
            if (saved != null) {
                fsAudioSingleTrackPlay.value = saved.singleTrackPlay
                fsAudioAutoPlayOverride.value = saved.audioAutoPlayOverride
                listenListSelection.value = saved.listenListSelection
                initialAudioFallbackActive = saved.audioFallbackActive
                preparedMediaKey.value = saved.mediaKey
                preparedVideoUrl.value = saved.videoUrl
                preparedAudioUrl.value = saved.audioUrl
                renderedMediaKey.value = saved.mediaKey
            }
        }
    }
    androidx.compose.runtime.SideEffect {
        ui.defaultAudioPreference = ports.engine.settings.defaultAudioPreference()
    }
    androidx.compose.runtime.LaunchedEffect(media.bvid) {
        if (ports.engine.listen.queue.consumeNextEntryAudioOnly()) {
            ui.fsAudioOnly.value = true
        }
    }
    val collectionMeta = presentation.fullscreenInfo.collectionMeta
    androidx.compose.runtime.LaunchedEffect(
        media.bvid, collectionMeta.collectionId, collectionMeta.collectionStatus,
    ) {
        if (saved != null && saved.listenListSelection != com.aritxonly.bdfun.core.domain.ListenListSelection.Auto &&
            ports.engine.listen.queue.scope.selection.value == com.aritxonly.bdfun.core.domain.ListenListSelection.Auto
        ) {
            ports.engine.listen.queue.scope.selectScope(saved.listenListSelection)
        }
        ports.engine.listen.queue.scope.reconcileScope(
            media.bvid, collectionMeta.collectionId, collectionMeta.collectionStatus,
        )
    }
    return ui to reclaimed
}

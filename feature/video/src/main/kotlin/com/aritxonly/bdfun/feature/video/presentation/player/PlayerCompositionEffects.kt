package com.aritxonly.bdfun.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.geometry.Offset
import com.aritxonly.bdfun.feature.video.presentation.VideoPlaybackPlatform
import com.aritxonly.bdfun.feature.video.application.PlaybackTrackingStateHolder
import kotlinx.coroutines.flow.first

@Composable
fun BindPlayerInitialEffects(
    playback: VideoPlaybackPlatform, media: VideoMediaInput, ui: VideoPlayerUiStateHolder, ports: PlayerEnginePorts,
) {
    val log = ports.diagnostics.log
    val bvid = media.bvid
    val info = media.info
    val quality = media.quality
    var usingFallback by ui.usingFallback
    var usingOriginal by ui.usingOriginal
    BindPlayerBuffering(playback, ui)
    val manualQualityId = if (media.autoQuality) null else quality?.id
    LaunchedEffect(bvid, info, manualQualityId) {
        usingFallback = false
        usingOriginal = false
        log(
            "PLAYER",
            "quality-change bvid=$bvid q=${quality?.id} auto=${media.autoQuality} hasInfo=${info != null} " +
                "qualities=${info?.qualities?.size ?: 0}",
        )
    }
}

@Composable
fun BindPlayerPresentationSetup(
    media: VideoMediaInput, presentation: VideoPlayerPresentation, ui: VideoPlayerUiStateHolder, ports: PlayerEnginePorts,
) {
    val bvid = media.bvid
    val fullscreenInfo = presentation.fullscreenInfo
    val fullscreen = presentation.fullscreen
    val coordinator = LocalPlaybackWindowCoordinator.current
    val fsLocked by ui.fsLocked
    LaunchedEffect(coordinator, fsLocked, fullscreen) {
        coordinator?.setFullscreenLocked(fsLocked && fullscreen)
    }
    DisposableEffect(coordinator) {
        onDispose { coordinator?.setFullscreenLocked(false) }
    }
    var fsAutoPlayNext by ui.fsAutoPlayNext
    LaunchedEffect(fsAutoPlayNext) {
        ports.settings.autoPlayNextChanged(fsAutoPlayNext)
    }
    // 循环播放要和自动连播一样记住：换视频、重进页面都沿用上次的选择。
    // 只在值真的变了之后才写盘——每次进视频都把同一个值再写一遍，
    // 等于每打开一个视频都往 SharedPreferences 多提交一次。
    var fsLoopMode by ui.fsLoopMode
    var writtenLoopMode by remember { mutableIntStateOf(fsLoopMode) }
    LaunchedEffect(fsLoopMode) {
        if (fsLoopMode != writtenLoopMode) {
            ports.settings.loopModeChanged(fsLoopMode)
            writtenLoopMode = fsLoopMode
        }
    }
    var videoScale by ui.videoScale
    var videoRotation by ui.videoRotation
    var videoOffset by ui.videoOffset
    LaunchedEffect(bvid, fullscreenInfo.currentCid) {
        videoScale = 1f
        videoRotation = 0f
        videoOffset = Offset.Zero
    }

}

@Composable
fun BindPlayerEngineEffects(
    playback: VideoPlaybackPlatform, observed: PlayerObservedStateHolder,
    media: VideoMediaInput, presentation: VideoPlayerPresentation,
    actions: VideoPlayerActions, ui: VideoPlayerUiStateHolder, tracking: PlaybackTrackingStateHolder, ports: PlayerEnginePorts,
    queue: kotlinx.coroutines.flow.StateFlow<com.aritxonly.bdfun.core.application.PlaybackQueueState> =
        kotlinx.coroutines.flow.MutableStateFlow(com.aritxonly.bdfun.core.application.PlaybackQueueState()),
) {
    val playing by observed.playing
    val audioOnly by ui.fsAudioOnly
    val loopMode by ui.fsLoopMode
    val explicitSelection by ports.listen.queue.scope.selection.collectAsState()
    BindPlayerMediaBridge(
        playback = playback,
        media = media,
        presentation = presentation,
        actions = actions,
        ui = ui,
        background = ports.background,
        boostDefaultSpeed = ports.settings.boostDefaultSpeed,
        queue = queue,
        listen = ports.listen,
    )
    BindAudioNextPreload(
        request = AudioPreloadRequest(
            detail = media.detail,
            bvid = media.bvid,
            cid = presentation.fullscreenInfo.currentCid,
            loopMode = loopMode,
            audioOnly = audioOnly,
            autoPlayNext = if (audioOnly) ui.fsAutoPlayNext.value || ui.fsAudioAutoPlayOverride.value else ui.fsAutoPlayNext.value,
            singleTrackPlay = audioOnly && ui.fsAudioSingleTrackPlay.value,
            explicitSelection = explicitSelection,
        ),
        playing = playing,
        positionMs = { observed.positionMs.value },
        durationMs = { observed.durationMs.value },
        onPreloadNextAudio = ports.listen.visuals.preloadNextAudio,
    )
    BindPlayerControlVisibility(playback, presentation.fullscreen, playing, ui, ports.page)
    BindPlayerObserver(
        playback = playback,
        media = media,
        actions = actions,
        ui = ui,
        page = ports.page,
        progress = ports.progress,
        pageLifecycle = ports.pageLifecycle,
        resumePlayback = ports.settings.resumePlayback,
        adoptToBackground = ports.adoptToBackground,
        diagnostics = ports.diagnostics,
    )
    BindPlayerSource(
        playback, media, presentation, ui, ports.diagnostics, ports.settings.autoPlay,
        ports.progress, ports.settings.resumePlayback, actions.transport.onRefreshPlayInfo,
    )
    BindPlayerProgressTracking(playback, media.bvid, ui, tracking, ports.page, ports.progress,
        ports.settings.resumePlayback, media.detail?.epId ?: 0L, media.detail?.seasonId ?: 0L)
}

/** 自动全屏按视频尺寸就绪触发，避免首帧时宽高还是 0 导致竖屏视频先横屏再纠正。 */
@Composable
fun BindPlayerAutoFullscreen(
    bvid: String, presentation: VideoPlayerPresentation,
    observed: PlayerObservedStateHolder, navigation: VideoNavigationActions,
) {
    val mediaKey = "$bvid:${presentation.fullscreenInfo.currentCid}"
    val story = LocalPortraitMode.current?.active == true
    val autoFullscreen = presentation.autoFullscreen
    val autoExitFullscreen = presentation.autoExitFullscreen
    LaunchedEffect(mediaKey, autoFullscreen, story) {
        if (story || !autoFullscreen) return@LaunchedEffect
        snapshotFlow { observed.videoWidth.value > 0 && observed.videoHeight.value > 0 }.first { it }
        navigation.onEnterFullscreen()
    }
    LaunchedEffect(mediaKey, autoExitFullscreen, story) {
        if (story || !autoExitFullscreen) return@LaunchedEffect
        snapshotFlow { observed.ended.value }.first { it }
        navigation.onExitFullscreen()
    }
}

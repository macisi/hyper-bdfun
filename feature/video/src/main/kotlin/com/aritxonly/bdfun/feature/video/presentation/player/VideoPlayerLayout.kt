package com.aritxonly.bdfun.ui

import androidx.activity.compose.BackHandler
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.zIndex
import androidx.compose.ui.platform.LocalContext
import com.aritxonly.bdfun.core.application.PlaybackVideoOutputMode
import com.aritxonly.bdfun.core.application.resolveEffectiveVideoOutputMode
import com.aritxonly.bdfun.feature.video.presentation.VideoPlaybackPlatform

@Composable
fun VideoPlayerLayout(
    playback: VideoPlaybackPlatform, observed: PlayerObservedStateHolder,
    media: VideoMediaInput, presentation: VideoPlayerPresentation, actions: VideoPlayerActions,
    ui: VideoPlayerUiStateHolder, danmakuVisible: Boolean, btLatencyMs: Int,
    sponsor: PlayerSponsorPresentation, modifier: Modifier, ports: PlayerRenderPorts, continuing: Boolean,
) {
    val fullscreen = presentation.fullscreen
    val fullscreenInfo = presentation.fullscreenInfo
    val onToggleFullscreen = actions.navigation.onToggleFullscreen
    val playing by observed.playing
    val positionMs by observed.positionMs
    val durationMs by observed.durationMs
    val bufferedMs by observed.bufferedMs
    val audioTrackInfo by playback.audioTrackInfo.collectAsState()
    val telemetry by playback.telemetry.collectAsState()
    SideEffect {
        ui.audioTrackInfo.value = audioTrackInfo
        ui.statsBridge.telemetry.value = telemetry
    }
    val storyMode = LocalPortraitMode.current
    val freeformCanvas = presentation.freeform.isFreeformCanvas && !presentation.pictureInPicture
    val story = fullscreen && !freeformCanvas && storyMode?.active == true && !presentation.pictureInPicture
    rememberStoryBoostActions(playback, ui, ports, storyMode, story)
    if (!story && !freeformCanvas) BindRelatedWait(ui, actions.navigation)
    val playerViewRef by ui.playerViewRef
    BindVideoFrameCapture(playerViewRef)
    val externalChapterStrip = !fullscreen && !presentation.pictureInPicture &&
        !freeformCanvas && !ui.fsAudioOnly.value && LocalInlineExternalChapterStrip.current
    val outputTarget by playback.videoOutputTarget.collectAsState()
    val effectiveOutputMode = resolveEffectiveVideoOutputMode(outputTarget?.mode, telemetry.dynamicRange)
    val blurRegistry = rememberVideoSurfaceBlurRegistry(
        output = playerViewRef,
        enabled = effectiveOutputMode == PlaybackVideoOutputMode.Standard && !presentation.pictureInPicture && !ui.fsAudioOnly.value && !freeformCanvas,
    )
    val bgModifier = if (isUsingPinnedPortraitOutput(presentation.pictureInPicture)) Modifier else Modifier.background(Color.Black)
    CompositionLocalProvider(LocalVideoSurfaceBlurRegistry provides blurRegistry) {
        Box(
            modifier = modifier
                .then(bgModifier)
                .onGloballyPositioned { ui.danmakuHit.coordinates = it }
                .then(
                    if (story || freeformCanvas) Modifier else playerInteractionModifier(
                        playback, ui, fullscreen, ports.page, ports.gestures, onToggleFullscreen,
                        presentation.fullscreenInfo.chapters, sponsor.segments,
                    ) { fromMs, toMs -> onPlayerRewindSeek(ui, fullscreenInfo, actions, fromMs, toMs) },
                ),
        ) {
            VideoPlayerSurfaceBox(
                playback, media, presentation, ui, danmakuVisible && !freeformCanvas, btLatencyMs,
                if (freeformCanvas) null else sponsor.prompt, ports, externalChapterStrip,
            ) { segment ->
                playback.seekTo(segment.endMs)
                sponsor.dismiss(segment)
            }

            // 自动跳过：进入片段即跳到结尾；不写 dismissed，用户拖回片段时会再次生效。
            val autoSkip = sponsor.autoSkip
            LaunchedEffect(autoSkip) {
                autoSkip?.let { playback.seekTo(it.endMs) }
            }

            // 新视频/分 P 首帧未出来时保持黑屏加载，不再先闪一下封面；
            // 换 CDN 和清晰度仍由播放器保留上一帧。

            BindPlayerOverlayBackHandling(ui, fullscreen && !freeformCanvas)

            val fsActions = ports.fullscreenActions
            if (story) {
                val ended by observed.ended
                LaunchedEffect(ended) { if (ended) playback.seekToAndPlay(0L) }
            }
            if (freeformCanvas) {
                PlayerFreeformContent(
                    playing = playing, positionMs = positionMs, durationMs = durationMs, bufferedMs = bufferedMs,
                    presentation = presentation, ui = ui, sponsor = sponsor, ports = ports, fsActions = fsActions,
                )
                return@Box
            }
            VideoPlayerStandardOverlays(
                playback, observed, media, presentation, actions, ui,
                danmakuVisible, sponsor, ports, continuing, story,
            )
        }
    }
}

@Composable
private fun BindVideoFrameCapture(output: com.aritxonly.bdfun.feature.video.presentation.VideoOutput?) {
    val registerFrameCapture = LocalVideoFrameCapture.current
    DisposableEffect(registerFrameCapture, output) {
        registerFrameCapture(if (output != null) ({ output.captureFrame(1280) }) else null)
        onDispose { registerFrameCapture(null) }
    }
}

@Composable
private fun VideoPlayerSurfaceBox(
    playback: VideoPlaybackPlatform,
    media: VideoMediaInput,
    presentation: VideoPlayerPresentation,
    ui: VideoPlayerUiStateHolder,
    danmakuVisible: Boolean,
    btLatencyMs: Int,
    sponsor: com.aritxonly.bdfun.core.model.video.SponsorSegment?,
    ports: PlayerRenderPorts,
    externalChapterStrip: Boolean,
    onSkip: (com.aritxonly.bdfun.core.model.video.SponsorSegment) -> Unit,
) {
    // 固定节点只调 bottom padding，避免拆建 PlayerSurface / SurfaceView 导致黑屏闪烁。
    Box(Modifier.fillMaxSize().padding(bottom = if (externalChapterStrip) 26.dp else 0.dp)) {
        PlayerSurface(
            playback, media, presentation, ui, danmakuVisible, btLatencyMs, sponsor,
            picture = ports.picture, slots = ports.surface, onSkip = onSkip,
        )
    }
}

@Composable
private fun BoxScope.PlayerFreeformContent(
    playing: Boolean,
    positionMs: Long,
    durationMs: Long,
    bufferedMs: Long,
    presentation: VideoPlayerPresentation,
    ui: VideoPlayerUiStateHolder,
    sponsor: PlayerSponsorPresentation,
    ports: PlayerRenderPorts,
    fsActions: FullscreenActions,
) {
    PlayerStatusOverlays(ui, false, ports.picture.playIcon, ports.feedback.buffering, ports.picture.accentColor)
    HyperFreeformOverlay(
        freeform = presentation.freeform,
        transport = HyperFreeformTransport(playing, positionMs, durationMs, bufferedMs),
        accentColor = ports.picture.accentColor,
        playIcon = ports.picture.playIcon,
        chapters = presentation.fullscreenInfo.chapters,
        sponsorSegments = sponsor.segments,
        onPlayPause = fsActions.onPlayPause,
        onSeek = fsActions.onSeek,
    )
}

@Composable
private fun BoxScope.VideoPlayerStandardOverlays(
    playback: VideoPlaybackPlatform,
    observed: PlayerObservedStateHolder,
    media: VideoMediaInput,
    presentation: VideoPlayerPresentation,
    actions: VideoPlayerActions,
    ui: VideoPlayerUiStateHolder,
    danmakuVisible: Boolean,
    sponsor: PlayerSponsorPresentation,
    ports: PlayerRenderPorts,
    continuing: Boolean,
    story: Boolean,
) {
    val fsActions = ports.fullscreenActions
    val fullscreen = presentation.fullscreen
    val playing by observed.playing
    val positionMs by observed.positionMs
    val durationMs by observed.durationMs
    val bufferedMs by observed.bufferedMs
    val heatmap = remember(media.danmaku, durationMs) {
        com.aritxonly.bdfun.core.domain.buildDanmakuHeatmap(media.danmaku, durationMs)
    }
    val availableAudio = remember(media.info, playback.supportsDolbyAudio) {
        com.aritxonly.bdfun.core.domain.availableAudioPreferences(media.info, playback.supportsDolbyAudio)
    }
    if (!story && !continuing && PlayerEndState(playback, observed, media, presentation, actions.navigation, ui, ports)) return
    val audioOnly by ui.fsAudioOnly
    val listenUi = LocalAudioListenUi.current
    if (audioOnly && !presentation.pictureInPicture) {
        AudioModeBackdropOverlay(presentation.fullscreenInfo.cover, playing, fullscreen, ports.fullscreenVisuals().slots)
    }
    PlayerStatusOverlays(ui, fullscreen, ports.picture.playIcon, ports.feedback.buffering, ports.picture.accentColor)
    PlayerZoomResetOverlay(ui, fullscreen, ports.picture.accentColor)
    androidx.compose.runtime.CompositionLocalProvider(LocalPortraitActions provides actions) {
        PlayerFullscreenOverlay(
            media, presentation, ui, fsActions, playing, positionMs, durationMs, bufferedMs, ports,
            FullscreenOverlayExtras(
                sponsorSegments = sponsor.segments,
                heatmap = heatmap,
                availableAudioPreferences = availableAudio,
                actualQualityLabel = actualPlaybackQualityLabel(media.info, observed.videoTrack.value),
            ),
        )
    }
    if (!story && !audioOnly) PlayerLockOverlay(ui, fullscreen, ports.page)
    PlayerScrubOverlay(ui, fullscreen, positionMs, durationMs, bufferedMs,
        presentation.fullscreenInfo.chapters, ports.picture.accentColor, sponsor.segments, heatmap)
    if (!audioOnly && !presentation.pictureInPicture) {
        PlayerSeekFeedback(
            ui = ui,
            fullscreen = fullscreen,
            durationMs = durationMs,
            chapters = presentation.fullscreenInfo.chapters,
            thumbnail = ports.feedback.seekThumbnail,
            filmstrip = ports.feedback.seekFilmstrip,
            accentColor = ports.picture.accentColor,
        )
    }
    VideoPlayerAuxOverlays(playback, observed, media, presentation, actions, ui, ports, playing, positionMs, story)
    PlayerInlineControls(playback, observed, presentation, actions, fsActions, ui, ports, sponsor.segments, heatmap)
    PlayerManualPlayOverlay(observed, presentation, ui, story, ports.picture.playIcon, fsActions.onPlayPause)
    PlayerInlineAudio(playback, observed, presentation, fsActions, ui, ports)
    PlayerDanmakuInputOverlay(fullscreen, media.danmaku, ui, ports.danmakuComposer)
    ports.inlineMore()
    if (!fullscreen && !presentation.pictureInPicture) {
        HalfScreenAudioListenOverlays(
            media, presentation, ui, listenUi, playing, danmakuVisible, ports, fsActions,
        )
    }
    if (!presentation.pictureInPicture) ports.danmakuOverlays(this, danmakuVisible)
    if (!story) FullscreenRecommendations(media, presentation, actions.navigation, ui, ports)
}

@Composable
private fun BoxScope.VideoPlayerAuxOverlays(
    playback: VideoPlaybackPlatform,
    observed: PlayerObservedStateHolder,
    media: VideoMediaInput,
    presentation: VideoPlayerPresentation,
    actions: VideoPlayerActions,
    ui: VideoPlayerUiStateHolder,
    ports: PlayerRenderPorts,
    playing: Boolean,
    positionMs: Long,
    story: Boolean,
) {
    val fullscreen = presentation.fullscreen
    val subtitleAspectRatio = aspectRatioOf(observed.videoWidth.value, observed.videoHeight.value)
    BindRewindSubtitleLifecycle(
        ui = ui,
        mediaKey = "${media.bvid}_${media.danmakuCid}",
        positionMs = positionMs,
        onSelectSubtitle = actions.transport.onSubtitleSelected,
    )
    val hasChapters = presentation.fullscreenInfo.chapters.isNotEmpty() && ports.picture.chapterProgressAlwaysVisible
    if (com.aritxonly.bdfun.core.domain.shouldShowSubtitlesInPlayer(
            presentation.pictureInPicture,
            ports.picture.pipSubtitles,
        )
    ) {
        PlayerSubtitleLayer(presentation.fullscreenInfo, fullscreen, ui, positionMs, subtitleAspectRatio,
            playback, playing, story, hasChapters, Modifier.zIndex(10.5f))
    }
    PlayerStatsOverlay(
        visible = ui.statsBridge.statsVisible.value && !presentation.pictureInPicture,
        fullscreen = fullscreen,
        playback = playback,
        bvid = media.bvid,
        cid = media.danmakuCid,
        qualityLabel = presentation.fullscreenInfo.qualityLabel,
        onClose = { ui.statsBridge.statsVisible.value = false },
        surfaceJankProvider = { ui.playerViewRef.value?.surfaceJankSnapshot() },
    )
}

private fun onPlayerRewindSeek(
    ui: VideoPlayerUiStateHolder,
    fullscreenInfo: FullscreenPlayerInfo,
    actions: VideoPlayerActions,
    fromMs: Long,
    toMs: Long,
) = triggerRewindSubtitleIfNeeded(
    ui = ui,
    fromPositionMs = fromMs,
    toPositionMs = toMs,
    subtitles = fullscreenInfo.subtitles,
    selectedSubtitle = fullscreenInfo.selectedSubtitle,
    onSelectSubtitle = actions.transport.onSubtitleSelected,
)

/** 给竖屏模式头像页上的播放器挂上长按加速；加速本身只在画面区域生效。 */
@Composable
private fun rememberStoryBoostActions(
    playback: VideoPlaybackPlatform, ui: VideoPlayerUiStateHolder, ports: PlayerRenderPorts,
    mode: PortraitMode?, story: Boolean,
): StoryBoostActions {
    val context = LocalContext.current
    val boost = remember(playback, ui, ports.page, ports.gestures) {
        PlayerBoostController(context, playback, ui, ports.page, ports.gestures, hideControls = false)
    }
    val storyBoost = remember(boost, ports.gestures) {
        StoryBoostActions(boost::start, boost::end, { ports.gestures.boostSwipeEnabled() }, boost::adjust)
    }
    SideEffect {
        when {
            story -> mode?.boostActions = storyBoost
            mode?.boostActions === storyBoost -> mode?.boostActions = null
        }
    }
    return storyBoost
}

@Composable
private fun BindPlayerOverlayBackHandling(ui: VideoPlayerUiStateHolder, fullscreen: Boolean) {
    val controlsVisible by ui.controlsVisible
    var qualityMenu by ui.qualityMenu
    var speedMenu by ui.speedMenu
    var fsLocked by ui.fsLocked
    var fsPanel by ui.fsPanel
    var fsInputOpen by ui.fsInputOpen
    val backScope = rememberCoroutineScope()
    // 控件隐藏时画质/倍速面板一起收回（之前画质面板会一直挂着）
    LaunchedEffect(controlsVisible) {
        if (!controlsVisible) {
            qualityMenu = false
            speedMenu = false
        }
    }
    LaunchedEffect(fsPanel) {
        if (fsPanel != FullscreenPanel.None) ui.fsPanelBackProgress.floatValue = 0f
    }

    BackHandler(enabled = fullscreen && fsLocked) {
        // 锁屏时返回键只解锁，不退出全屏。
        fsLocked = false
    }

    val panelBackEnabled = fullscreen && (fsPanel != FullscreenPanel.None || fsInputOpen)
    val predictiveBack = com.aritxonly.teakui.theme.LocalTeakPredictiveBackEnabled.current
    if (predictiveBack) {
        PredictiveBackHandler(enabled = panelBackEnabled) { events ->
            try {
                events.collect { event ->
                    if (!fsInputOpen) ui.fsPanelBackProgress.floatValue = event.progress.coerceIn(0f, 1f)
                }
                if (fsInputOpen) fsInputOpen = false else fsPanel = FullscreenPanel.None
            } catch (cancelled: CancellationException) {
                backScope.launch {
                    val start = ui.fsPanelBackProgress.floatValue
                    if (start > 0f) {
                        animate(start, 0f, animationSpec = spring(dampingRatio = 0.85f, stiffness = 420f)) { v, _ ->
                            ui.fsPanelBackProgress.floatValue = v
                        }
                        ui.fsPanelBackProgress.floatValue = 0f
                    }
                }
                throw cancelled
            }
        }
    } else {
        androidx.activity.compose.BackHandler(enabled = panelBackEnabled) {
            if (fsInputOpen) fsInputOpen = false else fsPanel = FullscreenPanel.None
        }
    }

}

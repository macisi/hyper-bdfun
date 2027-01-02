package com.aritxonly.bdfun.ui

import com.aritxonly.bdfun.core.model.video.SponsorSegment
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import com.aritxonly.bdfun.core.domain.PlaybackAudioPreference
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex

internal data class FullscreenOverlayExtras(
    val sponsorSegments: List<SponsorSegment> = emptyList(),
    val heatmap: List<Float> = emptyList(),
    val availableAudioPreferences: List<PlaybackAudioPreference> = emptyList(),
    val actualQualityLabel: String? = null,
)

@Composable
internal fun PlayerFullscreenOverlay(
    media: VideoMediaInput,
    presentation: VideoPlayerPresentation,
    ui: VideoPlayerUiStateHolder,
    fsActions: FullscreenActions,
    playing: Boolean, positionMs: Long, durationMs: Long, bufferedMs: Long, ports: PlayerRenderPorts,
    extras: FullscreenOverlayExtras = FullscreenOverlayExtras(),
) {
    val PlayerUiState = ports.page
    val fullscreen = presentation.fullscreen
    val pictureInPicture = presentation.pictureInPicture
    val fullscreenInfo = presentation.fullscreenInfo
    var controlsVisible by ui.controlsVisible
    var fsInputOpen by ui.fsInputOpen
    var fsPanel by ui.fsPanel
    var fsScrubbing by ui.fsScrubbing
    var fsSeekLook by ui.fsSeekLook
    var fsBarPreviewMs by ui.fsBarPreviewMs
    val fsAudioOnly by ui.fsAudioOnly
    // 听视频模式关掉了视频轨，全屏界面不再只是"控件"，它就是画面本身：
    // 控件自动隐藏 / 进出全屏时不能把它一起藏掉，否则整屏全黑。
    androidx.compose.runtime.SideEffect {
        if (!fullscreen || pictureInPicture || fsAudioOnly) ui.fsPanelTransitionVisible.value = false
        else if (fsPanel != FullscreenPanel.None) ui.fsPanelTransitionVisible.value = true
    }
    val mode = LocalPortraitMode.current
    val story = mode?.active == true
    if (story) {
        val ready = LocalPortraitSlot.current?.frame != null || !ui.showBuffering.value
        val buffered = bufferedMs - positionMs >= 3000L || (durationMs > 0 && bufferedMs >= durationMs - 250L)
        androidx.compose.runtime.SideEffect {
            mode.blocked = fsPanel != FullscreenPanel.None || fsInputOpen || fsScrubbing || fsAudioOnly; mode.bufferReady = ready && buffered
        }
    }
    val chromeVisible = rememberFullscreenChromeVisible(fullscreen, controlsVisible, story, fsAudioOnly)
    val controlsAlpha = if (chromeVisible && !pictureInPicture) 1f else 0f
    if (fullscreen && !pictureInPicture) {
        val chrome = ports.fullscreenVisuals()
        val confirmedQualityId = fullscreenInfo.media.confirmedQualityId
        val quality = remember(media, confirmedQualityId, chrome.viewerVip, extras.actualQualityLabel) {
            videoQualitySelection(media, confirmedQualityId, chrome.viewerVip, extras.actualQualityLabel)
        }
        val portrait = androidx.compose.ui.platform.LocalConfiguration.current.orientation ==
            android.content.res.Configuration.ORIENTATION_PORTRAIT
        if (chrome.chapterProgressAlwaysVisible && fullscreenInfo.chapters.isNotEmpty()) {
            PlayerChapterProgressOverlay(ui, fullscreenInfo, positionMs, durationMs, portrait, chromeVisible, fsActions.onSeek)
        }
        val listenUi = LocalAudioListenUi.current
        val audioPreference = LocalPlayerSourceCoordinator.current?.state?.collectAsState()?.value?.audioPreference
            ?: PlaybackAudioPreference.Auto
        val playbackSnapshot = fullscreenPlaybackProjection(
            media, presentation.fullscreenInfo, ui, playing, positionMs, durationMs, bufferedMs, chrome, quality, story,
            FullscreenProjectionExtras(
                extras.sponsorSegments, extras.heatmap, extras.availableAudioPreferences, listenUi, audioPreference,
            ),
        )
        FullscreenChromeOverlayHost(
            fullscreenInfo, playbackSnapshot, fsActions, ui, chrome, portrait, positionMs, chromeVisible, controlsAlpha,
            onHidePageControls = { PlayerUiState.controlsVisible = false },
        )
    }
}

@Composable
private fun rememberFullscreenChromeVisible(
    fullscreen: Boolean, controlsVisible: Boolean, story: Boolean, fsAudioOnly: Boolean,
): Boolean {
    // 进入全屏首帧 inline 的 controlsVisible 可能还是 true；等它被重置后再允许
    // 全屏控件跟随手动点击显示，避免过渡第一帧把全屏控件闪出来。
    var ready by androidx.compose.runtime.remember(fullscreen) {
        androidx.compose.runtime.mutableStateOf(!fullscreen)
    }
    androidx.compose.runtime.LaunchedEffect(fullscreen, controlsVisible) {
        if (fullscreen && (story || !controlsVisible)) ready = true
    }
    return story || (controlsVisible && ready) || fsAudioOnly
}

@Composable
private fun PlayerChapterProgressOverlay(
    ui: VideoPlayerUiStateHolder, info: FullscreenPlayerInfo, positionMs: Long, durationMs: Long,
    portrait: Boolean, chromeVisible: Boolean, onSelect: (Long) -> Unit,
) {
    val panelClosed = ui.fsPanel.value == FullscreenPanel.None
    val panelExiting = panelClosed && ui.fsPanelTransitionVisible.value && !ui.fsAudioOnly.value
    val visible = panelClosed && (!chromeVisible || panelExiting) && !ui.fsScrubbing.value &&
        !ui.fsInputOpen.value && ui.recommendationDrawer.fraction == 0f && durationMs > 0L
    val enter = if (panelExiting && com.aritxonly.teakui.chrome.TeakMotion.enabled) {
        slideInVertically(tween(180, easing = LinearOutSlowInEasing)) { it }
    } else EnterTransition.None
    Box(Modifier.fillMaxSize().zIndex(if (panelExiting) 9f else 12f).clipToBounds()) {
        AnimatedVisibility(visible, modifier = Modifier.align(Alignment.BottomCenter), enter = enter, exit = ExitTransition.None) {
            AlwaysVisibleChapterProgress(info.chapters, positionMs, durationMs, Modifier, onSelect)
        }
    }
}

private data class FullscreenProjectionExtras(
    val sponsorSegments: List<SponsorSegment> = emptyList(),
    val heatmap: List<Float> = emptyList(),
    val availableAudioPreferences: List<PlaybackAudioPreference> = emptyList(),
    val listenUi: AudioListenUi = AudioListenUi(),
    val audioPreference: PlaybackAudioPreference = PlaybackAudioPreference.Auto,
)

private fun fullscreenPlaybackProjection(
    media: VideoMediaInput, fullscreenInfo: FullscreenPlayerInfo, ui: VideoPlayerUiStateHolder,
    playing: Boolean, positionMs: Long, durationMs: Long, bufferedMs: Long,
    settings: PlayerFullscreenVisuals,
    qualitySelection: VideoQualitySelection, story: Boolean,
    extras: FullscreenProjectionExtras = FullscreenProjectionExtras(),
): FullscreenPlaybackState {
    val info = media.info
    val quality = media.quality
    val autoQuality = media.autoQuality
    val controlsVisible = story || ui.controlsVisible.value
    val seekPreviewMs by ui.seekPreviewMs
    val speed by ui.speed
    val fsAutoPlayNext by ui.fsAutoPlayNext
    val fsLoopMode by ui.fsLoopMode
    val fsMirror by ui.fsMirror
    val fsResizeMode by ui.fsResizeMode
    val fsColorAssist by ui.fsColorAssist
    val fsAudioOnly by ui.fsAudioOnly
    val fsSleepAt by ui.fsSleepAt
    val fsSeekLook by ui.fsSeekLook
    val fsScrubbing by ui.fsScrubbing
    val modeInput = ui.toListenModeInput()
    val scopeLabel = resolveAudioScopeLabel(
        modeInput, fullscreenInfo, media.bvid, extras.listenUi.queueState, extras.listenUi.explicitSelection,
    )
    return FullscreenPlaybackState(
        qualitySelection = qualitySelection,
        audioTrackInfo = ui.audioTrackInfo.value,
        audioPreference = extras.audioPreference,
        availableAudioPreferences = extras.availableAudioPreferences,
        statsVisible = ui.statsBridge.statsVisible.value,
        listenPlayMode = ListenPlayModeControl(ui.currentListenPlayMode(), scopeLabel, modeInput) { ui.cycleListenPlayMode() },
        listenUi = extras.listenUi,
        chapterProgress = FullscreenChapterProgress(settings.chapterProgressAlwaysVisible, settings.onChapterProgressAlwaysVisibleChanged),
        pipSubtitles = FullscreenPipSubtitles(settings.pipSubtitles, settings.onPipSubtitlesChanged),
        transport = FullscreenTransport(
            playing = playing,
            positionMs = if (controlsVisible) {
                    if (seekPreviewMs >= 0L) seekPreviewMs else positionMs
                } else {
                    0L
                },
            durationMs = if (controlsVisible) durationMs else 0L,
            bufferedMs = if (controlsVisible) bufferedMs else 0L,
            speed = speed,
            seekLook = if (controlsVisible) fsSeekLook else 0f,
            scrubbing = controlsVisible && fsScrubbing,
            sponsorSegments = extras.sponsorSegments,
            heatmap = extras.heatmap,
        ),
        options = FullscreenPlaybackOptions(
            qualities = info?.qualities.orEmpty(),
            qualityId = quality?.id ?: 0,
            autoQuality = autoQuality,
            danmakuEnabled = settings.danmakuOn,
            autoPlayNext = fsAutoPlayNext,
            loopMode = fsLoopMode,
            mirror = fsMirror,
            resizeMode = fsResizeMode,
            colorAssist = fsColorAssist,
            audioOnly = fsAudioOnly,
            sleepAtMs = fsSleepAt,
            backgroundPlay = settings.backgroundPlay,
        ),
    )
}

@Composable
internal fun BoxScope.PlayerLockOverlay(ui: VideoPlayerUiStateHolder, fullscreen: Boolean, page: PlayerPageHost) {
    val PlayerUiState = page
    var fsLocked by ui.fsLocked
    var fsLockHint by ui.fsLockHint
    LaunchedEffect(fsLockHint) {
        if (fsLockHint) {
            kotlinx.coroutines.delay(3_000L)
            fsLockHint = false
        }
    }
    var controlsVisible by ui.controlsVisible
    var fsPanel by ui.fsPanel
    var fsInputOpen by ui.fsInputOpen
    var qualityMenu by ui.qualityMenu
    var speedMenu by ui.speedMenu
    // 全屏锁：未锁定时跟控件一起出现；锁定后点画面才短暂显示锁图标。
    if (fullscreen && fsLocked) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .zIndex(15f)
                .pointerInput(Unit) {
                    detectTapGestures {
                        fsLockHint = true
                    }
                },
        )
    }
    if (fullscreen && ((fsLocked && fsLockHint) ||
            (!fsLocked && controlsVisible && fsPanel == FullscreenPanel.None && !ui.fsPanelTransitionVisible.value && !fsInputOpen))
    ) {
        Box(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 10.dp)
                .size(50.dp)
                .zIndex(20f)
                .graphicsLayer { alpha = recommendationChromeOpacity(ui.recommendationDrawer.fraction) }
                .clickable(interactionSource = null, indication = null) {
                    fsLocked = !fsLocked
                    fsLockHint = false
                    if (fsLocked) {
                        controlsVisible = false
                        PlayerUiState.controlsVisible = false
                        fsPanel = FullscreenPanel.None
                        fsInputOpen = false
                        qualityMenu = false
                        speedMenu = false
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            Box(
                Modifier
                    .size(44.dp)
                    .videoSurfaceBlurRegion(cornerRadius = 22.dp, blurRadius = 16.dp)
                    .background(Color.Black.copy(alpha = 0.50f), CircleShape),
                contentAlignment = Alignment.Center,
            ) { LockGlyph(locked = fsLocked) }
        }
    }
}

@Composable
internal fun BoxScope.PlayerScrubOverlay(
    ui: VideoPlayerUiStateHolder, fullscreen: Boolean,
    positionMs: Long, durationMs: Long, bufferedMs: Long,
    chapters: List<com.aritxonly.bdfun.core.model.video.VideoChapter>,
    accentColor: Color,
    sponsorSegments: List<SponsorSegment> = emptyList(),
    heatmap: List<Float> = emptyList(),
) {
    val fsScrubbing by ui.fsScrubbing
    val fsBarPreviewMs by ui.fsBarPreviewMs
    val seekPreviewMs by ui.seekPreviewMs
    val fsSeekLook by ui.fsSeekLook
    if (fullscreen && fsScrubbing) {
        val portrait = androidx.compose.ui.platform.LocalConfiguration.current.orientation ==
            android.content.res.Configuration.ORIENTATION_PORTRAIT
        Box(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(if (portrait) 138.dp else 105.dp)
                .zIndex(11f)
                .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.72f)))),
        )
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(
                    start = if (portrait) 24.dp else 52.dp,
                    end = if (portrait) 14.dp else 42.dp,
                    bottom = if (portrait) 82.dp else 52.dp,
                )
                .zIndex(11f),
        ) {
            FullscreenSeekBar(
                positionMs = when {
                    fsBarPreviewMs >= 0L -> fsBarPreviewMs
                    seekPreviewMs >= 0L -> seekPreviewMs
                    else -> positionMs
                },
                durationMs = durationMs,
                bufferedMs = bufferedMs,
                onSeek = {},
                modifier = Modifier.fillMaxWidth(),
                externalPressed = true,
                externalLook = fsSeekLook,
                chapters = chapters,
                accentColor = accentColor,
                sponsorSegments = sponsorSegments,
                heatmap = SeekHeatmapDisplay(heatmap),
            )
        }
    }
}

@Composable
internal fun PlayerSubtitleLayer(
    fullscreenInfo: FullscreenPlayerInfo, fullscreen: Boolean,
    ui: VideoPlayerUiStateHolder, positionMs: Long,
    videoAspectRatio: Float? = null,
    playback: com.aritxonly.bdfun.core.application.PlaybackController? = null,
    playing: Boolean = false,
    storyMode: Boolean = false,
    hasChapterBar: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val fsAudioOnly by ui.fsAudioOnly
    val fsSubtitlesOn by ui.fsSubtitlesOn
    val rewindWindow by ui.rewindSubtitleWindow
    val rewindAutoSelected by ui.rewindSubtitleAutoSelected
    val fsPanel by ui.fsPanel
    val controlsVisible by ui.controlsVisible
    val cues = fullscreenInfo.subtitleCues
    // 独立 120ms 轻时钟读取实时位置，避免依赖 1Hz 全局状态刷新导致字幕延迟或漏短句。
    val livePos = androidx.compose.runtime.remember { androidx.compose.runtime.mutableLongStateOf(positionMs) }
    androidx.compose.runtime.LaunchedEffect(positionMs, playing, cues) {
        livePos.longValue = positionMs
    }
    androidx.compose.runtime.LaunchedEffect(playback, playing, cues) {
        if (playback == null || !playing || cues.isEmpty()) return@LaunchedEffect
        while (true) {
            livePos.longValue = playback.currentPositionMs()
            kotlinx.coroutines.delay(120L)
        }
    }
    val effectivePos = if (playback != null && playing && cues.isNotEmpty()) livePos.longValue else positionMs
    val rewindActive = rewindWindow?.isActiveAt(effectivePos) == true
    val normalVisible = fsSubtitlesOn && fullscreenInfo.selectedSubtitle != null
    // 字幕层：控件自动隐藏后仍然保留当前句，回退窗口内临时拉起并在结束后渐隐收起。
    if (!fsAudioOnly && (normalVisible || (rewindAutoSelected && rewindActive)) && fsPanel == FullscreenPanel.None) {
        androidx.compose.foundation.layout.BoxWithConstraints(
            modifier = modifier.fillMaxSize(),
            contentAlignment = Alignment.BottomCenter,
        ) {
            val insets = com.aritxonly.bdfun.core.domain.resolveLetterboxOverlayInsets(
                containerWidthDp = maxWidth.value,
                containerHeightDp = maxHeight.value,
                videoAspectRatio = videoAspectRatio ?: (16f / 9f),
                fullscreen = fullscreen,
                controlsVisible = controlsVisible,
                subtitleGuard = true,
                hasChapterBar = hasChapterBar,
                storyMode = storyMode,
                portraitFullscreenControls = fullscreen && maxHeight > maxWidth,
            )
            RewindSubtitleOverlay(
                cues = cues,
                positionMs = effectivePos,
                bottomPadding = insets.subtitleBottomPaddingDp.dp,
                normalVisible = normalVisible,
                rewindActive = rewindActive,
                rewindAutoSelected = rewindAutoSelected,
                compact = !fullscreen || maxWidth < 500.dp,
                isAi = fullscreenInfo.selectedSubtitle?.isAi == true,
            )
        }
    }
}

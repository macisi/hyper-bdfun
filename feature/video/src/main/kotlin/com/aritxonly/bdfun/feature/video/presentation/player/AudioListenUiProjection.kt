package com.aritxonly.bdfun.ui

import android.widget.Toast
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aritxonly.bdfun.core.application.PlaybackQueueState
import com.aritxonly.bdfun.core.domain.resolveNextQueueIndex
import com.aritxonly.bdfun.core.domain.resolvePreviousQueueIndex
import com.aritxonly.bdfun.core.model.video.VideoItem
import com.aritxonly.bdfun.core.model.video.VideoPage
import kotlinx.coroutines.flow.StateFlow

/** 在 VideoPlayerEntry 作用域内向下传递听歌 UI 状态，避免跨越 12 参数限制。 */
val LocalAudioListenUi = compositionLocalOf { AudioListenUi() }

@Composable
internal fun rememberAudioListenUi(
    ui: VideoPlayerUiStateHolder,
    fullscreen: Boolean,
    queue: StateFlow<PlaybackQueueState>,
    listen: PlayerListenPorts,
    onOpenQueueVideo: (VideoItem) -> Unit,
): AudioListenUi {
    val sleepTimer by listen.sleepTimer.state.collectAsStateWithLifecycle()
    val queueState by queue.collectAsStateWithLifecycle()
    val coverStyle by listen.visuals.coverStyle.collectAsStateWithLifecycle()
    LaunchedEffect(fullscreen) {
        ui.audioQueueDrawerOpen.value = false
        ui.audioSleepTimerOpen.value = false
    }
    val queueDrawerOpen = if (fullscreen) ui.fsPanel.value == FullscreenPanel.AudioQueue else ui.audioQueueDrawerOpen.value
    val sleepTimerSheetOpen = if (fullscreen) ui.fsPanel.value == FullscreenPanel.SleepTimer else ui.audioSleepTimerOpen.value
    return AudioListenUi(
        sleepTimer = sleepTimer,
        queueState = queueState,
        coverStyle = coverStyle,
        vinylMotion = ui.vinylMotion,
        muxedOnlyFallback = ui.audioMuxedOnlyFallback.value,
        queueDrawerOpen = queueDrawerOpen,
        sleepTimerSheetOpen = sleepTimerSheetOpen,
        onQueueDrawerOpenChanged = { open ->
            if (fullscreen) {
                ui.fsPanel.value = if (open) FullscreenPanel.AudioQueue else FullscreenPanel.None
            } else {
                ui.audioQueueDrawerOpen.value = open
            }
        },
        onSleepTimerSheetOpenChanged = { open ->
            if (fullscreen) {
                ui.fsPanel.value = if (open) FullscreenPanel.SleepTimer else FullscreenPanel.None
            } else {
                ui.audioSleepTimerOpen.value = open
            }
        },
        listenPorts = listen,
        onOpenQueueVideo = onOpenQueueVideo,
    )
}

@Composable
internal fun AudioListenOverlaysHost(
    listenUi: AudioListenUi,
    info: FullscreenPlayerInfo,
    playback: FullscreenPlaybackState,
    accentColor: Color,
    coverSlot: @Composable (String, Modifier) -> Unit,
    onPageSelected: (VideoPage) -> Unit,
    maxSheetHeight: Dp? = null,
) {
    val context = LocalContext.current
    AudioQueueDrawerOverlay(
        visible = listenUi.queueDrawerOpen,
        info = info,
        playback = playback,
        accentColor = accentColor,
        coverSlot = coverSlot,
        drawerActions = AudioQueueDrawerActions(
            listen = listenUi.listenPorts,
            onPageSelected = onPageSelected,
            onOpenVideo = listenUi.onOpenQueueVideo,
            onToast = { msg -> Toast.makeText(context, msg, Toast.LENGTH_SHORT).show() },
            onDismiss = { listenUi.onQueueDrawerOpenChanged(false) },
        ),
        maxSheetHeight = maxSheetHeight,
    )
    AudioSleepTimerSheet(
        visible = listenUi.sleepTimerSheetOpen,
        sleepTimer = listenUi.sleepTimer,
        port = listenUi.listenPorts.sleepTimer,
        accentColor = accentColor,
        onDismiss = { listenUi.onSleepTimerSheetOpenChanged(false) },
        maxBodyHeight = maxSheetHeight,
    )
}

@Composable
internal fun AudioModeBackdropOverlay(
    cover: String,
    playing: Boolean,
    fullscreen: Boolean,
    slots: FullscreenChromeSlots,
) {
    val ambientPalette = slots.ambientPalette(cover)
    AudioBackdropLayer(
        cover = cover,
        image = slots.backdrop,
        playing = playing,
        palette = ambientPalette,
        alpha = if (fullscreen) 0.55f else 0.42f,
        topAlpha = if (fullscreen) 0.25f else 0.20f,
        bottomAlpha = if (fullscreen) 0.90f else 0.86f,
    )
}

@Composable
internal fun HalfScreenAudioListenOverlays(
    media: VideoMediaInput,
    presentation: VideoPlayerPresentation,
    ui: VideoPlayerUiStateHolder,
    listenUi: AudioListenUi,
    playing: Boolean,
    danmakuVisible: Boolean,
    ports: PlayerRenderPorts,
    fsActions: FullscreenActions,
) {
    val playbackSnapshot = FullscreenPlaybackState(
        transport = FullscreenTransport(playing, 0L, 0L, 0L, ui.speed.floatValue),
        options = FullscreenPlaybackOptions(
            qualities = media.info?.qualities.orEmpty(),
            qualityId = media.quality?.id ?: 0,
            autoQuality = media.autoQuality,
            danmakuEnabled = danmakuVisible,
            autoPlayNext = ui.fsAutoPlayNext.value,
            loopMode = ui.fsLoopMode.intValue,
            mirror = ui.fsMirror.value,
            resizeMode = ui.fsResizeMode.intValue,
            colorAssist = ui.fsColorAssist.value,
            audioOnly = ui.fsAudioOnly.value,
            sleepAtMs = ui.fsSleepAt.longValue,
            backgroundPlay = false,
        ),
        listenPlayMode = ListenPlayModeControl(ui.currentListenPlayMode()) { ui.cycleListenPlayMode() },
        listenUi = listenUi,
    )
    AudioListenOverlaysHost(
        listenUi = listenUi,
        info = presentation.fullscreenInfo,
        playback = playbackSnapshot,
        accentColor = ports.picture.accentColor,
        coverSlot = ports.cover,
        onPageSelected = fsActions.onPageSelected,
        maxSheetHeight = ports.fullscreenVisuals().chapterSheetMaxHeight,
    )
}

@Composable
internal fun FullscreenChromeOverlayHost(
    fullscreenInfo: FullscreenPlayerInfo,
    playbackSnapshot: FullscreenPlaybackState,
    fsActions: FullscreenActions,
    ui: VideoPlayerUiStateHolder,
    chrome: PlayerFullscreenVisuals,
    portrait: Boolean,
    positionMs: Long,
    chromeVisible: Boolean,
    controlsAlpha: Float,
    onHidePageControls: () -> Unit,
) {
    var controlsVisible by ui.controlsVisible
    val fsInputOpen by ui.fsInputOpen
    var fsPanel by ui.fsPanel
    var fsScrubbing by ui.fsScrubbing
    var fsSeekLook by ui.fsSeekLook
    var fsBarPreviewMs by ui.fsBarPreviewMs
    CompositionLocalProvider(LocalFullscreenPanelBackProgress provides { ui.fsPanelBackProgress.floatValue }) {
        FullscreenPlayerChrome(
            info = fullscreenInfo,
            playback = playbackSnapshot,
            actions = fsActions,
            panel = fsPanel,
            onPanelChanged = { fsPanel = it },
            modifier = Modifier.fillMaxSize().zIndex(10f)
                .offset(x = if (chromeVisible && !fsInputOpen) 0.dp else 10_000.dp)
                .graphicsLayer {
                    val remaining = recommendationChromeOpacity(ui.recommendationDrawer.fraction)
                    alpha = if (fsInputOpen) 0f else controlsAlpha * remaining
                },
            scrubOnly = fsScrubbing,
            scrub = FullscreenScrubActions(
                onScrubStart = { ui.seekBaseMs.longValue = positionMs; fsScrubbing = true },
                onScrubEnd = { fsScrubbing = false; fsSeekLook = 0f },
                onScrubLook = { fsSeekLook = it },
                onScrubPreview = { fsBarPreviewMs = it },
                onScrubRatio = { ui.seekBarAnchorRatio.floatValue = it },
                onScrubCancelChanged = { ui.seekCancelArmed.value = it },
            ),
            appearance = chrome.appearance,
            slots = chrome.slots,
            portrait = portrait,
            onPanelHidden = {
                ui.fsPanelBackProgress.floatValue = 0f
                ui.fsPanelTransitionVisible.value = false
                if (!ui.fsAudioOnly.value) {
                    controlsVisible = false
                    onHidePageControls()
                }
            },
        )
    }
}

internal fun resolveAudioHasPrevious(
    info: FullscreenPlayerInfo,
    queueState: PlaybackQueueState,
    loopMode: Int,
): Boolean {
    val pageIndex = info.pages.indexOfFirst { it.cid == info.currentCid }
    if (pageIndex > 0) return true
    if (!queueState.autoContinue) return false
    return resolvePreviousQueueIndex(
        currentIndex = queueState.index,
        itemCount = queueState.items.size,
        loopList = loopMode == 2,
        shuffleEnabled = queueState.shuffleEnabled,
        shuffledOrder = queueState.shuffledOrder,
    ) != null
}

internal fun resolveAudioHasNext(
    info: FullscreenPlayerInfo,
    queueState: PlaybackQueueState,
    loopMode: Int,
): Boolean {
    val pageIndex = info.pages.indexOfFirst { it.cid == info.currentCid }
    if (pageIndex >= 0 && pageIndex < info.pages.lastIndex) return true
    if (!queueState.autoContinue) return false
    return resolveNextQueueIndex(
        currentIndex = queueState.index,
        itemCount = queueState.items.size,
        loopList = loopMode == 2,
        shuffleEnabled = queueState.shuffleEnabled,
        shuffledOrder = queueState.shuffledOrder,
    ) != null
}

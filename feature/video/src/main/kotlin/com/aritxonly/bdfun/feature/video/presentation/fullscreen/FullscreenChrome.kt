package com.aritxonly.bdfun.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import com.aritxonly.teakui.chrome.TeakMotion

@Composable
fun FullscreenPlayerChrome(
    info: FullscreenPlayerInfo,
    playback: FullscreenPlaybackState,
    actions: FullscreenActions,
    panel: FullscreenPanel,
    onPanelChanged: (FullscreenPanel) -> Unit,
    modifier: Modifier = Modifier,
    scrubOnly: Boolean = false,
    scrub: FullscreenScrubActions = FullscreenScrubActions({}, {}, {}, {}),
    onPanelHidden: () -> Unit = {},
    appearance: FullscreenAppearance,
    slots: FullscreenChromeSlots,
    portrait: Boolean = false,
) {
    val mode = LocalPortraitMode.current
    val sheetOpen = mode?.active == true && (mode.detailTab != null || LocalPortraitSheetHeight.current > 0f)
    val ui = rememberFullscreenPanelState(panel, onPanelHidden, restoreControlsOnClose = playback.audioOnly)
    val lastPanel by ui.lastPanel
    val panelVisible = lastPanel != FullscreenPanel.None
    val controlsOpacity = {
        if (scrubOnly) 0f else if (panelVisible) ui.shade.value.x else 1f
    }
    val panelOpacity = { if (panelVisible) ui.shade.value.y else 0f }
    Box(
        modifier = modifier.fillMaxSize().fullscreenPlayerShade(
            portrait, lastPanel, { if (mode?.active == true || playback.audioOnly) 0f else controlsOpacity() },
            { if (sheetOpen) 0f else panelOpacity() },
        ),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = controlsOpacity() },
        ) {
            if (playback.audioOnly) {
                FullscreenAudioChromeHost(info, playback, actions, Modifier.fillMaxSize(), appearance, slots)
            } else {
                FullscreenVideoControls(info, playback, actions, onPanelChanged, scrub, appearance, slots, portrait, mode, sheetOpen, panel)
            }
        }

        if (panelVisible) {
            FullscreenPanelHost(
                panel = lastPanel,
                info = info,
                playback = playback,
                actions = actions,
                onClose = { onPanelChanged(FullscreenPanel.None) },
                reveal = panelOpacity,
                accentColor = appearance.accentColor,
                danmakuSettings = slots.danmakuSettings,
                slots = slots,
                portrait = portrait,
            )
        }
    }
}

@Composable
private fun BoxScope.FullscreenVideoControls(
    info: FullscreenPlayerInfo,
    playback: FullscreenPlaybackState,
    actions: FullscreenActions,
    onPanelChanged: (FullscreenPanel) -> Unit,
    scrub: FullscreenScrubActions,
    appearance: FullscreenAppearance,
    slots: FullscreenChromeSlots,
    portrait: Boolean,
    mode: PortraitMode?,
    sheetOpen: Boolean,
    panel: FullscreenPanel,
) {
    if (mode != null && mode.active) {
        val visibility = androidx.compose.animation.core.animateFloatAsState(
            if (!sheetOpen && panel == FullscreenPanel.None) 1f else 0f,
            tween(160), label = "portraitControls",
        )
        Box(Modifier.fillMaxSize().graphicsLayer { alpha = visibility.value }) {
            PortraitChrome(info, playback, actions, onPanelChanged, scrub, appearance, slots, mode)
        }
        if (mode.detailTab != null) {
            Box(Modifier.fillMaxSize().clickable(interactionSource = null, indication = null) { mode.detailTab = null })
        }
        return
    }
    FullscreenChromeStatus(appearance, portrait, slots.deviceStatus)
    FullscreenHeader(info, actions, onPanelChanged, appearance, portrait, playback.danmakuEnabled)
    FullscreenAuthor(info, actions, appearance, slots, portrait)
    FullscreenTimeline(playback, actions, scrub, portrait, info.chapters,
        onOpenChapters = { onPanelChanged(FullscreenPanel.Chapters) },
        accentColor = appearance.accentColor,
        sponsorSegments = playback.sponsorSegments)
    FullscreenBottomControls(info, playback, actions, onPanelChanged, appearance, portrait)
}

internal val LocalFullscreenPanelBackProgress = compositionLocalOf<() -> Float> { { 0f } }


class FullscreenScrubActions(
    val onScrubStart: () -> Unit, val onScrubEnd: () -> Unit,
    val onScrubLook: (Float) -> Unit, val onScrubPreview: (Long) -> Unit,
    val onScrubRatio: (Float) -> Unit = {},
    val onScrubCancelChanged: (Boolean) -> Unit = {},
)

private class FullscreenPanelPresentationStateHolder(initial: FullscreenPanel) {
    val lastPanel = mutableStateOf(initial)
    val shade = Animatable(Offset(1f, 0f), Offset.VectorConverter)
}

@Composable
private fun rememberFullscreenPanelState(
    panel: FullscreenPanel,
    onPanelHidden: () -> Unit,
    restoreControlsOnClose: Boolean = false,
): FullscreenPanelPresentationStateHolder {
    val ui = remember { FullscreenPanelPresentationStateHolder(panel) }
    var lastPanel by ui.lastPanel
    val onHidden by rememberUpdatedState(onPanelHidden)
    val animate = TeakMotion.enabled
    LaunchedEffect(panel, animate) {
        val opening = panel != FullscreenPanel.None
        if (opening) {
            if (lastPanel == FullscreenPanel.None) ui.shade.snapTo(Offset(1f, 0f))
            lastPanel = panel
        }
        if (lastPanel == FullscreenPanel.None) return@LaunchedEffect
        val target = when {
            opening -> Offset(0f, 1f)
            restoreControlsOnClose -> Offset(1f, 0f)
            else -> Offset.Zero
        }
        if (animate) ui.shade.animateTo(target, tween(180)) else ui.shade.snapTo(target)
        // 保留面板直至退场结束，避免低帧率下结束时间早于最后一帧。
        if (!opening) {
            onHidden()
            lastPanel = FullscreenPanel.None
        }
    }
    return ui
}

@Composable
private fun FullscreenAudioChromeHost(
    info: FullscreenPlayerInfo,
    playback: FullscreenPlaybackState,
    actions: FullscreenActions,
    modifier: Modifier,
    appearance: FullscreenAppearance,
    slots: FullscreenChromeSlots,
) {
    val listenUi = playback.listenUi
    val listenMode = playback.listenPlayMode.modeInput
    val bvid = info.comments.bvid
    FullscreenAudioMode(
        info = info,
        playback = playback,
        onBack = { actions.onAudioOnlyChanged(false) },
        onPlayPause = actions.onPlayPause,
        onSeek = actions.onSeek,
        onPrevious = {
            executeListenStep(
                delta = -1,
                mode = listenMode,
                info = info,
                bvid = bvid,
                queueState = listenUi.queueState,
                explicit = listenUi.explicitSelection,
                onPageSelected = actions.onPageSelected,
                onOpenVideo = listenUi.onOpenQueueVideo,
                listen = listenUi.listenPorts,
                onReloadDetail = actions.onReloadDetail,
            )
        },
        onNext = {
            executeListenStep(
                delta = 1,
                mode = listenMode,
                info = info,
                bvid = bvid,
                queueState = listenUi.queueState,
                explicit = listenUi.explicitSelection,
                onPageSelected = actions.onPageSelected,
                onOpenVideo = listenUi.onOpenQueueVideo,
                listen = listenUi.listenPorts,
                onReloadDetail = actions.onReloadDetail,
            )
        },
        hasPrevious = resolveAudioHasPrevious(listenMode, info, bvid, listenUi.queueState, listenUi.explicitSelection),
        hasNext = resolveAudioHasNext(listenMode, info, bvid, listenUi.queueState, listenUi.explicitSelection),
        modifier = modifier,
        appearance = appearance,
        slots = slots,
    )
}

package com.aritxonly.bdfun.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.dp
import com.aritxonly.bdfun.design.HyperCornerShape
import com.aritxonly.teakui.teakVideoOverlaySurface

@Composable
internal fun FullscreenPanelHost(
    panel: FullscreenPanel,
    info: FullscreenPlayerInfo,
    playback: FullscreenPlaybackState,
    actions: FullscreenActions,
    onClose: () -> Unit,
    reveal: () -> Float,
    accentColor: Color,
    danmakuSettings: @Composable (List<com.aritxonly.bdfun.core.model.video.DanmakuItem>) -> Unit,
    slots: FullscreenChromeSlots,
    portrait: Boolean,
) {
    // 评论面板自成一套宽度与排版，直接交给它自己的外壳，不挤在标准右栏里。
    if (panel == FullscreenPanel.Comments) {
        FullscreenCommentPanel(
            info = info,
            onClose = onClose,
            reveal = reveal,
            comments = slots.comments,
            composer = slots.commentComposer,
        )
        return
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val compact = panel.isCompactSidePanel()
        val panelWidth = fullscreenSidePanelWidth(panel, maxWidth)
        val layoutDirection = LocalLayoutDirection.current
        val safeInsets = WindowInsets.displayCutout.union(WindowInsets.navigationBars).asPaddingValues()
        val endSafeInset = if (portrait) 0.dp else safeInsets.calculateEndPadding(layoutDirection)
        val bottomSafeInset = if (portrait) safeInsets.calculateBottomPadding() else 0.dp
        val panelShape = if (portrait) {
            HyperCornerShape(topStart = 28.dp, topEnd = 28.dp)
        } else {
            HyperCornerShape(topStart = 28.dp, bottomStart = 28.dp)
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clickable(interactionSource = null, indication = null, onClick = onClose),
        )
        val panelBack = LocalFullscreenPanelBackProgress.current
        Column(
            modifier = Modifier
                .align(if (portrait) Alignment.BottomCenter else Alignment.CenterEnd)
                .then(
                    if (portrait) Modifier.fillMaxWidth().fillMaxHeight(panel.portraitHeightFraction()).clipToBounds()
                    else Modifier.width(panelWidth).fillMaxHeight(),
                )
                .videoSurfaceBlurRegion(
                    topStartRadius = 28.dp,
                    topEndRadius = if (portrait) 28.dp else 0.dp,
                    bottomEndRadius = 0.dp,
                    bottomStartRadius = if (portrait) 0.dp else 28.dp,
                    blurRadius = 28.dp,
                    alpha = reveal,
                )
                .graphicsLayer {
                    val progress = reveal()
                    val back = panelBack().coerceIn(0f, 1f)
                    alpha = progress * (1f - 0.35f * back)
                    val scale = 1f - 0.04f * back
                    scaleX = scale
                    scaleY = scale
                    if (portrait) translationY = (1f - progress) * 30.dp.toPx() + back * 48.dp.toPx()
                    else translationX = (1f - progress) * 30.dp.toPx() + back * 72.dp.toPx()
                }
                .fullscreenPanelBackdrop(panelShape, portrait)
                .teakVideoOverlaySurface(panelShape)
                .clickable(interactionSource = null, indication = null) {}
                .padding(
                    start = if (portrait) 18.dp else if (compact) 14.dp else 24.dp,
                    end = if (portrait) 18.dp else maxOf(18.dp, endSafeInset + 10.dp),
                    top = if (portrait) 20.dp else 24.dp,
                    bottom = if (portrait) maxOf(18.dp, bottomSafeInset + 10.dp) else 18.dp,
                ),
        ) {
            FullscreenPanelBody(
                panel = panel,
                info = info,
                playback = playback,
                actions = actions,
                onClose = onClose,
                accentColor = accentColor,
                danmakuSettings = danmakuSettings,
                slots = slots,
                portrait = portrait,
            )
        }
    }
}

@Composable
private fun FullscreenPanelBody(
    panel: FullscreenPanel,
    info: FullscreenPlayerInfo,
    playback: FullscreenPlaybackState,
    actions: FullscreenActions,
    onClose: () -> Unit,
    accentColor: Color,
    danmakuSettings: @Composable (List<com.aritxonly.bdfun.core.model.video.DanmakuItem>) -> Unit,
    slots: FullscreenChromeSlots,
    portrait: Boolean,
) {
    when (panel) {
        FullscreenPanel.Favorite -> FavoritePanel(info, actions, onClose, accentColor)
        FullscreenPanel.More -> MorePanel(info, playback, actions, onClose, accentColor)
        FullscreenPanel.Danmaku -> DanmakuPanel(info, onClose, danmakuSettings)
        FullscreenPanel.Episodes -> EpisodesPanel(info, actions, onClose, accentColor, playback.playing)
        FullscreenPanel.Chapters -> ChaptersPanel(
            info.chapters, playback.positionMs,
            playback.chapterProgress.alwaysVisible, playback.chapterProgress.onAlwaysVisibleChanged,
            { actions.onSeek(it); onClose() }, accentColor, playback.playing, slots.chapterThumbnailFrame,
        )
        FullscreenPanel.Speed -> SpeedPanel(playback, actions, onClose, accentColor, portrait)
        FullscreenPanel.Quality -> QualityPanel(playback, actions, onClose, accentColor)
        FullscreenPanel.Cache -> CachePanel(playback, actions, onClose, accentColor)
        FullscreenPanel.Subtitles -> SubtitlesPanel(info, actions, onClose, accentColor, playback.pipSubtitles)
        FullscreenPanel.AudioQueue -> AudioQueuePanel(
            info, playback, accentColor, slots.cover, actions.onPageSelected, actions.onReloadDetail, onClose,
        )
        FullscreenPanel.SleepTimer -> SleepTimerPanel(
            playback.listenUi.sleepTimer, playback.listenUi.listenPorts.sleepTimer, accentColor, onClose,
        )
        // 评论面板在上面提前分流，走不到这里。
        FullscreenPanel.Comments -> Unit
        FullscreenPanel.None -> Unit
    }
}

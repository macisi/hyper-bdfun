package com.aritxonly.bdfun.ui

import com.aritxonly.teakui.teakVideoOverlaySurface
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import com.aritxonly.bdfun.design.HyperCornerShape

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
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clickable(interactionSource = null, indication = null, onClick = onClose),
        )
        val panelBack = LocalFullscreenPanelBackProgress.current
        Column(
            modifier = Modifier
                .align(if (portrait) Alignment.BottomCenter else Alignment.CenterEnd)
                .then(if (portrait) Modifier.fillMaxWidth().fillMaxHeight(panel.portraitHeightFraction()).clipToBounds()
                    else Modifier.width(panelWidth).fillMaxHeight())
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
                .videoSurfaceBlurRegion(
                    topStartRadius = 28.dp,
                    topEndRadius = if (portrait) 28.dp else 0.dp,
                    bottomEndRadius = 0.dp,
                    bottomStartRadius = if (portrait) 0.dp else 28.dp,
                    blurRadius = 28.dp,
                )
                .teakVideoOverlaySurface(
                    if (portrait) HyperCornerShape(topStart = 28.dp, topEnd = 28.dp)
                    else HyperCornerShape(topStart = 28.dp, bottomStart = 28.dp),
                )
                .clickable(interactionSource = null, indication = null) {}
                .padding(start = if (portrait) 18.dp else if (compact) 0.dp else 32.dp, end = 18.dp, top = 30.dp, bottom = 18.dp),
        ) {
            when (panel) {
                FullscreenPanel.Favorite -> FavoritePanel(info, actions, onClose, accentColor)
                FullscreenPanel.More -> MorePanel(info, playback, actions, onClose, accentColor)
                FullscreenPanel.Danmaku -> DanmakuPanel(info, onClose, danmakuSettings)
                FullscreenPanel.Episodes -> EpisodesPanel(info, actions, onClose, accentColor, playback.playing)
                FullscreenPanel.Chapters -> ChaptersPanel(info.chapters, playback.positionMs,
                    playback.chapterProgress.alwaysVisible, playback.chapterProgress.onAlwaysVisibleChanged,
                    { actions.onSeek(it); onClose() }, accentColor, playback.playing, slots.chapterThumbnailFrame)
                FullscreenPanel.Speed -> SpeedPanel(playback, actions, onClose, accentColor, portrait)
                FullscreenPanel.Quality -> QualityPanel(playback, actions, onClose, accentColor)
                FullscreenPanel.Cache -> CachePanel(playback, actions, onClose, accentColor)
                FullscreenPanel.Subtitles -> SubtitlesPanel(info, actions, onClose, accentColor)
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
    }
}

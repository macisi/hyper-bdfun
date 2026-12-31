package com.aritxonly.bdfun.ui


import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.platform.LocalContext
import com.aritxonly.bdfun.navigateToSpace
import com.aritxonly.bdfun.feature.video.application.PlaybackContinuationStateHolder

@Composable
internal fun androidx.compose.foundation.layout.BoxScope.VideoDetailPlayerWindow(
    content: VideoScreenContent, presentation: VideoScreenPresentation, events: VideoScreenEvents,
    inlineLayout: VideoInlineLayout, viewport: VideoPlayerViewport,
    pageUi: VideoDetailUiStateHolder, actions: VideoDetailViewActions,
    continuation: PlaybackContinuationStateHolder,
) {
    val VideoPageBus = LocalVideoPageState.current
    val context = LocalContext.current
    val video = content.video
    val detail = content.read.detail
    val playInfo = content.read.playInfo
    val activeQuality = content.quality
    val danmaku = content.read.danmaku
    val selectionState = content.selection
    val interactionState = content.interaction
    val metadataState = content.metadata
    val fullscreen by pageUi.fullscreen
    val immersiveStatusBar = presentation.immersiveStatusBar
    val pictureInPicture = presentation.pictureInPicture
    val portraitVideo = isPortraitAspectRatio(resolveVideoAspectRatio(activeQuality, detail, video)) ||
        presentation.observedPortraitVideo
    val portraitFullscreen = com.aritxonly.bdfun.core.domain.shouldUsePortraitFullscreen(
        portraitVideo, presentation.portraitVideoFullscreenPortrait,
    )
    androidx.compose.runtime.LaunchedEffect(selectionState.bvid, selectionState.cid, portraitVideo) {
        if (portraitVideo) VideoPageBus.portraitVideo = true
    }
    VideoDetailPlayerViewport(presentation, inlineLayout, viewport, pageUi,
        publishBottom = { VideoPageBus.playerBottomPx = it },
        portraitVideo = portraitFullscreen) {
        // 画面直接铺满不断收缩的播放器窗口：BiliPai 的 continuousPlayerViewportHeight。
        // 窗口变矮时 PlayerView 会按高度贴合，视频底边始终贴住窗口底边（Tab 行）。
        val playerAssembly = assembleVideoPlayer(
            VideoPlayerContent(video, detail, playInfo, activeQuality, danmaku, selectionState,
                interactionState, metadataState, content.loggedIn, danmakuCid = content.read.danmakuCid,
                detailLoading = content.read.loading, detailError = content.read.error != null),
            VideoPlayerFlags(fullscreen, immersiveStatusBar, pictureInPicture,
                presentation.autoFullscreen, presentation.autoExitFullscreen, presentation.freeform,
                autoRotate = presentation.autoRotate,
                portraitVideoFullscreenPortrait = presentation.portraitVideoFullscreenPortrait),
        )
        val localItems = content.read.localItems
        val localIndex = localItems.indexOfFirst { it.bvid == content.selection.bvid }
        val localNext = if (localIndex >= 0) localItems.getOrNull(localIndex + 1) else null
        val hasExternalChapterStrip = !presentation.paneLayout.isSplit && !presentation.paneLayout.isTheaterWindow &&
            presentation.chapterProgressAlwaysVisible &&
            metadataState.chapterCid == selectionState.cid &&
            metadataState.chapters.isNotEmpty()
        val openAiSummary = remember(pageUi) { { pageUi.aiSummarySheet.value = true } }
        val registerVideoFrameCapture = remember(VideoPageBus) {
            { cb: (() -> android.graphics.Bitmap?)? -> VideoPageBus.captureVideoFrame = cb }
        }
        androidx.compose.runtime.CompositionLocalProvider(
            LocalInlineExternalChapterStrip provides hasExternalChapterStrip,
            LocalOpenAiSummary provides openAiSummary,
            LocalVideoFrameCapture provides registerVideoFrameCapture,
        ) {
            VideoPlayer(
                media = playerAssembly.media,
                presentation = playerAssembly.presentation.copy(
                    related = content.read.related,
                    fullscreenInfo = playerAssembly.presentation.fullscreenInfo.copy(localNext = localNext),
                ),
                actions = VideoDetailPlayerActionBindings(detail, pageUi, actions, events).create(onAuthor = {
                    val mid = detail?.ownerMid?.takeIf { it > 0L } ?: video.ownerMid
                    if (mid > 0L) navigateToSpace(context, mid)
                }, onRelated = events.onPlayRelated),
                forceAutoPlay = events.forceAutoPlay,
                halfMoreOpen = pageUi.halfMoreOpen,
                statsBridge = pageUi.statsBridge,
                continuation = continuation,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

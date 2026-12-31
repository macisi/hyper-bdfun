package com.aritxonly.bdfun.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.foundation.pager.PagerState
import kotlinx.coroutines.CoroutineScope
import com.aritxonly.bdfun.BrandPink

@Composable
internal fun VideoScreenLayout(
    request: VideoScreenRequest, presentation: VideoScreenPresentation,
    events: VideoScreenEvents, pager: PagerState, inlineLayout: VideoInlineLayout,
    holders: VideoScreenStateHolders, content: VideoScreenContent,
    actions: VideoDetailViewActions, scope: CoroutineScope,
) {
    val background = LocalVideoPageState.current.dependencies.background
    PortraitSheetHost(content, presentation) {
        VideoDetailLayout(presentation, inlineLayout, holders.ui, content.read.loading,
            VideoDetailLayoutSlots(
                pager = {
                    val coverUrl = content.read.detail?.cover?.takeIf { it.isNotBlank() } ?: request.video.cover
                    val ambientVisible = !holders.ui.fullscreen.value &&
                        !presentation.pictureInPicture &&
                        !presentation.freeform.isFreeformCanvas &&
                        !presentation.paneLayout.isSplit &&
                        !presentation.paneLayout.isTheaterWindow
                    VideoAmbientGlow(
                        coverUrl = coverUrl,
                        playerBlockHeight = inlineLayout.playerBlockHeight,
                        visible = ambientVisible,
                    )
                    key(request.video.bvid, request.video.aid) {
                        VideoScreenPager(request, presentation, pager, inlineLayout, holders.ui,
                            holders.description, content, actions, events.onBrowseRelated)
                    }
                },
                player = { viewport -> VideoDetailPlayerWindow(content, presentation, events, inlineLayout,
                    viewport, holders.ui, actions, holders.session.continuation) },
                loading = { modifier, color -> top.yukonga.miuix.kmp.basic.InfiniteProgressIndicator(modifier = modifier, color = color) },
                togglePlayback = background::togglePlayPause, accentColor = BrandPink, playIcon = TeakIcon.PlayerPlay,
                onBack = { actions.leaveVideo() }, onHome = { actions.openHome() },
            ))
    }
}

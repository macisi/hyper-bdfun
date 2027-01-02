package com.aritxonly.bdfun.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.pager.PagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import com.aritxonly.bdfun.design.BdFunPalette
import com.aritxonly.teakui.chrome.LocalTeakPageScrollState
import com.aritxonly.teakui.chrome.teakPageCapture
import com.aritxonly.teakui.material.LocalTeakBackdrop
import com.aritxonly.teakui.theme.LocalTeakContentColors
import kotlinx.coroutines.CoroutineScope
import top.yukonga.miuix.kmp.blur.LayerBackdrop
import top.yukonga.miuix.kmp.blur.layerBackdrop

@Composable
internal fun VideoScreenLayout(
    request: VideoScreenRequest, presentation: VideoScreenPresentation,
    events: VideoScreenEvents, pager: PagerState, inlineLayout: VideoInlineLayout,
    holders: VideoScreenStateHolders, content: VideoScreenContent,
    actions: VideoDetailViewActions, scope: CoroutineScope,
) {
    val background = LocalVideoPageState.current.dependencies.background
    val portraitFeed = LocalPortraitMode.current?.active == true &&
        holders.ui.fullscreen.value && !presentation.pictureInPicture && !presentation.freeform.isFreeformCanvas
    PortraitSheetHost(content, presentation, holders.ui) {
        VideoDetailLayout(presentation, inlineLayout, holders.ui, content.read.loading,
            VideoDetailLayoutSlots(
                pager = {
                    val coverUrl = content.read.detail?.cover?.takeIf { it.isNotBlank() } ?: request.video.cover
                    val ambientVisible = !holders.ui.fullscreen.value &&
                        !presentation.pictureInPicture &&
                        !presentation.freeform.isFreeformCanvas &&
                        !presentation.paneLayout.isSplit &&
                        !presentation.paneLayout.isTheaterWindow
                    val pageBg = LocalTeakContentColors.current.background
                    val isDark = pageBg.luminance() < 0.2f
                    val pinnedPortrait = isUsingPinnedPortraitOutput(presentation.pictureInPicture)
                    val pageScroll = LocalTeakPageScrollState.current
                    val pageBackdrop = LocalTeakBackdrop.current as? LayerBackdrop
                    val backdropState = LocalVideoBackdropState.current
                    val captureBackdrop = !holders.ui.fullscreen.value &&
                        !presentation.pictureInPicture &&
                        !presentation.freeform.isFreeformCanvas &&
                        !presentation.paneLayout.isTheaterWindow &&
                        !backdropState.suppressCapture
                    val backdropModifier = if (captureBackdrop && pageBackdrop != null) {
                        Modifier.teakPageCapture().layerBackdrop(pageBackdrop)
                    } else Modifier
                    // background 放在 backdropModifier 之后，确保纯白/纯黑详情画布画在 LayerBackdrop 录制层内部，
                    // 避免 rememberLayerBackdrop 的底色（Miuix background）把 pageBg 覆盖导致回复区/合集底色融底。
                    // 竖屏切到 PinnedOutput 时不画不透明底色，否则会盖住底层 SurfaceView 视频画面。
                    Box(Modifier.fillMaxSize().then(backdropModifier).then(if (pinnedPortrait) Modifier else Modifier.background(pageBg))) {
                        VideoAmbientGlow(
                            coverUrl = coverUrl,
                            playerBlockHeight = inlineLayout.playerBlockHeight,
                            visible = ambientVisible,
                        )
                        if (!(presentation.fullscreen && LocalPortraitMode.current?.active == true)) {
                            key(request.video.bvid, request.video.aid) {
                                VideoScreenPager(request, presentation, pager, inlineLayout, holders.ui,
                                    holders.description, content, actions, events.onBrowseRelated)
                            }
                        }
                        VideoDetailTopFades(
                            paneLayout = presentation.paneLayout,
                            statusBarTop = presentation.statusBarTop,
                            pictureInPicture = presentation.pictureInPicture,
                            freeformCanvas = presentation.freeform.isFreeformCanvas,
                            overlayAlpha = backdropState.overlayAlpha,
                            playerBottomPx = backdropState.playerBottomPx,
                            scrollProgress = { if (ambientVisible && isDark) pageScroll.materialProgress else 1f },
                        )
                    }
                },
                player = { viewport -> VideoDetailPlayerWindow(content, presentation, events, inlineLayout,
                    viewport, holders.ui, actions, holders.session.continuation) },
                loading = { modifier, color -> top.yukonga.miuix.kmp.basic.InfiniteProgressIndicator(modifier = modifier, color = color) },
                togglePlayback = background::togglePlayPause,
                accentColor = BdFunPalette.brand(LocalVideoPageState.current.settings.colorStyle, dark = true),
                playIcon = TeakIcon.PlayerPlay,
                onBack = { actions.leaveVideo() }, onHome = { actions.openHome() },
            ),
            portraitFeed = portraitFeed,
        )
    }
}

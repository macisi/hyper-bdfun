package com.aritxonly.bdfun.ui

import com.aritxonly.teakui.chrome.teakPageCapture
import com.aritxonly.teakui.material.LocalTeakBackdrop
import com.aritxonly.teakui.theme.LocalTeakContentColors
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import com.aritxonly.bdfun.core.model.video.VideoDetail
import com.aritxonly.teakui.chrome.TeakChromeDefaults
import com.aritxonly.teakui.navigation.TeakFloatingTabBarDefaults
import top.yukonga.miuix.kmp.blur.LayerBackdrop
import top.yukonga.miuix.kmp.blur.layerBackdrop

private val VideoTabShadeHeight = VideoTabRowHeight *
    (1f + TeakChromeDefaults.BottomShadeTail / TeakFloatingTabBarDefaults.Height)

data class VideoBackdropState(
    val overlayAlpha: Float = 1f,
    val suppressCapture: Boolean = false,
    val playerBottomPx: () -> Float = { 0f },
)

val LocalVideoBackdropState = staticCompositionLocalOf { VideoBackdropState() }

@Composable
fun VideoPageBody(
    layout: VideoActivityLayout, ui: VideoActivityPageStateHolder, playerBottomPx: () -> Float,
    detail: @Composable () -> Unit, comments: @Composable (VideoDetail, () -> Unit) -> Unit,
) {
    var current by ui.comments
    val c = if (layout.pictureInPicture || layout.freeform.isFreeformCanvas) null else current
    val backdropState = VideoBackdropState(
        overlayAlpha = layout.overlayAlpha,
        suppressCapture = c != null,
        playerBottomPx = playerBottomPx,
    )
    val pageBg = if (isUsingPinnedPortraitOutput(layout.pictureInPicture)) {
        androidx.compose.ui.graphics.Color.Transparent
    } else LocalTeakContentColors.current.background
    Box(modifier = Modifier.fillMaxSize().background(pageBg)) {
        CompositionLocalProvider(LocalVideoBackdropState provides backdropState) {
            detail()
        }
        Box(modifier = Modifier.fillMaxSize()) {
            if (c != null) {
                val pageBackdrop = LocalTeakBackdrop.current as? LayerBackdrop
                val commentsCapture = if (pageBackdrop != null) {
                    Modifier.teakPageCapture().layerBackdrop(pageBackdrop)
                } else Modifier
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .then(commentsCapture)
                        .graphicsLayer {
                            val p = ui.commentBackProgress.floatValue.coerceIn(0f, 1f)
                            if (p > 0f) {
                                val s = 1f - 0.06f * p
                                scaleX = s
                                scaleY = s
                                translationX = size.width * 0.22f * p
                                alpha = 1f - 0.16f * p
                            }
                        }
                        .background(LocalTeakContentColors.current.background),
                ) {
                    comments(c) { current = null }
                }
            }
        }
    }
}

@Composable
fun BoxScope.VideoDetailTopFades(
    paneLayout: VideoPaneLayout,
    statusBarTop: androidx.compose.ui.unit.Dp,
    pictureInPicture: Boolean,
    freeformCanvas: Boolean,
    overlayAlpha: Float,
    playerBottomPx: () -> Float,
    scrollProgress: () -> Float = { 1f },
) {
    if (overlayAlpha <= 0f || freeformCanvas) return
    val splitPanes = paneLayout.isSplit && !pictureInPicture
    if (splitPanes) {
        VideoCommentTopFade(paneLayout, statusBarTop, pictureInPicture, overlayAlpha)
    } else {
        VideoPageTopFade(pictureInPicture, overlayAlpha, playerBottomPx, scrollProgress)
    }
}

@Composable
private fun BoxScope.VideoCommentTopFade(
    paneLayout: VideoPaneLayout,
    statusBarTop: androidx.compose.ui.unit.Dp,
    pipMode: Boolean,
    pageOverlayAlpha: Float,
) {
    val fadeColor = LocalTeakContentColors.current.background
    // 横屏分栏：评论区顶部也要有一层和底部对称的渐变，内容滚到 tab 下面时被盖住。
    Box(
        modifier = Modifier
            .align(Alignment.TopEnd)
            .width(paneLayout.detailsWidthDp.dp)
            .height(statusBarTop + VideoTabShadeHeight)
            .graphicsLayer { alpha = if (pipMode) 0f else pageOverlayAlpha }
            .background(
                Brush.verticalGradient(
                    0f to fadeColor,
                    1f to fadeColor.copy(alpha = 0f),
                ),
            ),
    )
}

@Composable
private fun BoxScope.VideoPageTopFade(
    pipMode: Boolean,
    pageOverlayAlpha: Float,
    playerBottomPx: () -> Float,
    scrollProgress: () -> Float,
) {
    // 视频底边的白色渐变放进页面录制层，Tab 玻璃采样时会把它和下方内容
    // 当成同一张底片一起模糊，避免 Tab 内外一亮一白。
    // 深色光晕开启时仅在列表滚动后渐入，避免静止状态下把播放器底部的光晕顶部切黑。
    VideoTabFade(
        Modifier.align(Alignment.TopStart).graphicsLayer {
            alpha = if (pipMode) 0f else pageOverlayAlpha * scrollProgress().coerceIn(0f, 1f)
            translationY = playerBottomPx()
        },
    )
}

@Composable
fun VideoTabFade(modifier: Modifier = Modifier, extraHeight: androidx.compose.ui.unit.Dp = 0.dp) {
    val fadeColor = LocalTeakContentColors.current.background
    Box(
        modifier = modifier.fillMaxWidth().height(VideoTabShadeHeight + extraHeight)
            .background(
                Brush.verticalGradient(
                    0f to fadeColor,
                    1f to fadeColor.copy(alpha = 0f),
                ),
            ),
    )
}

package com.aritxonly.bdfun.ui

import android.view.TextureView
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.viewinterop.AndroidView

@Composable
internal fun InlineVideoSurface(
    textureView: TextureView,
    videoAspect: Float,
    firstFrameRendered: Boolean,
    modifier: Modifier,
) {
    // 首帧未真正渲染前保持透明，让底层封面透出，避免切到视频时黑屏闪烁。
    val surfaceBg = if (firstFrameRendered) Color.Black else Color.Transparent
    Box(modifier = modifier.background(surfaceBg), contentAlignment = Alignment.Center) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            val containerAspect = maxWidth / maxHeight
            val videoModifier = if (videoAspect >= containerAspect) {
                Modifier.fillMaxWidth().aspectRatio(videoAspect)
            } else {
                Modifier.fillMaxHeight().aspectRatio(videoAspect)
            }
            AndroidView(
                factory = { textureView },
                modifier = videoModifier.graphicsLayer { alpha = if (firstFrameRendered) 1f else 0f },
            )
        }
    }
}

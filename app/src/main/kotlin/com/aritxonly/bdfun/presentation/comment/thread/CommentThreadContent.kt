package com.aritxonly.bdfun.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.aritxonly.teakui.theme.LocalTeakContentColors

@Composable
internal fun androidx.compose.foundation.layout.BoxScope.CommentThreadContent(render: CommentThreadRender) {
    val progress = render.layout.progress
    val back = render.transient.backProgress.coerceIn(0f, 1f)
    val fullscreen = LocalFullscreenCommentPanel.current
    // 全屏播放器的面板本身提供材质，楼中楼只绘制内容及与其匹配的边缘渐变。
    val background = if (fullscreen) Color.Transparent else LocalTeakContentColors.current.background
    Column(
        modifier = Modifier
            .align(Alignment.TopCenter)
            .fillMaxSize()
            .graphicsLayer {
                val t = progress.coerceIn(0f, 1f)
                val slide = (1f - t) * if (fullscreen) 12.dp.toPx() else size.height
                translationY = slide + back * if (fullscreen) 24.dp.toPx() else size.height * 0.22f
                val s = 1f - 0.04f * back
                scaleX = s
                scaleY = s
                val baseAlpha = if (fullscreen) ((t - 0.44f) / 0.56f).coerceIn(0f, 1f) else 1f
                alpha = baseAlpha * (1f - 0.22f * back)
            }
            .clipToBounds()
            .background(background),
    ) {
        CommentThreadPane(render, background)
    }
}

@Composable
private fun androidx.compose.foundation.layout.ColumnScope.CommentThreadPane(
    render: CommentThreadRender,
    background: androidx.compose.ui.graphics.Color,
) {
    val transient = render.transient
    val callbacks = render.callbacks
    Box(
        modifier = Modifier
            .weight(1f)
            .fillMaxWidth(),
    ) {
        val headerHeight = 46.dp
        CommentThreadList(render)

        CommentThreadFades(background, headerHeight, transient, callbacks)
        render.runtime.menu.particle?.let { com.aritxonly.teakui.motion.TeakParticleBurstLayer(it) }
    }
}

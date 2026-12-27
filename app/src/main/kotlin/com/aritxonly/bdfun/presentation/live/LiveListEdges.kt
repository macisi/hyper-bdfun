package com.aritxonly.bdfun.ui

import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp

/** 仅在列表视口内渐隐，标题、输入栏和按钮保持清晰。 */
internal fun Modifier.liveListEdges(scroll: ScrollableState, chat: Boolean = false): Modifier =
    graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithCache {
        val edge = (if (chat) 24.dp else 18.dp).toPx().coerceAtMost(size.height * .4f)
        val top = Brush.verticalGradient(listOf(Color.Transparent, Color.Black), endY = edge)
        val bottom = Brush.verticalGradient(listOf(Color.Black, Color.Transparent), startY = size.height - edge)
        onDrawWithContent {
            drawContent()
            if (edge > 0f) {
                if (chat || scroll.canScrollBackward) drawRect(top, blendMode = BlendMode.DstIn)
                if (chat || scroll.canScrollForward) drawRect(bottom, blendMode = BlendMode.DstIn)
            }
        }
    }

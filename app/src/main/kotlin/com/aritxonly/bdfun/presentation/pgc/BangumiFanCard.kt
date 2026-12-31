package com.aritxonly.bdfun.presentation.pgc

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import coil3.compose.AsyncImage
import com.aritxonly.bdfun.ui.rememberImageRequest
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlin.math.abs

@Composable
internal fun BangumiFanCard(
    item: BangumiBannerItem,
    slot: Float,
    incoming: GraphicsLayer?,
    focus: Animatable<Float, AnimationVector1D>,
    index: Int,
    count: Int,
    radius: Float,
    cardWidth: Dp,
    cardHeight: Dp,
    spacingPx: Float,
    onClick: () -> Unit,
) {
    val distance = abs(slot)
    val showLabels = distance < 1.5f

    Box(
        Modifier
            .width(cardWidth)
            .height(cardHeight)
            .zIndex(10f - distance)
            .then(
                if (incoming == null) Modifier else Modifier.drawWithContent {
                    incoming.record { this@drawWithContent.drawContent() }
                    drawLayer(incoming)
                },
            )
            .graphicsLayer {
                val liveSlot = bangumiFanSlot(index, focus.value, count, radius)
                translationX = liveSlot * spacingPx
                val arc = 1f - abs(2f * abs(liveSlot) - 1f).coerceAtMost(1f)
                translationY = -6.dp.toPx() * fanBlend(arc)
                rotationY = bangumiFanRotation(liveSlot)
                cameraDistance = CARD_CAMERA_DISTANCE
                val liveScale = bangumiFanScale(liveSlot)
                scaleX = liveScale
                scaleY = liveScale
                alpha = bangumiFanAlpha(liveSlot, radius)
            }
            .clip(CardShape)
            .background(MiuixTheme.colorScheme.surfaceContainer)
            .clickable(onClick = onClick),
    ) {
        AsyncImage(
            model = rememberImageRequest(item.image),
            contentDescription = item.title,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer {
                    alpha = fanScrim(abs(bangumiFanSlot(index, focus.value, count, radius)))
                }
                .background(Color.Black),
        )
        if (showLabels) {
            Box(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val liveSlot = bangumiFanSlot(index, focus.value, count, radius)
                        alpha = fanBlend(1f - abs(liveSlot))
                    }
                    .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xCC000000)))),
            )
            BangumiFanCardLabels(
                item = item,
                modifier = Modifier.align(Alignment.BottomStart).graphicsLayer {
                    val live = bangumiFanSlot(index, focus.value, count, radius)
                    alpha = fanBlend(1f - abs(live) * 1.45f)
                    translationX = live * 14.dp.toPx()
                    translationY = (1f - alpha) * 5.dp.toPx()
                },
            )
        }
    }
}

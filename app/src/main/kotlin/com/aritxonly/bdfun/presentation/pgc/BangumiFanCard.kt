package com.aritxonly.bdfun.presentation.pgc

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import coil3.compose.AsyncImage
import com.aritxonly.bdfun.design.HyperCornerShape
import com.aritxonly.bdfun.presentation.common.rememberSkeletonPulseAlpha
import com.aritxonly.bdfun.ui.rememberFeedCardHairline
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

@Composable
internal fun BangumiFanCardLabels(
    item: BangumiBannerItem,
    modifier: Modifier = Modifier,
) {
    Column(modifier.padding(start = 13.dp, end = 13.dp, bottom = 11.dp)) {
        Text(
            text = item.title,
            color = Color.White,
            fontSize = 17.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (item.subtitle.isNotBlank()) {
            Text(
                text = item.subtitle,
                color = Color(0xCCFFFFFF),
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 2.dp),
            )
        }
    }
}

@Composable
internal fun BangumiBannerPlaceholder() {
    val pulse = rememberSkeletonPulseAlpha("pgc_banner_shimmer")
    val shape = HyperCornerShape(14.dp)
    Box(
        Modifier
            .fillMaxWidth()
            .height(218.dp)
            .padding(top = 4.dp, bottom = 6.dp)
            .graphicsLayer { alpha = pulse }
            .clip(shape)
            .background(MiuixTheme.colorScheme.surfaceContainer)
            .border(0.5.dp, rememberFeedCardHairline(), shape),
    )
}

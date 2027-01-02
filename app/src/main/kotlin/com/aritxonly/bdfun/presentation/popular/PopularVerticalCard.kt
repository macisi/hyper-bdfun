package com.aritxonly.bdfun.presentation.popular

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.aritxonly.bdfun.core.common.formatCount
import com.aritxonly.bdfun.core.common.formatDuration
import com.aritxonly.bdfun.core.model.video.VideoItem
import com.aritxonly.bdfun.design.HyperCornerShape
import com.aritxonly.bdfun.navigateToSpace
import com.aritxonly.bdfun.presentation.common.RankMedalBadge
import com.aritxonly.bdfun.ui.CardBoundsHolder
import com.aritxonly.bdfun.ui.CardPressPoint
import com.aritxonly.bdfun.ui.FeedCardCornerRadius
import com.aritxonly.bdfun.ui.FeedCardShape
import com.aritxonly.bdfun.ui.LocalVideoCardMorphMenu
import com.aritxonly.bdfun.ui.MetricGlyph
import com.aritxonly.bdfun.ui.VideoCardMoreButton
import com.aritxonly.bdfun.ui.VideoChargeBadge
import com.aritxonly.bdfun.ui.dispatchCardLongClick
import com.aritxonly.bdfun.ui.rememberCoverBottomScrim
import com.aritxonly.bdfun.ui.rememberFeedCardHairline
import com.aritxonly.bdfun.ui.rememberImageRequest
import com.aritxonly.bdfun.ui.rememberOneTakeAnchor
import com.aritxonly.bdfun.ui.rememberPressScale
import com.aritxonly.bdfun.ui.rememberTeakHaptics
import com.aritxonly.bdfun.ui.reuseMediaCardLayer
import com.aritxonly.bdfun.ui.trackCardPressPoint
import com.aritxonly.teakui.navigation.TeakMorphMenuState
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** 平板/宽屏热门竖卡：与「推荐」Tab 同构的 16:9 顶部封面 + 固定 2 行标题 + 单行 UP 栏。 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun PopularVerticalCard(
    video: VideoItem,
    rank: Int?,
    onOpenVideo: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val colors = MiuixTheme.colorScheme
    val haptics = rememberTeakHaptics()
    val cardBorder = rememberFeedCardHairline()
    val interactionSource = remember { MutableInteractionSource() }
    val pressScale = rememberPressScale(interactionSource, pressedScale = 0.978f)
    val oneTake = rememberOneTakeAnchor()
    val bounds = remember { CardBoundsHolder() }
    val press = remember { CardPressPoint() }
    val cardRadiusPx = with(LocalDensity.current) { FeedCardCornerRadius.toPx() }
    val localMorph = LocalVideoCardMorphMenu.current
    val moreState = if (localMorph != null) remember(video.bvid) { TeakMorphMenuState() } else null
    val pointState = if (localMorph != null) remember(video.bvid) { TeakMorphMenuState() } else null

    Column(
        modifier = modifier
            .fillMaxWidth()
            .then(oneTake.modifier)
            .reuseMediaCardLayer()
            .onGloballyPositioned { bounds.attach(it) }
            .graphicsLayer { scaleX = pressScale; scaleY = pressScale }
            .clip(FeedCardShape)
            .background(colors.surfaceContainer)
            .border(0.5.dp, cardBorder, FeedCardShape)
            .trackCardPressPoint(press)
            .combinedClickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = { oneTake.open(context, video, cardRadiusPx) { onOpenVideo() } },
                onLongClick = if (localMorph != null && pointState != null) {
                    {
                        haptics.longPress()
                        dispatchCardLongClick(
                            bounds,
                            press,
                            { rect -> localMorph.show(video, pointState, Offset(rect.left, rect.top)) },
                            null,
                        )
                    }
                } else null,
            ),
    ) {
        PopularVerticalCover(video = video, rank = rank)
        PopularVerticalCardInfo(
            video = video,
            moreState = moreState,
            onMoreOpen = if (localMorph != null && moreState != null) {
                { localMorph.show(video, moreState, null) }
            } else null,
            onOpenAuthor = { navigateToSpace(context, video.ownerMid) },
        )
    }
}

@Composable
private fun PopularVerticalCover(video: VideoItem, rank: Int?) {
    val colors = MiuixTheme.colorScheme
    val compactStyle = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false))
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(16f / 9f)
            .background(colors.surfaceContainerHigh),
    ) {
        AsyncImage(
            model = rememberImageRequest(video.cover),
            contentDescription = video.title,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(38.dp)
                .background(rememberCoverBottomScrim()),
        )
        if (rank != null || video.reason.isNotBlank()) {
            Row(
                modifier = Modifier.align(Alignment.TopStart).padding(start = 6.dp, top = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                rank?.let { RankMedalBadge(it) }
                if (video.reason.isNotBlank()) PopularCoverReasonBadge(video.reason)
            }
        }
        if (video.play > 0L) {
            Row(
                modifier = Modifier.align(Alignment.BottomStart).padding(start = 6.dp, bottom = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                MetricGlyph(play = true, color = Color.White, size = 12.dp)
                Spacer(Modifier.width(3.dp))
                Text(
                    text = formatCount(video.play),
                    color = Color.White,
                    style = compactStyle.copy(
                        fontSize = 10.5.sp,
                        lineHeight = 12.sp,
                        fontWeight = FontWeight.Medium,
                        fontFeatureSettings = "tnum",
                        shadow = Shadow(Color.Black.copy(alpha = 0.45f), Offset(0f, 1f), 3f),
                    ),
                    maxLines = 1,
                )
            }
        }
        if (video.duration > 0) {
            Text(
                text = formatDuration(video.duration),
                color = Color.White,
                style = compactStyle.copy(
                    fontSize = 10.5.sp,
                    lineHeight = 12.sp,
                    fontWeight = FontWeight.Medium,
                    fontFeatureSettings = "tnum",
                    shadow = Shadow(Color.Black.copy(alpha = 0.45f), Offset(0f, 1f), 3f),
                ),
                modifier = Modifier.align(Alignment.BottomEnd).padding(end = 6.dp, bottom = 5.dp),
            )
        }
        VideoChargeBadge(video.isCharge)
    }
}

@Composable
internal fun PopularCoverReasonBadge(text: String) {
    val shape = HyperCornerShape(5.dp)
    Box(
        modifier = Modifier
            .clip(shape)
            .background(Color(0xB82B190B))
            .border(0.5.dp, Color(0x66FFA05C), shape)
            .padding(horizontal = 5.dp, vertical = 1.5.dp),
    ) {
        Text(
            text = text,
            color = Color(0xFFFFB478),
            style = TextStyle(
                fontSize = 10.sp,
                lineHeight = 12.sp,
                fontWeight = FontWeight.Medium,
                platformStyle = PlatformTextStyle(includeFontPadding = false),
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun PopularVerticalCardInfo(
    video: VideoItem,
    moreState: TeakMorphMenuState?,
    onMoreOpen: (() -> Unit)?,
    onOpenAuthor: () -> Unit,
) {
    val colors = MiuixTheme.colorScheme
    val compactStyle = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false))
    val ownerMinHeight = maxOf(28f, popularMetaRowMinHeightDp(LocalDensity.current.fontScale)).dp
    Column(modifier = Modifier.padding(start = 10.dp, end = 4.dp, top = 8.dp, bottom = 6.dp)) {
        Text(
            text = video.title,
            color = colors.onBackground,
            style = compactStyle.copy(
                fontSize = 13.5.sp,
                lineHeight = 18.5.sp,
                letterSpacing = (-0.15).sp,
                fontWeight = FontWeight.Medium,
            ),
            minLines = 2,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.fillMaxWidth().padding(end = 6.dp),
        )
        Spacer(Modifier.height(4.dp))
        Row(
            modifier = Modifier.fillMaxWidth().heightIn(min = ownerMinHeight),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (video.ownerName.isNotBlank()) {
                PopularAuthorChip(
                    ownerName = video.ownerName,
                    clickable = video.ownerMid > 0L,
                    onOpenAuthor = onOpenAuthor,
                    compactStyle = compactStyle,
                    modifier = Modifier.weight(1f),
                )
            } else {
                Spacer(Modifier.weight(1f))
            }
            if (moreState != null && onMoreOpen != null) {
                VideoCardMoreButton(
                    onClick = {},
                    tintAlpha = 0.82f,
                    morphState = moreState,
                    onMorphTrigger = onMoreOpen,
                    morphAutoOpen = false,
                )
            }
        }
    }
}

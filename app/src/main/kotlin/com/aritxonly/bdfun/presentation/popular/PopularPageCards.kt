package com.aritxonly.bdfun.presentation.popular

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import com.aritxonly.bdfun.core.common.formatRelativeTime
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
import com.aritxonly.bdfun.ui.UpBadge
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
import com.kyant.shapes.Capsule
import top.yukonga.miuix.kmp.theme.MiuixTheme

internal fun resolvePopularGridColumnCount(maxWidthDp: Float): Int = when {
    maxWidthDp >= 900f -> 4
    maxWidthDp >= 600f -> 3
    else -> 1
}

internal const val POPULAR_HORIZONTAL_COVER_WIDTH_DP = 156f

internal fun popularMetaRowMinHeightDp(fontScale: Float): Float =
    maxOf(24f, 15f * fontScale.coerceAtLeast(0.5f) + 6f)

internal fun popularMetricsSummary(
    play: Long,
    pubdate: Long,
    nowSeconds: Long = System.currentTimeMillis() / 1000,
): String {
    val parts = buildList {
        if (play > 0L) add(formatCount(play))
        if (pubdate > 0L) {
            val relative = formatRelativeTime(pubdate, nowSeconds)
            if (relative.isNotBlank()) add(relative)
        }
    }
    return parts.joinToString(" · ")
}

/** 热门专属横卡：左封面（10dp 同心圆角）+ 右标题、热门理由徽标、UP 行、播放/时间与右上 ⋮ 锚点。 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun PopularVideoCard(
    video: VideoItem,
    columnCount: Int,
    rank: Int?,
    onOpenVideo: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    if (columnCount > 1) {
        PopularVerticalCard(video = video, rank = rank, onOpenVideo = onOpenVideo, modifier = modifier)
        return
    }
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
    val coverWidth = POPULAR_HORIZONTAL_COVER_WIDTH_DP.dp
    val coverHeight = coverWidth * 9f / 16f

    Row(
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
            )
            .padding(8.dp),
        verticalAlignment = Alignment.Top,
    ) {
        PopularVideoCover(video = video, rank = rank, width = coverWidth, height = coverHeight)
        Spacer(Modifier.width(10.dp))
        PopularVideoCardInfo(
            video = video,
            coverHeight = coverHeight,
            moreState = moreState,
            onMoreOpen = if (localMorph != null && moreState != null) {
                { localMorph.show(video, moreState, null) }
            } else null,
            onOpenAuthor = { navigateToSpace(context, video.ownerMid) },
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun PopularVideoCover(
    video: VideoItem,
    rank: Int?,
    width: androidx.compose.ui.unit.Dp,
    height: androidx.compose.ui.unit.Dp,
) {
    val colors = MiuixTheme.colorScheme
    val coverShape = HyperCornerShape(10.dp)
    Box(
        modifier = Modifier
            .width(width)
            .height(height)
            .clip(coverShape)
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
                .height(34.dp)
                .background(rememberCoverBottomScrim()),
        )
        if (video.duration > 0) {
            Text(
                text = formatDuration(video.duration),
                color = Color.White,
                style = TextStyle(
                    fontSize = 10.5.sp,
                    lineHeight = 12.sp,
                    fontWeight = FontWeight.Medium,
                    fontFeatureSettings = "tnum",
                    shadow = Shadow(Color.Black.copy(alpha = 0.45f), Offset(0f, 1f), 3f),
                    platformStyle = PlatformTextStyle(includeFontPadding = false),
                ),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 6.dp, bottom = 5.dp),
            )
        }
        if (rank != null || video.reason.isNotBlank()) {
            Row(
                modifier = Modifier.align(Alignment.TopStart).padding(start = 5.dp, top = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                rank?.let { RankMedalBadge(it) }
                video.reason.takeIf { it.isNotBlank() }?.let { PopularCoverReasonBadge(it) }
            }
        }
        VideoChargeBadge(video.isCharge)
    }
}

@Composable
private fun PopularVideoCardInfo(
    video: VideoItem,
    coverHeight: androidx.compose.ui.unit.Dp,
    moreState: TeakMorphMenuState?,
    onMoreOpen: (() -> Unit)?,
    onOpenAuthor: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MiuixTheme.colorScheme
    val compactStyle = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false))
    Column(
        modifier = modifier.heightIn(min = coverHeight),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = video.title,
            color = colors.onBackground,
            style = compactStyle.copy(
                fontSize = 13.5.sp,
                lineHeight = 18.sp,
                letterSpacing = (-0.15).sp,
                fontWeight = FontWeight.Medium,
            ),
            minLines = 1,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Column {
            if (video.ownerName.isNotBlank()) {
                PopularAuthorChip(
                    ownerName = video.ownerName,
                    clickable = video.ownerMid > 0L,
                    onOpenAuthor = onOpenAuthor,
                    compactStyle = compactStyle,
                )
            }
            PopularMetricsRow(video, moreState, onMoreOpen, compactStyle)
        }
    }
}

@Composable
internal fun PopularAuthorChip(
    ownerName: String,
    clickable: Boolean,
    onOpenAuthor: () -> Unit,
    compactStyle: TextStyle,
    modifier: Modifier = Modifier,
    minHeight: androidx.compose.ui.unit.Dp = 28.dp,
) {
    Row(
        modifier = modifier
            .heightIn(min = minHeight)
            .clip(Capsule())
            .then(if (clickable) Modifier.clickable(interactionSource = null, indication = null, onClick = onOpenAuthor) else Modifier)
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        UpBadge()
        Spacer(Modifier.width(5.dp))
        Text(
            text = ownerName,
            color = MiuixTheme.colorScheme.onBackgroundVariant,
            style = compactStyle.copy(fontSize = 11.5.sp, lineHeight = 14.5.sp),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun PopularMetricsRow(
    video: VideoItem,
    moreState: TeakMorphMenuState?,
    onMoreOpen: (() -> Unit)?,
    compactStyle: TextStyle,
) {
    val colors = MiuixTheme.colorScheme
    val metaMinHeight = popularMetaRowMinHeightDp(LocalDensity.current.fontScale).dp
    val summary = remember(video.play, video.pubdate) {
        popularMetricsSummary(video.play, video.pubdate)
    }
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = metaMinHeight),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (video.play > 0L) {
            MetricGlyph(play = true, color = colors.onBackgroundVariant, size = 12.dp)
            Spacer(Modifier.width(3.dp))
        }
        Text(
            text = summary,
            color = colors.onBackgroundVariant,
            style = compactStyle.copy(fontSize = 11.sp, lineHeight = 14.sp, fontFeatureSettings = "tnum"),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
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

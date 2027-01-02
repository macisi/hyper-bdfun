package com.aritxonly.bdfun.presentation.pgc

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.aritxonly.bdfun.core.model.pgc.BangumiRankEntry
import com.aritxonly.bdfun.design.HyperCornerShape
import com.aritxonly.bdfun.presentation.common.AccentTagChip
import com.aritxonly.bdfun.presentation.common.RankMedalBadge
import com.aritxonly.bdfun.presentation.common.rememberSkeletonPulseAlpha
import com.aritxonly.bdfun.ui.FeedCardShape
import com.aritxonly.bdfun.ui.openSeason
import com.aritxonly.bdfun.ui.rememberFeedCardHairline
import com.aritxonly.bdfun.ui.rememberImageRequest
import com.aritxonly.bdfun.ui.rememberOneTakeAnchor
import com.aritxonly.bdfun.ui.rememberPressScale
import com.aritxonly.bdfun.ui.reuseMediaCardLayer
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
internal fun RankBoardRow(
    entry: BangumiRankEntry,
    columns: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val anchor = rememberOneTakeAnchor()
    val context = LocalContext.current
    val colors = MiuixTheme.colorScheme
    val cardBorder = rememberFeedCardHairline()
    val interactionSource = remember { MutableInteractionSource() }
    val pressScale = rememberPressScale(interactionSource, pressedScale = 0.978f)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .then(anchor.modifier)
            .reuseMediaCardLayer()
            .graphicsLayer { scaleX = pressScale; scaleY = pressScale }
            .clip(FeedCardShape)
            .background(colors.surfaceContainer)
            .border(0.5.dp, cardBorder, FeedCardShape)
            .clickable(interactionSource = interactionSource, indication = null) {
                anchor.openSeason(context, entry.seasonId, fallback = onClick)
            }
            .padding(8.dp),
        verticalAlignment = Alignment.Top,
    ) {
        RankBoardCover(entry)
        Spacer(Modifier.width(10.dp))
        RankBoardInfo(entry, columns, Modifier.weight(1f))
    }
}

@Composable
private fun RankBoardCover(entry: BangumiRankEntry) {
    val colors = MiuixTheme.colorScheme
    Box(
        modifier = Modifier
            .width(72.dp)
            .aspectRatio(3f / 4f)
            .clip(HyperCornerShape(10.dp))
            .background(colors.surfaceContainerHigh),
    ) {
        AsyncImage(
            model = rememberImageRequest(entry.cover),
            contentDescription = entry.title,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
        if (entry.rank > 0) {
            RankMedalBadge(entry.rank, Modifier.align(Alignment.TopStart).padding(5.dp))
        }
        if (entry.vip) {
            RankVipBadge(Modifier.align(Alignment.TopEnd).padding(5.dp))
        }
    }
}

@Composable
private fun RankBoardInfo(
    entry: BangumiRankEntry,
    columns: Int,
    modifier: Modifier = Modifier,
) {
    val colors = MiuixTheme.colorScheme
    val compactStyle = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false))
    val subtitleLine = remember(entry.subtitle, entry.indexShow) {
        listOf(entry.subtitle, entry.indexShow).filter { it.isNotBlank() }.joinToString(" · ")
    }
    Column(
        modifier = modifier.heightIn(min = 96.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Column {
            Text(
                text = entry.title,
                color = colors.onBackground,
                style = compactStyle.copy(
                    fontSize = 14.5.sp,
                    lineHeight = 19.sp,
                    fontWeight = FontWeight.Medium,
                ),
                minLines = if (columns > 1) 2 else 1,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (entry.tag.isNotBlank()) {
                Spacer(Modifier.height(4.dp))
                AccentTagChip(entry.tag)
            } else if (entry.style.isNotBlank()) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = entry.style,
                    color = colors.onBackgroundVariant,
                    style = compactStyle.copy(fontSize = 11.sp, lineHeight = 14.sp),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = subtitleLine,
                color = colors.onBackgroundVariant,
                style = compactStyle.copy(fontSize = 11.5.sp, lineHeight = 15.sp),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (entry.rating.isNotBlank()) {
                Spacer(Modifier.width(8.dp))
                Text(
                    text = entry.rating,
                    color = Color(0xFFE87A24),
                    style = compactStyle.copy(
                        fontSize = 13.sp,
                        lineHeight = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        fontFeatureSettings = "tnum",
                    ),
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
internal fun RankBoardSkeletonGrid(columns: Int) {
    val cols = columns.coerceAtLeast(1)
    val rows = if (cols <= 1) 6 else 4
    val pulse = rememberSkeletonPulseAlpha("rank_board_skeleton")
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        repeat(rows) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                repeat(cols) {
                    RankBoardSkeletonCard(pulse, Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun RankBoardSkeletonCard(pulse: Float, modifier: Modifier = Modifier) {
    val colors = MiuixTheme.colorScheme
    val barShape = RoundedCornerShape(4.dp)
    Row(
        modifier = modifier
            .clip(FeedCardShape)
            .background(colors.surfaceContainer)
            .graphicsLayer { alpha = pulse }
            .padding(8.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Box(
            modifier = Modifier
                .width(72.dp)
                .aspectRatio(3f / 4f)
                .clip(HyperCornerShape(10.dp))
                .background(colors.surfaceContainerHigh),
        )
        Spacer(Modifier.width(10.dp))
        Column(
            modifier = Modifier.weight(1f).heightIn(min = 96.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Column {
                Box(Modifier.fillMaxWidth(0.86f).height(14.dp).clip(barShape).background(colors.surfaceContainerHigh))
                Spacer(Modifier.height(6.dp))
                Box(Modifier.fillMaxWidth(0.52f).height(14.dp).clip(barShape).background(colors.surfaceContainerHigh))
            }
            Box(Modifier.fillMaxWidth(0.68f).height(11.dp).clip(barShape).background(colors.surfaceContainerHigh))
        }
    }
}
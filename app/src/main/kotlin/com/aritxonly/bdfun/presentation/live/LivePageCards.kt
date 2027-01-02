package com.aritxonly.bdfun.presentation.live

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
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
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.aritxonly.bdfun.core.model.live.LiveCard
import com.aritxonly.bdfun.ui.AnchorBadge
import com.aritxonly.bdfun.ui.FeedCardShape
import com.aritxonly.bdfun.ui.FeedCardTopCoverShape
import com.aritxonly.bdfun.ui.rememberCoverBottomScrim
import com.aritxonly.bdfun.ui.rememberFeedCardHairline
import com.aritxonly.bdfun.ui.rememberImageRequest
import com.aritxonly.bdfun.ui.rememberPressScale
import com.aritxonly.bdfun.ui.reuseMediaCardLayer
import com.aritxonly.teakui.chrome.TeakLoadingIndicator
import com.aritxonly.teakui.icons.AppGlyph
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Show
import top.yukonga.miuix.kmp.theme.MiuixTheme

internal fun liveAnchorRowMinHeightDp(fontScale: Float): Float =
    maxOf(20f, 15f * fontScale.coerceAtLeast(0.5f) + 4f)

/** 直播卡片：对齐推荐页 1A+2A+3A 体系，封面承载人气与分区，底部仅保留 [主播] 主播名。 */
@Composable
internal fun LiveGridCard(live: LiveCard, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val colors = MiuixTheme.colorScheme
    val cardBorder = rememberFeedCardHairline()
    val interactionSource = remember { MutableInteractionSource() }
    val pressScale = rememberPressScale(interactionSource, pressedScale = 0.972f)

    Column(
        modifier = modifier
            .reuseMediaCardLayer()
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
            }
            .clip(FeedCardShape)
            .background(colors.surfaceContainer)
            .border(0.5.dp, cardBorder, FeedCardShape)
            .clickable(interactionSource = interactionSource, indication = null, onClick = onClick),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(FeedCardTopCoverShape)
                .background(colors.surfaceContainerHigh),
        ) {
            AsyncImage(
                model = rememberImageRequest(live.cover),
                contentDescription = live.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            LiveCoverOverlay(live)
        }
        LiveCardTextBlock(live)
    }
}

@Composable
private fun LiveCardTextBlock(live: LiveCard) {
    val colors = MiuixTheme.colorScheme
    val anchorMinHeight = liveAnchorRowMinHeightDp(LocalDensity.current.fontScale).dp
    val metaStyle = TextStyle(
        fontSize = 11.5.sp,
        lineHeight = 15.sp,
        fontFeatureSettings = "tnum",
        platformStyle = PlatformTextStyle(includeFontPadding = false),
    )
    Column(Modifier.padding(start = 10.dp, end = 10.dp, top = 8.dp, bottom = 8.dp)) {
        Text(
            text = live.title,
            color = colors.onBackground,
            minLines = 2,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            style = TextStyle(
                fontSize = 13.5.sp,
                lineHeight = 18.5.sp,
                letterSpacing = (-0.15).sp,
                fontWeight = FontWeight.Medium,
                platformStyle = PlatformTextStyle(includeFontPadding = false),
            ),
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(5.dp))
        Row(
            modifier = Modifier.fillMaxWidth().heightIn(min = anchorMinHeight),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AnchorBadge()
            Spacer(Modifier.width(5.dp))
            Text(
                text = live.uname,
                color = colors.onBackgroundVariant,
                style = metaStyle,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
        }
    }
}

@Composable
private fun BoxScope.LiveCoverOverlay(live: LiveCard) {
    if (live.watchedText.isBlank() && live.areaName.isBlank()) return
    val coverMetricStyle = TextStyle(
        fontSize = 10.5.sp,
        lineHeight = 12.5.sp,
        fontWeight = FontWeight.Medium,
        fontFeatureSettings = "tnum",
        shadow = Shadow(Color.Black.copy(alpha = 0.45f), Offset(0f, 1f), 3f),
        platformStyle = PlatformTextStyle(includeFontPadding = false),
    )
    Box(
        modifier = Modifier
            .align(Alignment.BottomCenter)
            .fillMaxWidth()
            .height(38.dp)
            .background(rememberCoverBottomScrim()),
    )
    Row(
        modifier = Modifier
            .align(Alignment.BottomCenter)
            .fillMaxWidth()
            .padding(horizontal = 7.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(modifier = Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
            if (live.watchedText.isNotBlank()) {
                AppGlyph(MiuixIcons.Symbol.Show, Color.White, size = 12.dp)
                Spacer(Modifier.width(3.dp))
                Text(
                    text = live.watchedText,
                    color = Color.White,
                    style = coverMetricStyle,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (live.areaName.isNotBlank()) {
            Spacer(Modifier.width(6.dp))
            Text(
                text = live.areaName,
                color = Color.White,
                style = coverMetricStyle,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

/** 整块骨架屏共享单个 InfiniteTransition，避免每张占位卡各开一套动画时钟。 */
internal fun LazyGridScope.liveSkeletonItems(columnCount: Int) {
    val cols = columnCount.coerceAtLeast(1)
    item(key = "live-skeleton", span = { GridItemSpan(maxLineSpan) }, contentType = "live_skeleton") {
        LiveSkeletonGrid(cols)
    }
}

@Composable
private fun LiveSkeletonGrid(columnCount: Int) {
    val transition = rememberInfiniteTransition(label = "live_skeleton_pulse")
    val pulse by transition.animateFloat(
        initialValue = 0.45f,
        targetValue = 0.85f,
        animationSpec = infiniteRepeatable(
            animation = tween(900, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "live_skeleton_alpha",
    )
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        repeat(3) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                repeat(columnCount) {
                    LiveSkeletonCard(pulse, Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun LiveSkeletonCard(pulse: Float, modifier: Modifier = Modifier) {
    val colors = MiuixTheme.colorScheme
    val barShape = RoundedCornerShape(4.dp)
    Column(
        modifier = modifier
            .clip(FeedCardShape)
            .background(colors.surfaceContainer)
            .graphicsLayer { alpha = pulse },
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .background(colors.surfaceContainerHigh),
        )
        Column(Modifier.padding(start = 10.dp, end = 10.dp, top = 10.dp, bottom = 10.dp)) {
            Box(Modifier.fillMaxWidth(0.9f).height(13.dp).clip(barShape).background(colors.surfaceContainerHigh))
            Spacer(Modifier.height(6.dp))
            Box(Modifier.fillMaxWidth(0.6f).height(13.dp).clip(barShape).background(colors.surfaceContainerHigh))
            Spacer(Modifier.height(10.dp))
            Box(Modifier.fillMaxWidth(0.45f).height(10.dp).clip(barShape).background(colors.surfaceContainerHigh))
        }
    }
}

@Composable
internal fun LiveFeedFooter(state: LivePageStateHolder, scope: CoroutineScope) {
    val colors = MiuixTheme.colorScheme
    val footerError = state.loadMoreError
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .padding(vertical = 10.dp)
            .then(
                if (footerError != null) Modifier.clickable { scope.launch { state.loadMore() } } else Modifier,
            ),
        contentAlignment = Alignment.Center,
    ) {
        if (state.loadingMore) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                TeakLoadingIndicator()
                Spacer(Modifier.height(6.dp))
                Text("正在加载更多…", color = colors.onBackgroundVariant, fontSize = 12.sp)
            }
        } else {
            Text(
                text = when {
                    footerError != null -> "$footerError · 点击重试"
                    state.endReached -> "没有更多了"
                    else -> "上滑加载更多"
                },
                color = colors.onBackgroundVariant,
                fontSize = 12.sp,
            )
        }
    }
}

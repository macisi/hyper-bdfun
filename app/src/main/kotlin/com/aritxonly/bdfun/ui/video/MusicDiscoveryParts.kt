package com.aritxonly.bdfun.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.aritxonly.bdfun.core.model.music.BgmDetail
import com.aritxonly.bdfun.core.model.music.BgmRecommendVideo
import com.aritxonly.bdfun.design.LocalBdFunTokens
import com.aritxonly.bdfun.design.hyperSheetCardColor
import com.aritxonly.teakui.icons.AppGlyph
import com.aritxonly.teakui.teakContainerShape
import com.aritxonly.teakui.theme.tabularNumbers
import com.kyant.shapes.Capsule
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.LikeFill
import top.yukonga.miuix.kmp.icon.symbol.Play
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
internal fun MusicWishPill(
    wished: Boolean,
    count: Long,
    onClick: () -> Unit,
    idleBackground: Color = MiuixTheme.colorScheme.background.copy(alpha = 0.35f),
) {
    val colors = MiuixTheme.colorScheme
    val tokens = LocalBdFunTokens.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .heightIn(min = 28.dp)
            .clip(Capsule())
            .background(if (wished) tokens.brandText.copy(alpha = 0.16f) else idleBackground)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 4.dp),
    ) {
        AppGlyph(MiuixIcons.Symbol.LikeFill, tint = if (wished) tokens.brandText else colors.onBackgroundVariant, size = 13.dp)
        Spacer(Modifier.width(4.dp))
        Text(
            text = if (count > 0L) formatCount(count) else "想听",
            color = if (wished) tokens.brandText else colors.onBackground,
            fontSize = 12.sp,
            fontWeight = if (wished) FontWeight.SemiBold else FontWeight.Normal,
            style = TextStyle().tabularNumbers(),
        )
    }
}

@Composable
internal fun MusicHeroMetricsStrip(
    detail: BgmDetail,
    onOpenMv: (String) -> Unit,
    onToggleWish: () -> Unit,
) {
    val colors = MiuixTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(teakContainerShape(14.dp))
            .background(colors.background.copy(alpha = 0.24f))
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (detail.hotScore > 0L) MusicMiniMetric("热度", formatCount(detail.hotScore))
        if (detail.relationCount > 0L) MusicMiniMetric("稿件", formatCount(detail.relationCount))
        MusicWishPill(detail.wishListen, detail.wishCount, onToggleWish)
        Spacer(Modifier.weight(1f))
        if (detail.mvBvid.isNotBlank()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .heightIn(min = 28.dp)
                    .clip(Capsule())
                    .background(colors.background.copy(alpha = 0.45f))
                    .clickable { onOpenMv(detail.mvBvid) }
                    .padding(horizontal = 10.dp, vertical = 4.dp),
            ) {
                AppGlyph(MiuixIcons.Symbol.Play, tint = colors.onBackground, size = 12.dp)
                Spacer(Modifier.width(3.dp))
                Text("原MV", color = colors.onBackground, fontSize = 11.5.sp, fontWeight = FontWeight.Medium)
            }
        }
    }
}

@Composable
internal fun MusicHeroRankChips(detail: BgmDetail) {
    if (detail.musicRank.isBlank() && detail.recreationRank.isBlank()) return
    val tokens = LocalBdFunTokens.current
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        if (detail.musicRank.isNotBlank()) {
            MusicRankChip("热歌榜 ${detail.musicRank}", tokens.brandText)
        }
        if (detail.recreationRank.isNotBlank()) {
            MusicRankChip("二创榜 ${detail.recreationRank}", tokens.brandText)
        }
    }
}

@Composable
private fun MusicRankChip(text: String, accent: Color) {
    Text(
        text = text,
        color = accent,
        fontSize = 11.sp,
        fontWeight = FontWeight.SemiBold,
        maxLines = 1,
        modifier = Modifier
            .clip(Capsule())
            .background(accent.copy(alpha = 0.14f))
            .padding(horizontal = 8.dp, vertical = 3.dp),
    )
}

@Composable
private fun MusicMiniMetric(label: String, value: String) {
    val colors = MiuixTheme.colorScheme
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("$label ", color = colors.onBackgroundVariant, fontSize = 11.5.sp)
        Text(value, color = colors.onBackground, fontSize = 12.5.sp, fontWeight = FontWeight.Medium, style = TextStyle().tabularNumbers())
    }
}

@Composable
internal fun MusicRecommendVideoCard(video: BgmRecommendVideo, onClick: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(teakContainerShape(14.dp))
            .background(hyperSheetCardColor())
            .clickable(onClick = onClick),
    ) {
        MusicRecommendCover(video)
        MusicRecommendMeta(video)
    }
}

@Composable
private fun MusicRecommendCover(video: BgmRecommendVideo) {
    Box(modifier = Modifier.fillMaxWidth().aspectRatio(16f / 10f)) {
        AsyncImage(
            model = video.cover,
            contentDescription = video.title,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
        if (video.coverMark.isNotBlank()) {
            Text(
                text = video.coverMark,
                color = Color.White,
                fontSize = 10.5.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(6.dp)
                    .clip(Capsule())
                    .background(LocalBdFunTokens.current.brandText.copy(alpha = 0.92f))
                    .padding(horizontal = 7.dp, vertical = 2.dp),
            )
        }
        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.68f))))
                .padding(horizontal = 6.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(formatCount(video.play), color = Color.White, fontSize = 10.5.sp, style = TextStyle().tabularNumbers())
            if (video.danmaku > 0L) {
                Spacer(Modifier.width(6.dp))
                Text("弹幕 ${formatCount(video.danmaku)}", color = Color.White.copy(alpha = 0.9f), fontSize = 10.5.sp, style = TextStyle().tabularNumbers())
            }
            if (video.duration > 0) {
                Spacer(Modifier.weight(1f))
                Text(formatDuration(video.duration), color = Color.White, fontSize = 10.5.sp, style = TextStyle().tabularNumbers())
            }
        }
    }
}

@Composable
private fun MusicRecommendMeta(video: BgmRecommendVideo) {
    val colors = MiuixTheme.colorScheme
    val lineHeightSp = (12.5f * LocalDensity.current.fontScale * 1.32f).coerceAtLeast(16.5f).sp
    Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = video.title,
            color = colors.onBackground,
            fontSize = 12.5.sp,
            lineHeight = lineHeightSp,
            minLines = 2,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = video.ownerName,
                color = colors.onBackgroundVariant,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            if (video.badgeLabel.isNotBlank()) {
                Text(
                    text = video.badgeLabel,
                    color = LocalBdFunTokens.current.brandText,
                    fontSize = 10.sp,
                    maxLines = 1,
                    modifier = Modifier
                        .clip(Capsule())
                        .background(LocalBdFunTokens.current.brandText.copy(alpha = 0.14f))
                        .padding(horizontal = 5.dp, vertical = 1.dp),
                )
            }
        }
    }
}

@Composable
internal fun MusicStateMessage(message: String, actionLabel: String?, onAction: (() -> Unit)?) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(text = message, color = MiuixTheme.colorScheme.onBackgroundVariant, fontSize = 13.sp)
        if (actionLabel != null && onAction != null) {
            Button(onClick = onAction, cornerRadius = 18.dp) {
                Text(actionLabel, fontSize = 13.sp)
            }
        }
    }
}

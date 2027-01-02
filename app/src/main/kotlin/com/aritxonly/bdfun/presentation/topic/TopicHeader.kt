package com.aritxonly.bdfun

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.aritxonly.bdfun.core.domain.parseHexColorArgbOrNull
import com.aritxonly.bdfun.core.model.topic.RelatedTopicItem
import com.aritxonly.bdfun.core.model.topic.TopicSortOption
import com.aritxonly.bdfun.design.LocalBdFunTokens
import com.aritxonly.bdfun.feature.topic.application.TopicUiState
import com.aritxonly.bdfun.ui.formatCount
import com.aritxonly.teakui.chrome.centeredListWidth
import com.aritxonly.teakui.icons.AppGlyph
import com.aritxonly.teakui.theme.tabularNumbers
import com.kyant.shapes.Capsule
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.ChevronForward
import top.yukonga.miuix.kmp.icon.symbol.LikeFill
import top.yukonga.miuix.kmp.icon.symbol.StarFill
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 话题顶部全宽渐变头：将 `backColorHex` 按低透明度混入当前底画布，
 * 保证任意极端主题色下文字和状态栏图标都维持 ≥ 4.5:1 对比度；正文内容在宽屏居中限宽。
 */
@Composable
internal fun TopicHeroHeader(
    state: TopicUiState,
    topPadding: Dp,
    canvasColor: Color,
    onOpenCreator: (Long) -> Unit,
    onOpenRelatedTopic: (Long, String) -> Unit,
    onToggleLike: () -> Unit,
    onToggleFavorite: () -> Unit,
    onSelectSort: (Int) -> Unit,
) {
    val colors = MiuixTheme.colorScheme
    val isDark = canvasColor.luminance() < 0.5f
    val rawAccent = remember(state.detail?.backColorHex) {
        parseHexColorArgbOrNull(state.detail?.backColorHex.orEmpty())?.let { Color(it) }
    } ?: colors.primary
    val topTint = lerp(canvasColor, rawAccent, if (isDark) 0.28f else 0.16f)
    var descExpanded by remember(state.topicId) { mutableStateOf(false) }
    val detail = state.detail

    Box(modifier = Modifier.fillMaxWidth().background(canvasColor)) {
        TopicHeroBackdrop(detail?.headImgUrl.orEmpty(), isDark, topTint, canvasColor, Modifier.matchParentSize())
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = topPadding + 8.dp, bottom = 10.dp)
                .centeredListWidth()
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            detail?.creator?.takeIf { it.name.isNotBlank() }?.let { TopicCreatorChip(it.uid, it.name, it.face, onOpenCreator) }
            Text(text = "# ${state.displayTitle}", color = colors.onBackground, fontSize = 24.sp, lineHeight = 30.sp, fontWeight = FontWeight.Bold)
            detail?.description?.takeIf { it.isNotBlank() }?.let { desc ->
                Text(
                    text = desc,
                    color = colors.onBackgroundVariant,
                    fontSize = 13.5.sp,
                    lineHeight = 19.5.sp,
                    maxLines = if (descExpanded) Int.MAX_VALUE else 3,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.clickable { descExpanded = !descExpanded },
                )
            }
            if (detail != null) {
                TopicStatsRow(detail.viewCount, detail.discussCount, detail.likeCount, detail.favCount, detail.isLiked, detail.isFaved, onToggleLike, onToggleFavorite)
            }
            if (state.relatedTopics.isNotEmpty()) RelatedTopicsRow(state.relatedTopics, onOpenRelatedTopic)
            if (state.sortOptions.size > 1) TopicSortRow(state.sortOptions, state.selectedSortBy, onSelectSort)
        }
    }
}

@Composable
private fun TopicHeroBackdrop(bannerUrl: String, isDark: Boolean, topTint: Color, canvasColor: Color, modifier: Modifier) {
    if (bannerUrl.isNotBlank()) {
        AsyncImage(
            model = bannerUrl,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = modifier.alpha(if (isDark) 0.20f else 0.12f),
        )
    }
    Box(
        modifier = modifier.background(
            Brush.verticalGradient(listOf(topTint.copy(alpha = if (bannerUrl.isNotBlank()) 0.86f else 1f), canvasColor)),
        ),
    )
}

@Composable
private fun TopicCreatorChip(uid: Long, name: String, face: String, onOpenCreator: (Long) -> Unit) {
    val colors = MiuixTheme.colorScheme
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.clip(Capsule()).clickable(enabled = uid > 0L) { onOpenCreator(uid) }.padding(end = 8.dp, top = 2.dp, bottom = 2.dp),
    ) {
        if (face.isNotBlank()) {
            AsyncImage(model = face, contentDescription = name, contentScale = ContentScale.Crop, modifier = Modifier.size(22.dp).clip(CircleShape))
            Spacer(Modifier.width(6.dp))
        }
        Text(text = "$name 发起", color = colors.onBackgroundVariant, fontSize = 12.5.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun TopicStatsRow(
    viewCount: Long,
    discussCount: Long,
    likeCount: Long,
    favCount: Long,
    isLiked: Boolean,
    isFaved: Boolean,
    onToggleLike: () -> Unit,
    onToggleFavorite: () -> Unit,
) {
    val colors = MiuixTheme.colorScheme
    val accent = LocalBdFunTokens.current.brandText
    val pillBg = colors.surfaceContainer.copy(alpha = if (colors.background.luminance() < 0.5f) 0.9f else 0.72f)
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = "${formatCount(viewCount)}浏览 · ${formatCount(discussCount)}讨论",
            color = colors.onBackgroundVariant,
            fontSize = 12.5.sp,
            style = TextStyle().tabularNumbers(),
            modifier = Modifier.weight(1f),
        )
        TopicActionCounter(if (isLiked) accent.copy(alpha = 0.16f) else pillBg, onToggleLike) {
            AppGlyph(MiuixIcons.Symbol.LikeFill, tint = if (isLiked) accent else colors.onBackgroundVariant, size = 13.dp)
            Spacer(Modifier.width(4.dp))
            Text(
                text = if (likeCount > 0L) formatCount(likeCount) else "点赞",
                color = if (isLiked) accent else colors.onBackground,
                fontSize = 12.sp,
                fontWeight = if (isLiked) FontWeight.SemiBold else FontWeight.Normal,
                style = TextStyle().tabularNumbers(),
            )
        }
        TopicActionCounter(if (isFaved) accent.copy(alpha = 0.16f) else pillBg, onToggleFavorite) {
            AppGlyph(MiuixIcons.Symbol.StarFill, tint = if (isFaved) accent else colors.onBackgroundVariant, size = 13.dp)
            Spacer(Modifier.width(4.dp))
            Text(
                text = if (favCount > 0L) formatCount(favCount) else "收藏",
                color = if (isFaved) accent else colors.onBackground,
                fontSize = 12.sp,
                fontWeight = if (isFaved) FontWeight.SemiBold else FontWeight.Normal,
                style = TextStyle().tabularNumbers(),
            )
        }
    }
}

@Composable
private fun TopicActionCounter(background: Color, onClick: () -> Unit, content: @Composable () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.heightIn(min = 28.dp).clip(Capsule()).background(background).clickable(onClick = onClick).padding(horizontal = 10.dp, vertical = 5.dp),
    ) { content() }
}

@Composable
private fun RelatedTopicsRow(
    topics: List<RelatedTopicItem>,
    onOpen: (Long, String) -> Unit,
) {
    val colors = MiuixTheme.colorScheme
    val pillBg = colors.surfaceContainer.copy(alpha = 0.72f)
    Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        topics.forEach { topic ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .heightIn(min = 28.dp)
                    .clip(Capsule())
                    .background(pillBg)
                    .clickable { onOpen(topic.id, topic.name) }
                    .padding(horizontal = 10.dp, vertical = 5.dp),
            ) {
                Text("#", color = colors.onBackgroundVariant, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.width(3.dp))
                Text(topic.name, color = colors.onBackground, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.width(2.dp))
                AppGlyph(MiuixIcons.Symbol.ChevronForward, tint = colors.onBackgroundVariant, size = 11.dp)
            }
        }
    }
}

@Composable
private fun TopicSortRow(
    options: List<TopicSortOption>,
    selectedSortBy: Int,
    onSelect: (Int) -> Unit,
) {
    val colors = MiuixTheme.colorScheme
    val accent = LocalBdFunTokens.current.brandText
    Row(
        modifier = Modifier.padding(top = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        options.forEach { option ->
            val selected = option.sortBy == selectedSortBy
            val bg = if (selected) accent.copy(alpha = 0.14f) else colors.surfaceContainer.copy(alpha = 0.72f)
            val fg = if (selected) accent else colors.onBackgroundVariant
            Box(
                modifier = Modifier
                    .clip(Capsule())
                    .background(bg)
                    .clickable { onSelect(option.sortBy) }
                    .padding(horizontal = 14.dp, vertical = 6.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = option.label,
                    color = fg,
                    fontSize = 13.sp,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                )
            }
        }
    }
}

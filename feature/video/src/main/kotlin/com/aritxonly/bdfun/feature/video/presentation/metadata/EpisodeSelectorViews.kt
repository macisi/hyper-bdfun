package com.aritxonly.bdfun.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aritxonly.bdfun.core.domain.EpisodeCatalogItem
import com.aritxonly.bdfun.core.domain.isEpisodeCatalogItemActive
import com.aritxonly.bdfun.design.BdFunPalette
import com.aritxonly.bdfun.design.BindLazyScrollLimitFeedback
import com.aritxonly.bdfun.design.HyperCornerShape
import com.aritxonly.bdfun.design.hyperSheetCardColor
import com.aritxonly.teakui.theme.LocalTeakContentColors
import com.aritxonly.teakui.theme.rememberTeakTapFeedback
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
internal fun EpisodeInlineBadge(badge: String, modifier: Modifier = Modifier) {
    if (badge.isBlank()) return
    val colors = MiuixTheme.colorScheme
    val isDark = colors.background.luminance() < 0.5f
    val accent = when {
        "限免" in badge -> if (isDark) Color(0xFFFFB74D) else Color(0xFFD97706)
        "预告" in badge || "PV" in badge -> colors.onBackgroundVariant
        else -> BdFunPalette.MediaAccent
    }
    Text(
        text = badge,
        color = accent,
        fontSize = 10.sp,
        lineHeight = 12.sp,
        fontWeight = FontWeight.Medium,
        style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
        maxLines = 1,
        modifier = modifier
            .clip(HyperCornerShape(6.dp))
            .background(accent.copy(alpha = if (isDark) 0.20f else 0.12f))
            .padding(horizontal = 5.dp, vertical = 2.dp),
    )
}

@Composable
internal fun EpisodeCompactGridCard(
    item: EpisodeCatalogItem,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MiuixTheme.colorScheme
    val isDark = colors.background.luminance() < 0.5f
    val accent = BdFunPalette.MediaAccent
    val tapFeedback = rememberTeakTapFeedback()
    val fontScale = LocalDensity.current.fontScale.coerceAtLeast(1f)
    val subLine = item.secondaryLabel.ifBlank { formatPlayTime(item.duration * 1000L) }
    val shape = HyperCornerShape(14.dp)
    val cardColor = hyperSheetCardColor()
    val container = when {
        active -> accent.copy(alpha = if (isDark) 0.16f else 0.10f)
        else -> cardColor
    }
    val border = when {
        active && isDark -> BorderStroke(0.75.dp, accent.copy(alpha = 0.30f))
        !active && isDark -> BorderStroke(0.5.dp, colors.outline.copy(alpha = 0.18f))
        else -> null
    }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = (58 * fontScale.coerceAtMost(1.25f)).dp)
            .clip(shape)
            .background(container)
            .then(if (border != null) Modifier.border(border, shape) else Modifier)
            .clickable(interactionSource = null, indication = null) { tapFeedback(); onClick() }
            .padding(horizontal = 14.dp, vertical = 11.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (active) CollectionPulse(accent)
            Text(
                text = item.primaryLabel,
                color = if (active) accent else colors.onBackground,
                fontSize = 13.5.sp,
                lineHeight = 18.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            EpisodeInlineBadge(item.badge)
        }
        Text(
            text = subLine,
            color = if (active) accent.copy(alpha = 0.78f) else colors.onBackgroundVariant,
            fontSize = 11.5.sp,
            lineHeight = 15.sp,
            minLines = 1,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
internal fun EpisodeNumberGridCell(
    item: EpisodeCatalogItem,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MiuixTheme.colorScheme
    val isDark = colors.background.luminance() < 0.5f
    val accent = BdFunPalette.MediaAccent
    val tapFeedback = rememberTeakTapFeedback()
    val shape = HyperCornerShape(12.dp)
    val cardColor = hyperSheetCardColor()
    val container = when {
        active -> accent.copy(alpha = if (isDark) 0.16f else 0.10f)
        else -> cardColor
    }
    val border = if (active && isDark) BorderStroke(0.75.dp, accent.copy(alpha = 0.30f)) else null
    Box(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(shape)
            .background(container)
            .then(if (border != null) Modifier.border(border, shape) else Modifier)
            .clickable(interactionSource = null, indication = null) { tapFeedback(); onClick() }
            .padding(horizontal = 6.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = item.primaryLabel,
            color = if (active) accent else colors.onBackground,
            fontSize = 13.sp,
            lineHeight = 16.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
internal fun EpisodeCoverListRow(
    item: EpisodeCatalogItem,
    active: Boolean,
    onClick: () -> Unit,
    coverSlot: @Composable (String, Modifier) -> Unit,
) {
    val colors = MiuixTheme.colorScheme
    val isDark = colors.background.luminance() < 0.5f
    val accent = BdFunPalette.MediaAccent
    val tapFeedback = rememberTeakTapFeedback()
    val dateLabel = if (item.pubdate > 0L) com.aritxonly.bdfun.core.common.formatDate(item.pubdate) else "未知日期"
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(HyperCornerShape(14.dp))
            .background(if (active) accent.copy(alpha = if (isDark) 0.14f else 0.08f) else Color.Transparent)
            .clickable(interactionSource = null, indication = null) { tapFeedback(); onClick() }
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        coverSlot(
            item.cover,
            Modifier.width(112.dp).height(63.dp).clip(HyperCornerShape(8.dp)),
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = item.fullTitle,
                color = if (active) accent else colors.onBackground,
                fontSize = 13.5.sp,
                lineHeight = 18.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                EpisodeInlineBadge(item.badge)
                Text(
                    text = "$dateLabel · ${formatPlayTime(item.duration * 1000L)}",
                    color = colors.onBackgroundVariant,
                    fontSize = 11.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (active) {
            Spacer(Modifier.width(6.dp))
            CollectionPulse(accent)
        }
    }
}

@Composable
internal fun VideoEpisodeQuickStrip(
    items: List<EpisodeCatalogItem>,
    currentCid: Long,
    currentBvid: String,
    onSelect: (EpisodeCatalogItem) -> Unit,
) {
    val colors = MiuixTheme.colorScheme
    val surface = LocalTeakContentColors.current.background
    val listState = rememberLazyListState()
    BindLazyScrollLimitFeedback(listState, isVertical = false)
    val activeIdx = items.indexOfFirst { isEpisodeCatalogItemActive(it, currentCid, currentBvid) }
    LaunchedEffect(activeIdx, items.size) {
        if (activeIdx >= 0 && items.isNotEmpty()) {
            listState.scrollToItem((activeIdx - 1).coerceAtLeast(0))
        }
    }
    val leftAlpha by androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (listState.canScrollBackward) 1f else 0f,
        animationSpec = androidx.compose.animation.core.tween(180),
        label = "epStripLeft",
    )
    val rightAlpha by androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (listState.canScrollForward) 1f else 0f,
        animationSpec = androidx.compose.animation.core.tween(180),
        label = "epStripRight",
    )
    Box(modifier = Modifier.fillMaxWidth()) {
        LazyRow(
            state = listState,
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 0.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            itemsIndexed(items, key = { idx, item -> "qs-${item.cid}-$idx" }) { idx, item ->
                QuickStripCard(item = item, active = idx == activeIdx, onClick = { onSelect(item) })
            }
        }
        QuickStripEdgeFade(Modifier.align(Alignment.CenterStart), surface, leftToRight = true, alpha = leftAlpha)
        QuickStripEdgeFade(Modifier.align(Alignment.CenterEnd), surface, leftToRight = false, alpha = rightAlpha)
    }
}

@Composable
private fun QuickStripCard(
    item: EpisodeCatalogItem,
    active: Boolean,
    onClick: () -> Unit,
) {
    val colors = MiuixTheme.colorScheme
    val isDark = colors.background.luminance() < 0.5f
    val accent = BdFunPalette.MediaAccent
    val tapFeedback = rememberTeakTapFeedback()
    val hasSub = item.secondaryLabel.isNotBlank()
    Column(
        modifier = Modifier
            .width(if (hasSub) 152.dp else 132.dp)
            .heightIn(min = 56.dp)
            .clip(HyperCornerShape(12.dp))
            .background(
                if (active) accent.copy(alpha = if (isDark) 0.16f else 0.10f)
                else LocalTeakContentColors.current.groupedBackground,
            )
            .clickable(interactionSource = null, indication = null) { tapFeedback(); onClick() }
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (active) CollectionPulse(accent)
            Text(
                text = item.primaryLabel,
                color = if (active) accent else colors.onBackground,
                fontSize = 12.5.sp,
                lineHeight = 16.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            EpisodeInlineBadge(item.badge)
        }
        Text(
            text = item.secondaryLabel.ifBlank { formatPlayTime(item.duration * 1000L) },
            color = if (active) accent.copy(alpha = 0.78f) else colors.onBackgroundVariant,
            fontSize = 11.sp,
            lineHeight = 14.sp,
            minLines = 1,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun QuickStripEdgeFade(
    modifier: Modifier,
    surface: Color,
    leftToRight: Boolean,
    alpha: Float,
) {
    val brush = Brush.horizontalGradient(
        if (leftToRight) listOf(surface, surface.copy(alpha = 0f))
        else listOf(surface.copy(alpha = 0f), surface),
    )
    Box(
        modifier = modifier
            .width(6.dp)
            .height(56.dp)
            .graphicsLayer { this.alpha = alpha }
            .background(brush),
    )
}

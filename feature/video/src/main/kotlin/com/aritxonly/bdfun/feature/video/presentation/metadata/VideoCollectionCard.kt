package com.aritxonly.bdfun.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import com.aritxonly.bdfun.core.domain.episodesToCatalogItems
import com.aritxonly.bdfun.core.domain.partitionEpisodeSections
import com.aritxonly.bdfun.core.domain.resolveInitialSectionIndex
import com.aritxonly.bdfun.core.model.video.VideoEpisode
import com.aritxonly.teakui.theme.LocalTeakContentColors
import com.aritxonly.teakui.icons.AppGlyph
import com.aritxonly.teakui.teakContainerShape
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Add
import top.yukonga.miuix.kmp.icon.symbol.Ok
import top.yukonga.miuix.kmp.theme.MiuixTheme

data class VideoCollectionSubscription(val subscribed: Boolean, val enabled: Boolean, val onToggle: () -> Unit)

@Composable
internal fun VideoCollectionCard(
    title: String,
    episodes: List<VideoEpisode>,
    currentCid: Long,
    currentBvid: String,
    maxSheetHeight: Dp,
    slots: VideoDetailTailSlots,
    subscription: VideoCollectionSubscription? = null,
    isPgc: Boolean = false,
    updateDesc: String = "",
    onSelect: (VideoEpisode) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    val catalogItems = remember(episodes) { episodesToCatalogItems(episodes) }
    val sections = remember(catalogItems) { partitionEpisodeSections(catalogItems) }
    val activeSectionIdx = remember(sections, currentCid, currentBvid) {
        resolveInitialSectionIndex(sections, currentCid, currentBvid)
    }
    val activeSectionItems = sections.getOrNull(activeSectionIdx)?.items ?: catalogItems
    val currentSectionIndex = activeSectionItems.indexOfFirst {
        (currentCid > 0L && it.cid == currentCid) || (currentBvid.isNotBlank() && it.bvid == currentBvid)
    }.coerceAtLeast(0)
    Column(Modifier.fillMaxWidth()) {
        Column(
            Modifier.fillMaxWidth()
                .clip(teakContainerShape(14.dp))
                .background(LocalTeakContentColors.current.groupedBackground),
        ) {
            VideoCollectionHeader(
                title = title,
                count = activeSectionItems.size.coerceAtLeast(episodes.size),
                currentIndex = currentSectionIndex,
                isPgc = isPgc,
                updateDesc = updateDesc,
            ) { open = true }
        }
        if (activeSectionItems.size > 1) {
            Spacer(Modifier.height(8.dp))
            VideoEpisodeQuickStrip(
                items = activeSectionItems,
                currentCid = currentCid,
                currentBvid = currentBvid,
                onSelect = { item -> episodes.getOrNull(item.index)?.let(onSelect) },
            )
        }
    }
    val subscribeAction: (@Composable () -> Unit)? = subscription?.let { { CollectionSubscriptionButton(it) } }
    EpisodeSelectorSheet(
        show = open,
        config = EpisodeSelectorConfig(
            title = if (isPgc) "选集" else title,
            subtitle = updateDesc.ifBlank { if (isPgc) title else "" },
            isPgc = isPgc,
            currentCid = currentCid,
            currentBvid = currentBvid,
        ),
        items = catalogItems,
        maxBodyHeight = maxSheetHeight,
        coverSlot = slots.cover,
        collectionRow = { index, active, onClick ->
            slots.collectionRow(episodes[index], active, onClick)
        },
        startAction = subscribeAction,
        onDismiss = { open = false },
        onSelect = { item ->
            open = false
            episodes.getOrNull(item.index)?.let(onSelect)
        },
    )
}

@Composable
private fun CollectionSubscriptionButton(subscription: VideoCollectionSubscription) {
    val colors = MiuixTheme.colorScheme
    val foreground = if (subscription.subscribed) colors.onBackgroundVariant else colors.primary
    val iconSize = with(LocalDensity.current) { 13.sp.toDp() }
    Row(
        Modifier.heightIn(min = 29.dp)
            .clickable(enabled = subscription.enabled, interactionSource = null, indication = null, onClick = subscription.onToggle)
            .padding(horizontal = 4.dp, vertical = 5.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        AppGlyph(if (subscription.subscribed) MiuixIcons.Symbol.Ok else MiuixIcons.Symbol.Add, foreground, size = iconSize)
        Text(
            text = if (subscription.subscribed) "已订阅" else "订阅",
            color = foreground,
            fontSize = 12.sp,
            lineHeight = 15.sp,
            style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
            maxLines = 1,
        )
    }
}

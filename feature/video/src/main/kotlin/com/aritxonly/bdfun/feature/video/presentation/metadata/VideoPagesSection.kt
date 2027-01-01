package com.aritxonly.bdfun.ui

import com.aritxonly.teakui.icons.AdaptiveTeakUIIcons.Companion.current as teakIcons
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aritxonly.bdfun.core.domain.pagesToCatalogItems
import com.aritxonly.bdfun.core.model.video.VideoDetail
import com.aritxonly.bdfun.core.model.video.VideoPage
import com.aritxonly.teakui.icons.AppGlyph
import com.aritxonly.teakui.theme.rememberTeakTapFeedback
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 分 P 入口：卡片左上角「分P」，右上角 Miuix 右箭头；点开是整页分 P 列表。
 */
@Composable
internal fun VideoPagesSection(
    detail: VideoDetail,
    currentCid: Long,
    onPage: (VideoPage) -> Unit,
    cover: @Composable (String, Modifier) -> Unit,
    maxBodyHeight: androidx.compose.ui.unit.Dp,
) {
    val tapFeedback = rememberTeakTapFeedback()
    var open by remember { mutableStateOf(false) }
    val colors = MiuixTheme.colorScheme
    val currentPart = detail.pages.firstOrNull { it.cid == currentCid }
        ?.let { it.part.ifBlank { "P${it.page}" } }
        .orEmpty()
    Column(Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(interactionSource = null, indication = null) { tapFeedback(); open = true }
                .padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("分P", color = colors.onBackground, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            Spacer(Modifier.width(6.dp))
            if (currentPart.isNotBlank()) {
                Text(
                    text = "播放中：$currentPart",
                    color = colors.onBackgroundVariant,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
            } else {
                Spacer(Modifier.weight(1f))
            }
            Spacer(Modifier.width(6.dp))
            Text("共${detail.pages.size}P", color = colors.onBackgroundVariant, fontSize = 12.sp)
            Spacer(Modifier.width(4.dp))
            AppGlyph(teakIcons.ChevronForward, colors.onBackgroundVariant, size = 17.dp)
        }
        Spacer(Modifier.height(6.dp))
        VideoPageStrip(pages = detail.pages, currentCid = currentCid, onSelect = onPage)
    }
    VideoPagesSheet(
        show = open,
        title = "分P",
        pages = detail.pages,
        currentIndex = detail.pages.indexOfFirst { it.cid == currentCid }.coerceAtLeast(0),
        fallbackCover = detail.cover,
        publishDate = detail.pubdate,
        onDismiss = { open = false },
        onPage = {
            open = false
            onPage(it)
        },
        cover = cover,
        maxBodyHeight = maxBodyHeight,
    )
}

@Composable
internal fun VideoPagesSheet(
    show: Boolean,
    title: String,
    pages: List<VideoPage>,
    currentIndex: Int,
    fallbackCover: String,
    publishDate: Long,
    collectionRow: (@Composable (Int, Boolean, () -> Unit) -> Unit)? = null,
    onDismiss: () -> Unit,
    onPage: (VideoPage) -> Unit,
    cover: @Composable (String, Modifier) -> Unit,
    maxBodyHeight: androidx.compose.ui.unit.Dp,
    startAction: (@Composable () -> Unit)? = null,
) {
    val catalogItems = remember(pages, fallbackCover, publishDate) {
        pagesToCatalogItems(pages, fallbackCover, publishDate)
    }
    val currentCid = pages.getOrNull(currentIndex)?.cid ?: 0L
    EpisodeSelectorSheet(
        show = show,
        config = EpisodeSelectorConfig(title = title, isPgc = false, currentCid = currentCid),
        items = catalogItems,
        maxBodyHeight = maxBodyHeight,
        coverSlot = cover,
        collectionRow = collectionRow,
        startAction = startAction,
        onDismiss = onDismiss,
        onSelect = { item -> pages.getOrNull(item.index)?.let(onPage) },
    )
}

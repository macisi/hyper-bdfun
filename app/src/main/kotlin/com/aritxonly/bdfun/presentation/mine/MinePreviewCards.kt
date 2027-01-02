package com.aritxonly.bdfun.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.aritxonly.bdfun.core.common.formatVideoPublishTime
import com.aritxonly.bdfun.core.model.library.HistoryItem
import com.aritxonly.bdfun.core.model.video.VideoItem
import com.aritxonly.bdfun.design.HyperCornerShape
import com.aritxonly.bdfun.feature.library.application.historyProgress
import com.aritxonly.bdfun.feature.mine.application.MinePreviewKind
import com.aritxonly.bdfun.feature.mine.application.MinePreviewSection
import com.aritxonly.bdfun.feature.mine.application.mineVideo
import com.aritxonly.bdfun.presentation.common.FullBleedRow
import com.aritxonly.teakui.icons.AdaptiveTeakUIIcons.Companion.current as teakIcons
import com.aritxonly.teakui.icons.AppGlyph
import com.aritxonly.teakui.teakContainerShape
import com.aritxonly.teakui.theme.TeakUiStyle
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
internal fun MinePreviewCard(
    kind: MinePreviewKind,
    section: MinePreviewSection,
    navigation: MineNavigation,
    prepareQueue: (List<VideoItem>, String) -> Unit,
    openLikes: () -> Unit,
    retry: () -> Unit,
) {
    val openAll = when (kind) {
        MinePreviewKind.Likes -> openLikes
        MinePreviewKind.History -> navigation.onOpenHistory
        MinePreviewKind.Favorites -> navigation.onOpenLibrary
        MinePreviewKind.WatchLater -> navigation.onOpenWatchLater
    }
    val title = when (kind) {
        MinePreviewKind.Likes -> "最近点赞"
        MinePreviewKind.History -> "历史记录"
        MinePreviewKind.Favorites -> "我的收藏"
        MinePreviewKind.WatchLater -> "稍后再看"
    }

    Column(verticalArrangement = Arrangement.spacedBy(TeakUiStyle.design.itemSpacing(12.dp, 6.dp))) {
        MinePreviewHeader(title, openAll)
        Column(
            Modifier
                .fillMaxWidth()
                .clip(TeakUiStyle.design.cardShape(teakContainerShape(22.dp)))
                .background(MiuixTheme.colorScheme.surfaceContainer)
                .padding(16.dp),
        ) {
            MinePreviewBody(kind, section, navigation, openAll, prepareQueue, retry)
        }
    }
}

@Composable
internal fun MinePreviewHeader(title: String, onClick: () -> Unit) {
    val color = MiuixTheme.colorScheme.onBackgroundVariant
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(interactionSource = null, indication = null, onClick = onClick)
            .padding(horizontal = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, Modifier.weight(1f), fontSize = 12.sp, color = color)
        Text("查看全部", fontSize = 12.sp, color = color)
        Spacer(Modifier.width(4.dp))
        AppGlyph(teakIcons.ChevronForward, color, size = 14.dp)
    }
}

@Composable
private fun MinePreviewBody(
    kind: MinePreviewKind,
    section: MinePreviewSection,
    navigation: MineNavigation,
    openAll: () -> Unit,
    prepareQueue: (List<VideoItem>, String) -> Unit,
    retry: () -> Unit,
) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val videoWidth = ((maxWidth - 12.dp).coerceAtLeast(0.dp) / 2).coerceAtMost(180.dp)
        val density = LocalDensity.current
        val textHeight = with(density) { 18.sp.toDp() * 2 + 16.sp.toDp() + 8.dp }
        val bodyHeight = videoWidth / (16f / 9f) + textHeight + 12.dp
        // 固定的是与实际内容相同的预留高度；字体缩放和窗口宽度仍参与尺寸计算。
        Box(Modifier.fillMaxWidth().height(bodyHeight), contentAlignment = Alignment.Center) {
            when {
                !section.loaded && section.error != null -> Text(
                    "加载失败，点击重试",
                    Modifier.clickable(onClick = retry).padding(12.dp),
                    color = MiuixTheme.colorScheme.primary,
                    fontSize = 13.sp,
                )
                !section.loaded -> MiuixLoadingRow(verticalPadding = 0.dp)
                kind == MinePreviewKind.Favorites -> MineFolderPreviews(section, openAll, videoWidth)
                kind == MinePreviewKind.Likes && section.entries.isEmpty() ->
                    MinePreviewMessage("暂无最近点赞的视频")
                section.entries.isEmpty() -> MinePreviewMessage(
                    if (kind == MinePreviewKind.History) "还没有观看记录" else "还没有待看视频",
                )
                else -> MineVideoPreviews(section, kind == MinePreviewKind.History, navigation, prepareQueue, videoWidth)
            }
        }
    }
}

@Composable
private fun MineFolderPreviews(section: MinePreviewSection, openAll: () -> Unit, coverWidth: Dp) {
    if (section.folders.isEmpty()) {
        MinePreviewMessage("还没有收藏夹")
        return
    }
    FullBleedRow(
        sidePadding = 16.dp,
        modifier = Modifier.fillMaxSize(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        items(section.folders, key = { it.id }) { folder ->
            MineFolderCard(folder.cover, folder.title, "共 ${folder.count} 个视频", coverWidth, openAll)
        }
    }
}

@Composable
internal fun MineFolderCard(cover: String, title: String, count: String, width: Dp, onClick: () -> Unit) {
    Column(
        Modifier
            .width(width)
            .reuseMediaCardLayer()
            .clickable(interactionSource = null, indication = null, onClick = onClick),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        AsyncImage(
            model = rememberImageRequest(cover),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(HyperCornerShape(12.dp))
                .background(MiuixTheme.colorScheme.surfaceContainerHigh),
        )
        Text(
            title,
            minLines = 2,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            fontSize = 12.sp,
            lineHeight = 18.sp,
            color = MiuixTheme.colorScheme.onBackground,
        )
        Text(
            count,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            fontSize = 11.sp,
            lineHeight = 16.sp,
            color = MiuixTheme.colorScheme.onBackgroundVariant,
        )
    }
}

@Composable
private fun MineVideoPreviews(
    section: MinePreviewSection,
    history: Boolean,
    navigation: MineNavigation,
    prepareQueue: (List<VideoItem>, String) -> Unit,
    width: Dp,
) {
    // 卡片里的顺序就是连播顺序：点开任意一条都先把整卡塞进播放队列。
    val videos = remember(section.entries, section.likes, history) {
        section.likes.takeIf { it.isNotEmpty() } ?: section.entries.map { it.mineVideo(history) }
    }
    val context = LocalContext.current
    val radiusPx = with(LocalDensity.current) { 12.dp.toPx() }
    FullBleedRow(
        sidePadding = 16.dp,
        modifier = Modifier.fillMaxSize(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        itemsIndexed(section.entries, key = { index, entry -> "${entry.bvid}-$index" }) { index, entry ->
            val video = videos.getOrNull(index) ?: entry.mineVideo(history)
            MineVideoPreviewCard(
                entry = entry,
                video = video,
                history = history,
                width = width,
                onClick = { anchor ->
                    prepareQueue(videos, video.bvid)
                    anchor.open(context, video, radiusPx) { navigation.onOpenVideo(video) }
                },
            )
        }
    }
}

@Composable
private fun MineVideoPreviewCard(
    entry: HistoryItem,
    video: VideoItem,
    history: Boolean,
    width: Dp,
    onClick: (OneTakeAnchor) -> Unit,
) {
    val anchor = rememberOneTakeAnchor()
    Column(
        Modifier
            .width(width)
            .then(anchor.modifier)
            .reuseMediaCardLayer()
            .clickable(interactionSource = null, indication = null) { onClick(anchor) },
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(HyperCornerShape(12.dp))
                .background(MiuixTheme.colorScheme.surfaceContainerHigh),
        ) {
            AsyncImage(
                model = rememberImageRequest(entry.cover),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            VideoChargeBadge(video.isCharge)
            val progress = entry.historyProgress()
            if (progress.fraction != null || entry.duration > 0) {
                Box(
                    Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .height(30.dp)
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Transparent, Color.Black.copy(alpha = 0.65f)),
                            ),
                        ),
                )
                Text(
                    if (history) progress.label else formatDuration(entry.duration),
                    color = Color.White,
                    fontSize = 10.sp,
                    lineHeight = 11.sp,
                    modifier = Modifier.align(Alignment.BottomEnd).padding(end = 5.dp, bottom = 4.dp),
                )
            }
            progress.fraction?.takeIf { history || it > 0f }?.let { fraction ->
                HistoryCoverProgress(fraction, Modifier.align(Alignment.BottomStart))
            }
        }
        Text(
            entry.title,
            minLines = 2,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            fontSize = 12.sp,
            lineHeight = 18.sp,
            color = MiuixTheme.colorScheme.onBackground,
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (entry.author.isNotBlank()) VideoOwnerBadges(video)
            Text(
                entry.author.ifBlank { formatVideoPublishTime(entry.viewedAt) },
                minLines = 1,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                fontSize = 11.sp,
                lineHeight = 16.sp,
                color = MiuixTheme.colorScheme.onBackgroundVariant,
            )
        }
    }
}

@Composable
private fun MinePreviewMessage(message: String) {
    Text(
        message,
        Modifier.padding(vertical = 14.dp),
        fontSize = 13.sp,
        color = MiuixTheme.colorScheme.onBackgroundVariant,
    )
}

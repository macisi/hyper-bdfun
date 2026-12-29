package com.aritxonly.bdfun.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.aritxonly.bdfun.core.model.library.FavoriteFolder
import com.aritxonly.bdfun.core.model.video.VideoItem
import com.aritxonly.bdfun.design.HyperCornerShape
import com.aritxonly.teakui.icons.AdaptiveTeakUIIcons.Companion.current as teakIcons
import com.aritxonly.teakui.icons.AppGlyph
import com.aritxonly.teakui.navigation.LocalTeakMorphMenu
import com.aritxonly.teakui.navigation.TeakMorphMenuItem
import com.aritxonly.teakui.navigation.TeakMorphMenuState
import com.aritxonly.teakui.teakContainerShape
import com.aritxonly.teakui.theme.TeakUiStyle
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** 「收藏夹」总览：一夹一张圆角卡片，标题与数量常驻，非空夹按需懒加载前 3 条预览。 */
internal fun LazyGridScope.libraryFavoriteOverviewItems(
    content: LibraryModeContent,
    actions: LibraryModeActions,
    itemModifier: Modifier = Modifier,
) {
    if (!content.foldersReady) {
        item(key = "favorite-overview-loading", span = { GridItemSpan(maxLineSpan) }) {
            Box(Modifier.fillMaxWidth().height(if (content.loading) 240.dp else 140.dp), contentAlignment = Alignment.Center) {
                if (content.loading) {
                    MiuixLoadingRow(verticalPadding = 0.dp)
                } else {
                    content.error?.let { message ->
                        Text(message, color = MiuixTheme.colorScheme.onBackgroundVariant, fontSize = 13.sp)
                    }
                }
            }
        }
        return
    }
    if (content.folders.isEmpty()) {
        item(key = "favorite-overview-empty", span = { GridItemSpan(maxLineSpan) }) {
            Column(
                Modifier.fillMaxWidth().height(320.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Text("还没有收藏夹", color = MiuixTheme.colorScheme.onBackgroundVariant, fontSize = 13.sp)
                Spacer(Modifier.height(12.dp))
                TextButton(text = "新建收藏夹", onClick = actions.favorite.onOpenCreateFolder)
            }
        }
        return
    }
    content.folders.forEach { folder ->
        item(key = "favorite-folder-${folder.id}", span = { GridItemSpan(maxLineSpan) }) {
            FavoriteFolderCard(
                folder = folder,
                previews = content.folderPreviews[folder.id],
                failed = folder.id in content.previewFailedIds,
                actions = actions,
                modifier = itemModifier,
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FavoriteFolderCard(
    folder: FavoriteFolder,
    previews: List<VideoItem>?,
    failed: Boolean,
    actions: LibraryModeActions,
    modifier: Modifier = Modifier,
) {
    val menu = LocalTeakMorphMenu.current
    val anchor = remember(folder.id) { TeakMorphMenuState() }
    val view = LocalView.current
    val bounds = remember(view) { CardBoundsHolder(view) }
    val press = remember(folder.id) { CardPressPoint() }
    val menuItems = buildList {
        add(TeakMorphMenuItem("编辑收藏夹") { actions.favorite.onOpenEditFolder(folder) })
        if (!folder.isDefault) {
            add(TeakMorphMenuItem("删除收藏夹", danger = true) { actions.favorite.onRequestDeleteFolder(folder) })
        }
    }
    val onLongPress: (() -> Unit)? = menu?.let {
        {
            val point = bounds.value.topLeft + press.value
            it.show(anchor, menuItems, onDismiss = {}, showAnchorCopy = false, point = point)
        }
    }
    LaunchedEffect(folder.id, folder.count) {
        if (folder.count > 0) actions.favorite.onLoadFolderPreview(folder.id)
    }
    Column(
        modifier
            .fillMaxWidth()
            .padding(bottom = 6.dp)
            .onPlaced(bounds::attach)
            .then(if (onLongPress == null) Modifier else Modifier.pointerInput(folder.id) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    press.value = down.position
                }
            })
            .clip(TeakUiStyle.design.cardShape(teakContainerShape(20.dp)))
            .background(MiuixTheme.colorScheme.surfaceContainer)
            .combinedClickable(
                interactionSource = null,
                indication = null,
                onClick = { actions.favorite.onOpenFolderDetail(folder) },
                onLongClick = onLongPress,
            )
            .padding(horizontal = 16.dp, vertical = 14.dp),
    ) {
        FavoriteFolderCardHeader(folder)
        if (folder.count > 0) {
            when {
                previews != null && previews.isNotEmpty() ->
                    FavoriteFolderPreviewRow(previews, folder, actions)
                previews == null && !failed ->
                    FavoriteFolderPreviewPlaceholder(minOf(folder.count, 3))
            }
        }
    }
}

@Composable
private fun FavoriteFolderCardHeader(folder: FavoriteFolder) {
    val colors = MiuixTheme.colorScheme
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Row(
            Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                folder.title,
                color = colors.onSurface,
                fontSize = 16.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            if (folder.isPublic == false) {
                Icon(teakIcons.Lock, "私密收藏夹", Modifier.size(14.dp), tint = colors.onSurfaceVariantSummary)
            }
        }
        Spacer(Modifier.width(8.dp))
        Text("${folder.count} 个内容", color = colors.onSurfaceVariantSummary, fontSize = 13.sp)
        Spacer(Modifier.width(2.dp))
        AppGlyph(teakIcons.ChevronForward, colors.onSurfaceVariantSummary, size = 15.dp)
    }
}

@Composable
private fun FavoriteFolderPreviewRow(previews: List<VideoItem>, folder: FavoriteFolder, actions: LibraryModeActions) {
    val shown = previews.take(3)
    Spacer(Modifier.height(12.dp))
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        shown.forEach { video ->
            FavoriteFolderPreviewItem(video, Modifier.weight(1f)) {
                // 先按该夹前 3 条准备队列再打开：不切换当前收藏夹，也不发额外请求。
                actions.onPrepareCollection(previews, video.bvid, folder.title)
                actions.onOpenVideo(video)
            }
        }
        repeat(3 - shown.size) { Spacer(Modifier.weight(1f)) }
    }
}

@Composable
private fun FavoriteFolderPreviewItem(video: VideoItem, modifier: Modifier, onClick: () -> Unit) {
    Column(
        modifier = modifier.clickable(onClick = onClick),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        AsyncImage(
            model = rememberImageRequest(video.cover),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxWidth().aspectRatio(16f / 10f)
                .clip(HyperCornerShape(10.dp))
                .background(MiuixTheme.colorScheme.surfaceContainerHigh),
        )
        Text(
            video.title,
            minLines = 2,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            fontSize = 12.sp,
            lineHeight = 16.sp,
            color = MiuixTheme.colorScheme.onSurface,
        )
    }
}

@Composable
private fun FavoriteFolderPreviewPlaceholder(count: Int) {
    val colors = MiuixTheme.colorScheme
    Spacer(Modifier.height(12.dp))
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        repeat(count) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(
                    Modifier.fillMaxWidth().aspectRatio(16f / 10f)
                        .clip(HyperCornerShape(10.dp))
                        .background(colors.surfaceContainerHigh),
                )
                // 预留与两行 16.sp 标题等高的骨架，避免预览图就绪时卡片高度跳动。
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(
                        Modifier.fillMaxWidth().height(13.dp)
                            .clip(HyperCornerShape(4.dp))
                            .background(colors.surfaceContainerHigh),
                    )
                    Box(
                        Modifier.fillMaxWidth(0.65f).height(13.dp)
                            .clip(HyperCornerShape(4.dp))
                            .background(colors.surfaceContainerHigh),
                    )
                }
            }
        }
        repeat(3 - count) { Spacer(Modifier.weight(1f)) }
    }
}

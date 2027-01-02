package com.aritxonly.bdfun.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import com.aritxonly.bdfun.core.model.music.BgmDetail
import com.aritxonly.bdfun.core.model.music.BgmRecommendVideo
import com.aritxonly.bdfun.core.model.music.BgmTrackSummary
import com.aritxonly.bdfun.design.HyperWindowBottomSheet
import com.aritxonly.bdfun.design.hyperSheetCardColor
import com.aritxonly.bdfun.feature.home.presentation.AppPullToRefresh
import com.aritxonly.bdfun.feature.music.application.BGM_VIDEO_PAGE_STEP
import com.aritxonly.bdfun.feature.music.application.BgmDiscoveryUiState
import com.aritxonly.bdfun.feature.music.application.MusicSheetPage
import kotlinx.coroutines.launch
import com.aritxonly.teakui.TeakIconButton
import com.aritxonly.teakui.chrome.TeakLoadingIndicator
import com.aritxonly.teakui.icons.AdaptiveTeakUIIcons
import com.aritxonly.teakui.icons.AppGlyph
import com.aritxonly.teakui.material.LocalTeakBackdrop
import com.aritxonly.teakui.navigation.TeakMorphMenuProvider
import com.aritxonly.teakui.teakContainerShape
import com.aritxonly.teakui.theme.tabularNumbers
import top.yukonga.miuix.kmp.basic.DropdownImpl
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.ListPopupColumn
import top.yukonga.miuix.kmp.basic.PopupPositionProvider
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.ChevronBackward
import top.yukonga.miuix.kmp.icon.symbol.ChevronForward
import top.yukonga.miuix.kmp.icon.symbol.MusicNote
import top.yukonga.miuix.kmp.icon.symbol.Playlist
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.TextStyles
import top.yukonga.miuix.kmp.window.WindowListPopup

internal class MusicDiscoverySheetActions(
    val onSelectTrack: (String) -> Unit,
    val onShowInfo: (Boolean) -> Unit,
    val onShowComments: () -> Unit,
    val onNavigateBack: () -> Boolean,
    val onOpenVideo: (BgmRecommendVideo) -> Unit,
    val onOpenMv: (String) -> Unit,
    val onShare: (BgmDetail) -> Unit,
    val onToggleWish: () -> Unit,
    val onLoadMoreVideos: () -> Unit,
    val onRefresh: suspend () -> Unit,
    val onRetryDetail: () -> Unit,
    val onRetryVideos: () -> Unit,
)

private fun bgmSheetTextStyles(base: TextStyles): TextStyles = base.copy(
    headline1 = base.headline1.copy(fontSize = 15.sp),
    body2 = base.body2.copy(fontSize = 12.5.sp, lineHeight = 17.sp),
    subtitle = base.subtitle.copy(fontSize = 13.sp, fontWeight = FontWeight.Medium),
    button = base.button.copy(fontSize = 15.sp, fontWeight = FontWeight.Medium),
)

@Composable
internal fun MusicDiscoverySheet(
    visible: Boolean,
    state: BgmDiscoveryUiState,
    actions: MusicDiscoverySheetActions,
    onDismiss: () -> Unit,
    maxBodyHeight: Dp,
) {
    var pickerOpen by remember { mutableStateOf(false) }
    val gridState = rememberLazyGridState()
    LaunchedEffect(state.selectedMusicId) { gridState.scrollToItem(0) }
    val title = when (state.page) {
        MusicSheetPage.Comments -> state.detail?.comment?.count?.takeIf { it > 0L }?.let { "音乐评论 (${formatCount(it)})" } ?: "音乐评论"
        MusicSheetPage.Info -> "音乐信息"
        MusicSheetPage.Discovery -> if (state.tracks.size > 1) "发现音乐 (${state.tracks.size})" else "发现音乐"
    }
    MiuixTheme(colors = MiuixTheme.colorScheme, textStyles = bgmSheetTextStyles(MiuixTheme.textStyles)) {
        HyperWindowBottomSheet(
            show = visible,
            title = title,
            onDismissRequest = onDismiss,
            maxBodyHeight = maxBodyHeight,
            enableWindowDim = false,
            enableWindowBlur = false,
            startAction = {
                TeakIconButton(onClick = { if (!actions.onNavigateBack()) onDismiss() }) {
                    if (state.page != MusicSheetPage.Discovery) {
                        AppGlyph(MiuixIcons.Symbol.ChevronBackward, tint = MiuixTheme.colorScheme.onBackground, size = 20.dp)
                    } else {
                        Icon(AdaptiveTeakUIIcons.current.Close, contentDescription = "关闭")
                    }
                }
            },
            endAction = if (state.page == MusicSheetPage.Discovery && state.tracks.size > 1) {
                {
                    MusicTrackSwitcherButton(state.tracks, state.selectedMusicId, pickerOpen, { pickerOpen = it }) { id ->
                        pickerOpen = false
                        actions.onSelectTrack(id)
                    }
                }
            } else null,
        ) { padding ->
            BackHandler(enabled = visible && state.page != MusicSheetPage.Discovery) {
                actions.onNavigateBack()
            }
            MusicSheetPageContent(state, actions, gridState, padding)
        }
    }
}

@Composable
private fun MusicSheetPageContent(
    state: BgmDiscoveryUiState,
    actions: MusicDiscoverySheetActions,
    gridState: LazyGridState,
    padding: PaddingValues,
) {
    AnimatedContent(targetState = state.page, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "musicSheetPage") { page ->
        val detail = state.detail
        when {
            page == MusicSheetPage.Comments && detail != null && detail.comment.enabled -> {
                CompositionLocalProvider(
                    LocalTeakBackdrop provides null,
                    LocalCommentThreadOverlayHost provides null,
                ) {
                    TeakMorphMenuProvider {
                        key(detail.musicId, detail.comment.oid, detail.comment.type) {
                            CommentScreen(
                                request = CommentScreenRequest(
                                    aid = detail.comment.oid,
                                    upMid = 0L,
                                    title = detail.title,
                                    commentOid = detail.comment.oid.toString(),
                                    commentType = detail.comment.type,
                                ),
                                onBack = { actions.onNavigateBack() },
                                showCommentCount = false,
                                bindHostComposer = false,
                                layout = CommentScreenLayout(
                                    bare = true,
                                    flatList = true,
                                    compactHeaderSpacing = true,
                                    topInset = 0.dp,
                                    bottomPadding = padding.calculateBottomPadding() + 16.dp,
                                    scrollTop = false,
                                ),
                            )
                        }
                    }
                }
            }
            page == MusicSheetPage.Info && detail != null -> {
                MusicInfoView(
                    detail = detail,
                    contentPadding = padding,
                    onShare = { actions.onShare(detail) },
                    onOpenMv = actions.onOpenMv,
                    onOpenComments = actions.onShowComments,
                    onToggleWish = actions.onToggleWish,
                )
            }
            else -> MusicDiscoveryGrid(state, actions, gridState, padding)
        }
    }
}

@Composable
private fun MusicTrackSwitcherButton(
    tracks: List<BgmTrackSummary>,
    selectedId: String,
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    onSelect: (String) -> Unit,
) {
    Box {
        TeakIconButton(onClick = { onExpandedChange(true) }) {
            AppGlyph(MiuixIcons.Symbol.Playlist, tint = MiuixTheme.colorScheme.onBackground, size = 20.dp)
        }
        WindowListPopup(show = expanded, alignment = PopupPositionProvider.Align.TopEnd, onDismissRequest = { onExpandedChange(false) }) {
            ListPopupColumn {
                tracks.forEachIndexed { index, track ->
                    val label = buildString {
                        append(track.title.ifBlank { track.musicId })
                        if (track.artist.isNotBlank()) append(" · ${track.artist}")
                    }
                    DropdownImpl(
                        text = label,
                        optionSize = tracks.size,
                        isSelected = track.musicId == selectedId,
                        index = index,
                        onSelectedIndexChange = { onSelect(track.musicId) },
                    )
                }
            }
        }
    }
}

@Composable
private fun MusicDiscoveryGrid(
    state: BgmDiscoveryUiState,
    actions: MusicDiscoverySheetActions,
    gridState: LazyGridState,
    contentPadding: PaddingValues,
) {
    val colors = MiuixTheme.colorScheme
    val scope = rememberCoroutineScope()
    var refreshing by remember { mutableStateOf(false) }
    val currentOnLoadMore by rememberUpdatedState(actions.onLoadMoreVideos)
    val shouldLoadMore by remember(gridState) {
        derivedStateOf {
            val info = gridState.layoutInfo
            val total = info.totalItemsCount
            val last = info.visibleItemsInfo.lastOrNull()?.index ?: 0
            total > 0 && last >= total - 6
        }
    }
    LaunchedEffect(shouldLoadMore, state.hasMoreVideos, state.videosLoading) {
        if (shouldLoadMore && state.hasMoreVideos && !state.videosLoading) currentOnLoadMore()
    }
    AppPullToRefresh(
        isRefreshing = refreshing,
        onRefresh = {
            scope.launch {
                refreshing = true
                try { actions.onRefresh() } finally { refreshing = false }
            }
        },
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = contentPadding.calculateTopPadding()),
    ) {
        LazyVerticalGrid(
            state = gridState,
            columns = GridCells.Fixed(2),
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = contentPadding.calculateTopPadding(),
                bottom = contentPadding.calculateBottomPadding() + 16.dp,
            ),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item(span = { GridItemSpan(maxLineSpan) }) { MusicHeroCard(state, actions) }
            when {
                state.videosLoading -> item(span = { GridItemSpan(maxLineSpan) }) {
                    Box(Modifier.fillMaxWidth().padding(vertical = 36.dp), contentAlignment = Alignment.Center) {
                        TeakLoadingIndicator(label = "正在加载同款视频…")
                    }
                }
                state.videosError != null -> item(span = { GridItemSpan(maxLineSpan) }) {
                    MusicStateMessage(state.videosError, "重试", actions.onRetryVideos)
                }
                state.videos.isEmpty() -> item(span = { GridItemSpan(maxLineSpan) }) {
                    MusicStateMessage("暂无使用该音乐的推荐视频", null, null)
                }
                else -> {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        Text("同款音乐视频", color = colors.onBackground, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 4.dp))
                    }
                    items(state.visibleVideos, key = { it.bvid.ifBlank { "av${it.aid}" } }) { video ->
                        MusicRecommendVideoCard(video, onClick = { actions.onOpenVideo(video) })
                    }
                    if (state.videos.size > BGM_VIDEO_PAGE_STEP) {
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            Box(Modifier.fillMaxWidth().padding(vertical = 12.dp), contentAlignment = Alignment.Center) {
                                Text(
                                    text = if (state.hasMoreVideos) "已展示 ${state.visibleVideos.size} / ${state.videos.size} 个视频"
                                    else "已展示全部 ${state.videos.size} 个视频",
                                    color = colors.onBackgroundVariant,
                                    fontSize = 12.sp,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MusicHeroCard(state: BgmDiscoveryUiState, actions: MusicDiscoverySheetActions) {
    val colors = MiuixTheme.colorScheme
    val cardBase = hyperSheetCardColor()
    val isDark = colors.background.luminance() < 0.5f
    val detail = state.detail
    val coverUrl = detail?.coverUrl.orEmpty().ifBlank { state.selectedTrack?.coverUrl.orEmpty() }
    val ambient = rememberCoverAmbientPalette(coverUrl)
    val accentRaw = remember(detail?.bgColorHex, ambient.primaryArgb) {
        parseHexColorArgbOrNull(detail?.bgColorHex.orEmpty())?.let { Color(it) } ?: Color(ambient.primaryArgb)
    }
    val tintTop = lerp(cardBase, accentRaw, if (isDark) 0.34f else 0.18f)
    val tintBottom = lerp(cardBase, accentRaw, if (isDark) 0.14f else 0.06f)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(teakContainerShape(20.dp))
            .background(Brush.verticalGradient(listOf(tintTop, tintBottom)))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        when {
            state.detailLoading && detail == null -> Box(Modifier.fillMaxWidth().padding(vertical = 20.dp), contentAlignment = Alignment.Center) {
                TeakLoadingIndicator(label = "正在加载音乐信息…")
            }
            state.detailError != null && detail == null -> MusicStateMessage(state.detailError, "重试", actions.onRetryDetail)
            detail != null -> {
                MusicHeroHeaderRow(detail, onOpenInfo = { actions.onShowInfo(true) })
                MusicHeroRankChips(detail)
                MusicHeroMetricsStrip(detail, onOpenMv = actions.onOpenMv, onToggleWish = actions.onToggleWish)
            }
        }
    }
}

@Composable
private fun MusicHeroHeaderRow(detail: BgmDetail, onOpenInfo: () -> Unit) {
    val colors = MiuixTheme.colorScheme
    Row(
        modifier = Modifier.fillMaxWidth().clip(teakContainerShape(14.dp)).clickable(onClick = onOpenInfo),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier.size(56.dp).clip(teakContainerShape(12.dp)).background(colors.background.copy(alpha = 0.25f)),
            contentAlignment = Alignment.Center,
        ) {
            if (detail.coverUrl.isNotBlank()) {
                AsyncImage(detail.coverUrl, detail.title, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            } else {
                AppGlyph(MiuixIcons.Symbol.MusicNote, tint = colors.onBackgroundVariant, size = 24.dp)
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(detail.title, color = colors.onBackground, fontSize = 15.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                AppGlyph(MiuixIcons.Symbol.ChevronForward, tint = colors.onBackgroundVariant, size = 14.dp)
            }
            Text(detail.artist.ifBlank { detail.album }.ifBlank { "未知艺术家" }, color = colors.onBackgroundVariant, fontSize = 12.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (detail.listenPv > 0L) {
            Spacer(Modifier.width(10.dp))
            Column(horizontalAlignment = Alignment.End) {
                Text(formatCount(detail.listenPv), color = colors.onBackground, fontSize = 15.5.sp, fontWeight = FontWeight.Bold, style = TextStyle().tabularNumbers())
                Text("总播放量", color = colors.onBackgroundVariant, fontSize = 11.sp)
            }
        }
    }
}

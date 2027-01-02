package com.aritxonly.bdfun.ui

import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aritxonly.bdfun.core.domain.isBgmTag
import com.aritxonly.bdfun.core.domain.resolvedTopicId
import com.aritxonly.bdfun.navigateToTopic
import com.aritxonly.bdfun.presentation.common.PageClickSpec
import kotlinx.coroutines.launch
import com.aritxonly.teakui.chrome.TeakGrabberBar
import com.aritxonly.teakui.chrome.TeakPageMaterialFrom
import com.aritxonly.teakui.chrome.LocalTeakPageScrollState
import com.aritxonly.teakui.chrome.LocalProgressiveTopBarMaterialHosted
import com.aritxonly.teakui.chrome.rememberTeakPageScrollState
import com.aritxonly.teakui.chrome.TrackTeakPageScroll
import com.aritxonly.teakui.material.LocalTeakBackdrop
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.theme.MiuixTheme

private const val SheetFraction = .61f
private val HeaderHeight = 74.dp

@Composable
internal fun PortraitSheetHost(
    content: VideoScreenContent, presentation: VideoScreenPresentation,
    ui: VideoDetailUiStateHolder,
    body: @Composable () -> Unit,
) {
    val mode = LocalPortraitMode.current
    val tab = if (mode?.active == true && !presentation.pictureInPicture) mode.detailTab else null
    val height by animateFloatAsState(if (tab != null) SheetFraction else 0f, tween(245), label = "portraitSheet")
    val sheetBack = remember { Animatable(0f) }
    val backScope = rememberCoroutineScope()
    LaunchedEffect(tab) { if (tab != null) sheetBack.snapTo(0f) }
    val sheetBackEnabled = mode != null && tab != null
    val predictiveBack = com.aritxonly.teakui.theme.LocalTeakPredictiveBackEnabled.current
    if (predictiveBack) {
        PredictiveBackHandler(enabled = sheetBackEnabled) { events ->
            try {
                events.collect { sheetBack.snapTo(it.progress.coerceIn(0f, 1f)) }
                mode?.detailTab = null
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                backScope.launch { sheetBack.animateTo(0f, spring(dampingRatio = 0.85f, stiffness = 420f)) }
                throw cancelled
            }
        }
    } else {
        androidx.activity.compose.BackHandler(enabled = sheetBackEnabled) { mode?.detailTab = null }
    }
    val usePinnedOutput = isUsingPinnedPortraitOutput(presentation.pictureInPicture)
    Box(Modifier.fillMaxSize().then(if (height > 0f && !usePinnedOutput) Modifier.background(Color.Black) else Modifier)) {
        CompositionLocalProvider(LocalPortraitSheetHeight provides height, content = body)
        if (mode != null && (tab != null || height > 0f)) {
            val pager = rememberPagerState(initialPage = tab ?: 0) { 2 }
            val background = com.aritxonly.teakui.theme.LocalTeakContentColors.current.background
            val listBackdrop = rememberLayerBackdrop(backgroundColor = background)
            Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().fillMaxHeight(SheetFraction)
                .graphicsLayer {
                    val p = sheetBack.value
                    val s = 1f - 0.04f * p
                    scaleX = s
                    scaleY = s
                    translationY = size.height * (1f - height / SheetFraction + 0.25f * p)
                    alpha = 1f - 0.25f * p
                }
                .clip(TopContinuousCornerShape(22.dp))
                .background(background)) {
                PortraitSheetContent(content, presentation, mode, ui, pager, listBackdrop)
            }
            if (pager.currentPage != 0 || pager.currentPageOffsetFraction > 0f) CompositionLocalProvider(LocalTeakBackdrop provides listBackdrop) {
                Box(Modifier.matchParentSize().graphicsLayer {
                    val p = sheetBack.value
                    translationX = size.width * (1f - pager.currentPage - pager.currentPageOffsetFraction)
                    translationY = size.height * (SheetFraction - height + 0.25f * p)
                    alpha = 1f - 0.25f * p
                }) { PortraitCommentOverlay() }
            }
        }
    }
}

@Composable
private fun PortraitSheetContent(
    content: VideoScreenContent, presentation: VideoScreenPresentation,
    mode: PortraitMode, ui: VideoDetailUiStateHolder, pager: androidx.compose.foundation.pager.PagerState,
    backdrop: top.yukonga.miuix.kmp.blur.LayerBackdrop,
) {
    val scope = rememberCoroutineScope()
    val detail = content.read.detail
    val descriptionScroll = rememberTeakPageScrollState()
    val commentsScroll = rememberTeakPageScrollState()
    // 面板已在视频下方，评论列表不应再为窗口状态栏留出一段不可滚动的区域。
    Box(Modifier.fillMaxSize().consumeWindowInsets(WindowInsets.statusBars).layerBackdrop(backdrop)) {
        HorizontalPager(
            pager, Modifier.fillMaxSize(), verticalAlignment = Alignment.Top,
            overscrollEffect = null,
        ) { page ->
            CompositionLocalProvider(LocalTeakPageScrollState provides if (page == 0) descriptionScroll else commentsScroll) {
            if (page == 0) {
                val context = androidx.compose.ui.platform.LocalContext.current
                PortraitDescription(content, ui) {
                    com.aritxonly.bdfun.navigateToVideo(context, it, openedFromPlayer = true)
                }
            } else if (detail != null) {
                VideoScreenComments(VideoCommentPane(detail, 0, 0, HeaderHeight, true,
                    presentation.paneLayout.heightDp.dp * (1f - SheetFraction), null, false, true), scrollTop = false)
            }
            }
        }
        VideoTabFade(extraHeight = 22.dp)
    }
    // 只采集列表。标签栏、楼中楼与输入栏都在录制层之外，防止画面自引用。
    CompositionLocalProvider(
        com.aritxonly.teakui.theme.LocalTeakControlEmphasis provides true,
        LocalTeakBackdrop provides backdrop,
        LocalProgressiveTopBarMaterialHosted provides false,
    ) {
        TeakPageMaterialFrom(backdrop) {
            Column(Modifier.fillMaxWidth().height(HeaderHeight)) {
                PortraitSheetHeader(mode, detail?.reply ?: 0L, pager.currentPage) {
                    scope.launch { pager.animateScrollToPage(it, animationSpec = PageClickSpec) }
                }
            }
        }
    }
}

@Composable
private fun PortraitSheetHeader(mode: PortraitMode, replyCount: Long, selected: Int, onSelect: (Int) -> Unit) {
    val colors = MiuixTheme.colorScheme
    Box(Modifier.fillMaxWidth().height(22.dp)
        .clickable(interactionSource = null, indication = null) { mode.detailTab = null }
        .pointerInput(mode) {
            var distance = 0f
            detectVerticalDragGestures(onDragStart = { distance = 0f }, onDragEnd = {
                if (distance > 12.dp.toPx()) mode.detailTab = null
            }) { change, dy -> change.consume(); distance += dy }
        }, contentAlignment = Alignment.Center) {
        TeakGrabberBar()
    }
    Row(Modifier.fillMaxWidth().height(52.dp).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        VideoDetailTabs(listOf("简介", videoCommentTabLabel(replyCount)), selected,
            onSelect = onSelect)
        Spacer(Modifier.weight(1f))
        Box(Modifier.clickable { mode.detailTab = null }.padding(10.dp)) {
            VideoDescriptionChevron(colors.onBackgroundVariant) { 0f }
        }
    }
}

@Composable
private fun PortraitDescription(
    content: VideoScreenContent,
    ui: VideoDetailUiStateHolder,
    open: (com.aritxonly.bdfun.core.model.video.VideoItem) -> Unit,
) {
    val colors = MiuixTheme.colorScheme
    val context = androidx.compose.ui.platform.LocalContext.current
    val page = LocalVideoPageState.current
    val listState = rememberLazyGridState()
    TrackTeakPageScroll(listState)
    LazyVerticalGrid(columns = GridCells.Fixed(2), state = listState, modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 10.dp, end = 10.dp, top = HeaderHeight + 6.dp, bottom = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            PortraitMetadata(content, rememberVideoMetadataAssembly().slots) { tag ->
                handleDiscoveryTagClick(context, page, ui, tag)
            }
        }
        if (content.read.related.isNotEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Text("相关视频", Modifier.padding(6.dp), color = colors.onBackground, fontSize = 16.sp)
            }
            items(content.read.related) { video -> VideoGridCard(video, onClick = { open(video) }) }
        }
    }
}

@Composable
private fun BoxScope.PortraitCommentOverlay() {
    val page = LocalVideoPageState.current
    CommentThreadBackdropLayers(page.commentThreadVisible, thread = { CommentThreadOverlaySlot() }) {
        CommentEditorScrim(page.replyEditing, page.replyAuxiliary, page.replyBackProgress) { page.dismissReply++ }
        CommentReplyBar(Modifier.align(Alignment.BottomCenter), expandedVideoStyle = true)
    }
}

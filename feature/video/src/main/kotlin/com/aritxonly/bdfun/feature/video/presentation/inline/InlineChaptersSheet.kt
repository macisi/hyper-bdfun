package com.aritxonly.bdfun.ui

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.aritxonly.bdfun.core.model.video.VideoChapter
import com.aritxonly.bdfun.design.HyperWindowBottomSheet
import com.aritxonly.teakui.modal.SheetHeight
import kotlinx.coroutines.launch

@Composable
internal fun InlineChaptersSheet(
    show: Boolean, chapters: List<VideoChapter>, positionMs: Long, alwaysVisible: Boolean,
    onAlwaysVisibleChanged: (Boolean) -> Unit, maxBodyHeight: Dp?, onDismiss: () -> Unit,
    onSelect: (Long) -> Unit,
    fallbackFrame: (@Composable (Long, Modifier) -> Boolean)? = null,
) {
    val palette = rememberInlineChapterPalette()
    val active = chapters.chapterAt(positionMs)
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    LaunchedEffect(show) {
        if (show) chapters.indexOf(active).takeIf { it >= 0 }?.let { listState.scrollToItem(it) }
    }
    HyperWindowBottomSheet(
        show = show,
        title = "章节",
        onDismissRequest = onDismiss,
        sheetHeight = SheetHeight.MEDIUM,
        maxBodyHeight = maxBodyHeight,
        headerContent = {
            ChapterControlBar(
                chapterCount = chapters.size,
                alwaysVisible = alwaysVisible,
                onAlwaysVisibleChanged = onAlwaysVisibleChanged,
                palette = palette,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            )
        },
        endAction = {
            ChapterHeaderActions(
                hasChapters = chapters.isNotEmpty(),
                palette = palette,
                onLocateCurrent = { scope.launch { listState.animateScrollToItem(chapters.indexOf(active).coerceAtLeast(0)) } },
                onJumpFirst = { scope.launch { listState.animateScrollToItem(0) } },
                onJumpLast = { scope.launch { listState.animateScrollToItem(chapters.lastIndex.coerceAtLeast(0)) } },
            )
        },
    ) { padding ->
        ChapterListContent(
            chapters = chapters,
            positionMs = positionMs,
            listState = listState,
            palette = palette,
            playing = true,
            fallbackFrame = fallbackFrame,
            contentPadding = PaddingValues(
                start = 12.dp,
                end = 12.dp,
                top = padding.calculateTopPadding(),
                bottom = padding.calculateBottomPadding() + 16.dp,
            ),
            onSelect = onSelect,
        )
    }
}

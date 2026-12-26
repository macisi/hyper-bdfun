package com.aritxonly.bdfun.ui

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aritxonly.bdfun.core.model.video.VideoChapter
import kotlinx.coroutines.launch

@Composable
internal fun ChaptersPanel(
    chapters: List<VideoChapter>,
    positionMs: Long,
    alwaysVisible: Boolean,
    onAlwaysVisibleChanged: (Boolean) -> Unit,
    onSelect: (Long) -> Unit,
    accentColor: Color,
    playing: Boolean,
    fallbackFrame: (@Composable (Long, Modifier) -> Boolean)? = null,
) {
    val palette = rememberFullscreenChapterPalette(accentColor)
    val active = chapters.chapterAt(positionMs)
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    LaunchedEffect(chapters.size) {
        chapters.indexOf(active).takeIf { it >= 0 }?.let { listState.scrollToItem(it) }
    }
    PanelCard(
        title = "章节",
        edgeToEdgeContent = true,
        headerActions = {
            ChapterHeaderActions(
                hasChapters = chapters.isNotEmpty(),
                palette = palette,
                onLocateCurrent = { scope.launch { listState.animateScrollToItem(chapters.indexOf(active).coerceAtLeast(0)) } },
                onJumpFirst = { scope.launch { listState.animateScrollToItem(0) } },
                onJumpLast = { scope.launch { listState.animateScrollToItem(chapters.lastIndex.coerceAtLeast(0)) } },
            )
        },
    ) {
        if (chapters.isEmpty()) {
            Text(
                "该视频暂无章节",
                color = Color.White.copy(alpha = 0.5f),
                fontSize = 13.sp,
                modifier = Modifier.padding(
                    horizontal = PanelContentHorizontalInset + 10.dp,
                    vertical = PanelContentVerticalInset + 18.dp,
                ),
            )
        } else {
            ChapterControlBar(
                chapterCount = chapters.size,
                alwaysVisible = alwaysVisible,
                onAlwaysVisibleChanged = onAlwaysVisibleChanged,
                palette = palette,
                modifier = Modifier.padding(
                    start = PanelContentHorizontalInset,
                    end = PanelContentHorizontalInset,
                    top = PanelContentVerticalInset,
                    bottom = 6.dp,
                ),
            )
            ChapterListContent(
                chapters = chapters,
                positionMs = positionMs,
                listState = listState,
                palette = palette,
                playing = playing,
                fallbackFrame = fallbackFrame,
                contentPadding = PaddingValues(
                    start = PanelContentHorizontalInset,
                    end = PanelContentHorizontalInset,
                    top = 4.dp,
                    bottom = PanelContentVerticalInset + navBottom + 12.dp,
                ),
                onSelect = onSelect,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

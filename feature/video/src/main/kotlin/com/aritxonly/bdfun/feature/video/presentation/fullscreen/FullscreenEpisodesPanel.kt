package com.aritxonly.bdfun.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aritxonly.bdfun.core.common.formatDuration
import com.aritxonly.bdfun.core.model.video.VideoPage
import com.aritxonly.bdfun.design.HyperCornerShape
import kotlinx.coroutines.flow.first

private val EpisodeListTopInset = 6.dp
private val EpisodeListBottomExtraClearance = 56.dp

@Composable
internal fun EpisodesPanel(
    info: FullscreenPlayerInfo,
    actions: FullscreenActions,
    onClose: () -> Unit,
    accentColor: Color,
    playing: Boolean,
) {
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    PanelCard(title = "选集", edgeToEdgeContent = true) {
        Text(
            text = if (info.pages.size <= 1) "当前视频为单集" else "共 ${info.pages.size} 集",
            color = Color.White.copy(alpha = 0.55f),
            fontSize = 11.sp,
            modifier = Modifier.padding(
                start = PanelContentHorizontalInset,
                end = PanelContentHorizontalInset,
                top = PanelContentVerticalInset,
                bottom = 8.dp,
            ),
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = PanelContentHorizontalInset)
                .height(0.5.dp)
                .background(Color.White.copy(alpha = 0.08f)),
        )
        val listState = rememberEpisodeListState(info.pages.indexOfFirst { it.cid == info.currentCid }, info.pages.size)
        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .clipToBounds(),
            contentPadding = PaddingValues(
                start = PanelContentHorizontalInset,
                end = PanelContentHorizontalInset,
                top = EpisodeListTopInset,
                bottom = PanelContentVerticalInset + navBottom + EpisodeListBottomExtraClearance,
            ),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            itemsIndexed(
                items = info.pages,
                key = { index, _ -> "episode-$index" },
            ) { index, page ->
                EpisodeRow(
                    index = index,
                    page = page,
                    active = page.cid == info.currentCid,
                    accentColor = accentColor,
                    playing = playing,
                    onClick = {
                        actions.onPageSelected(page)
                        onClose()
                    },
                )
            }
        }
    }
}

@Composable
private fun EpisodeRow(
    index: Int,
    page: VideoPage,
    active: Boolean,
    accentColor: Color,
    playing: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(HyperCornerShape(12.dp))
            .background(if (active) accentColor.copy(alpha = 0.18f) else Color.Transparent)
            .clickable(interactionSource = null, indication = null, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 10.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Text(
            text = "P${index + 1}",
            color = if (active) accentColor else Color.White.copy(alpha = 0.55f),
            fontSize = 12.sp,
            modifier = Modifier
                .width(34.dp)
                .padding(top = 2.dp),
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = page.part.ifBlank { "第 ${index + 1} 集" },
                color = if (active) accentColor else Color.White,
                fontSize = 14.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = formatDuration(page.duration),
                color = Color.White.copy(alpha = 0.4f),
                fontSize = 10.sp,
            )
        }
        if (active) {
            Box(modifier = Modifier.align(Alignment.CenterVertically)) {
                CollectionPulse(accentColor, playing)
            }
        }
    }
}

/** 打开面板时按整行边界对齐视口，避免首条可见分 P 的标题被顶部边缘半裁切。 */
@Composable
private fun rememberEpisodeListState(currentIndex: Int, episodeCount: Int): LazyListState {
    val state = rememberLazyListState()
    LaunchedEffect(currentIndex, episodeCount) {
        if (currentIndex < 0 || episodeCount <= 0) return@LaunchedEffect
        state.scrollToItem(currentIndex)
        val layout = snapshotFlow { state.layoutInfo }.first { it.visibleItemsInfo.isNotEmpty() }
        val item = layout.visibleItemsInfo.firstOrNull { it.index == currentIndex } ?: layout.visibleItemsInfo.first()
        val itemStep = (item.size + layout.mainAxisItemSpacing).coerceAtLeast(1)
        val usableHeight = (layout.viewportSize.height - layout.beforeContentPadding * 2).coerceAtLeast(itemStep)
        val fullVisibleCount = (usableHeight / itemStep).coerceAtLeast(1)
        val maxFirstIndex = (episodeCount - fullVisibleCount).coerceAtLeast(0)
        val targetFirst = (currentIndex - fullVisibleCount / 2).coerceIn(0, maxFirstIndex)
        state.scrollToItem(targetFirst, 0)
    }
    return state
}

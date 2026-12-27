package com.aritxonly.bdfun.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aritxonly.bdfun.feature.search.application.SearchUiState
import com.aritxonly.bdfun.navigateToLiveRoom
import com.aritxonly.bdfun.presentation.live.LiveGridCard
import top.yukonga.miuix.kmp.theme.Colors

internal fun LazyGridScope.searchLiveResultItems(content: SearchUiState, colors: Colors, onRetry: () -> Unit) {
    items(content.live.rooms, key = { "live-${it.roomId}" }) { room ->
        val context = LocalContext.current
        LiveGridCard(room) { navigateToLiveRoom(context, room.roomId) }
    }
    if (content.live.loading || content.live.error != null || (content.live.loaded && content.live.rooms.isEmpty()) || content.live.paging.loadingMore) {
        item(key = "live-status", span = { GridItemSpan(maxLineSpan) }) {
            if (content.live.loading || content.live.paging.loadingMore) {
                MiuixLoadingRow(label = null, verticalPadding = 16.dp)
            } else {
                Text(if (content.live.error != null) "${content.live.error}，点击重试" else "没有找到直播间",
                    color = colors.onBackgroundVariant, fontSize = 13.sp,
                    modifier = Modifier.fillMaxWidth().clickable(enabled = content.live.error != null, onClick = onRetry).padding(24.dp))
            }
        }
    }
}

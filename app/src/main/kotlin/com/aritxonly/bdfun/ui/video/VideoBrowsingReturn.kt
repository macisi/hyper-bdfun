package com.aritxonly.bdfun.ui

import android.graphics.Rect
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.snapshotFlow
import com.aritxonly.bdfun.VideoActivity
import com.aritxonly.bdfun.core.model.video.VideoItem
import com.aritxonly.bdfun.feature.video.application.VideoReturnAnchor
import com.aritxonly.bdfun.feature.video.application.VideoViewportMetrics
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

internal fun captureVideoReturnAnchor(
    activity: VideoActivity, sourceKey: String, bounds: Rect, list: LazyListState,
): VideoReturnAnchor? {
    if (bounds.isEmpty) return null
    val window = activity.windowManager.currentWindowMetrics.bounds
    return VideoReturnAnchor(
        sourceKey = sourceKey,
        viewport = VideoViewportMetrics(
            rotation = activity.display?.rotation ?: -1,
            width = window.width(),
            height = window.height(),
        ),
        firstItem = list.firstVisibleItemIndex,
        itemOffset = list.firstVisibleItemScrollOffset,
    )
}

@Composable
internal fun rememberBrowsingDetailList(video: VideoItem, anchor: VideoReturnAnchor?): LazyListState =
    key(video.bvid, video.aid) {
        val list = rememberLazyListState(anchor?.firstItem ?: 0, anchor?.itemOffset ?: 0)
        LaunchedEffect(list, anchor) {
            if (anchor == null) return@LaunchedEffect
            // 相关推荐异步填入时，初始索引可能已被短列表夹到顶部。
            val ready = withTimeoutOrNull(1200L) {
                snapshotFlow { list.layoutInfo.totalItemsCount }.first { it > anchor.firstItem }
            }
            if (ready != null && !list.isScrollInProgress) {
                list.scrollToItem(anchor.firstItem, anchor.itemOffset)
            }
        }
        list
    }

@Composable
internal fun BindVideoBrowsingBackHandlers(
    theaterBackEnabled: Boolean,
    onExitTheater: () -> Unit,
    multiWindowFallbackEnabled: Boolean,
    exitLog: ((String, String) -> Unit)?,
    bvid: String,
    backStackSize: Int,
    onBack: () -> Unit,
) {
    androidx.activity.compose.BackHandler(enabled = multiWindowFallbackEnabled) {
        exitLog?.invoke("VIDEO_EXIT", "multiWindowBackFallback bvid=$bvid backStackSize=$backStackSize")
        onBack()
    }
    androidx.activity.compose.BackHandler(enabled = theaterBackEnabled) {
        onExitTheater()
    }
}

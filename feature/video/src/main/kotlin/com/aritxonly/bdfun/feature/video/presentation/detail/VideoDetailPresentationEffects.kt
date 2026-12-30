package com.aritxonly.bdfun.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import kotlin.math.roundToInt

@Composable
fun BindVideoFullscreenState(ui: VideoDetailUiStateHolder) {
    val fullscreen by ui.fullscreen
    var coinSheet by ui.coinSheet
    var favSheet by ui.favSheet
    // 退出全屏同步退出竖屏信息流；进入全屏时收回投币/收藏弹层。
    val portrait = LocalPortraitMode.current
    LaunchedEffect(fullscreen) {
        if (!fullscreen) {
            portrait?.active = false
        } else {
            coinSheet = false
            favSheet = false
        }
    }
}

@Composable
fun ReconcileVideoPager(pager: androidx.compose.foundation.pager.PagerState) {
    // 兜底：极少数情况下 pager 停在上一次拖动的中间位置，
    // 松手后强制吸附到最近的一页，避免停在 0.3 / 0.7 这种位置。
    LaunchedEffect(pager) {
        snapshotFlow {
            if (pager.isScrollInProgress || pager.pageCount == 0) 0f else pager.currentPageOffsetFraction
        }.collect { offset ->
            if (kotlin.math.abs(offset) > 0.02f) {
                val target = (pager.currentPage + offset)
                    .roundToInt()
                    .coerceIn(0, pager.pageCount - 1)
                runCatching { pager.animateScrollToPage(target) }
            }
        }
    }

}

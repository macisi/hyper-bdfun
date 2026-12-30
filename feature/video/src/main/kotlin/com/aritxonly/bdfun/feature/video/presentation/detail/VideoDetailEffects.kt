package com.aritxonly.bdfun.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.pager.PagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue

@Composable
fun BindVideoDetailEffects(
    request: VideoScreenRequest,
    content: VideoScreenContent,
    holders: VideoScreenStateHolders,
    pager: PagerState,
    ports: VideoDetailEffectPorts,
    portraitVideo: Boolean = false,
) {
    val detail = content.read.detail
    val currentCid = content.selection.cid
    val ui = holders.ui
    var fullscreen by ui.fullscreen
    val portrait = LocalPortraitMode.current
    LaunchedEffect(ui.favSheet.value) {
        if (ui.favSheet.value) holders.session.onFavoritesSheetOpened()
    }
    // 非全屏、非竖屏详情弹窗的根页面返回交给 VideoActivityContent 的 PredictiveBackHandler，保留跟手缩放/位移退场。
    BackHandler(enabled = fullscreen || portrait?.detailTab != null) {
        when {
            portrait?.detailTab != null -> portrait.detailTab = null
            fullscreen && portrait?.directExit != null -> portrait.directExit?.invoke()
            fullscreen -> fullscreen = false
        }
    }
    RegisterVideoDanmakuSender(detail, currentCid, holders.session, ports)
    BindVideoFullscreenState(ui = ui)
    BindBackgroundVideoMetadata(request.video, detail, currentCid, content.selection.quality, ports)
    ReconcileVideoPager(pager)
}

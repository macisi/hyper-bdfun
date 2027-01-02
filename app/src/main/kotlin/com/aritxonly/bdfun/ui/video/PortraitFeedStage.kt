package com.aritxonly.bdfun.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/**
 * 竖屏短视频信息流的轻量单层舞台。
 *
 * 切页期间彻底绕开 `TeakActivityScaffold` / `TeakRootPage` / `LayerBackdrop` / 详情页覆盖层等重量级外壳，
 * 将每页冷组合与布局节点数压至最低；「简介 / 评论」抽屉仍由 `PortraitSheetHost` 按需懒挂载。
 */
@Composable
internal fun PortraitFeedStage(
    body: @Composable () -> Unit,
) {
    Box(modifier = Modifier.fillMaxSize()) {
        body()
        com.aritxonly.teakui.navigation.LocalTeakMorphMenu.current?.let {
            com.aritxonly.teakui.navigation.TeakMorphMenuOverlay(it)
        }
    }
}

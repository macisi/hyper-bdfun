package com.aritxonly.bdfun.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color

@Composable
internal fun LiveRoomRender.LandscapeLiveLayout(
    /** 宽屏分屏进入的全屏要退回分屏，而不是像手机横屏那样转回竖屏。 */
    onToggleFullscreen: () -> Unit = this.onToggleFullscreen,
) {
    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black),
    ) {
        LiveVideoStageContent(
            fullscreen = true,
            onChromeToggleFullscreen = onToggleFullscreen,
            onChromeBack = onToggleFullscreen,
        )
        // 横屏就是全屏播放：底部不再挂输入框和点赞，避免盖在画面上。
    }
}

/* ------------------------------------------------------------------ */
/* 顶栏：返回键 + 主播信息 + 省略号                                     */
/* ------------------------------------------------------------------ */

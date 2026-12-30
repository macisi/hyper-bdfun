package com.aritxonly.bdfun.ui

import androidx.activity.compose.LocalActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import com.aritxonly.bdfun.design.releaseWindowBrightness

@Composable
internal fun BindPlayerWindowBrightness(videoKey: String, cid: Long, pip: Boolean, fullscreen: Boolean) {
    val window = LocalActivity.current?.window ?: return
    // 全屏退回半屏仍在同一个 Activity，系统不会自动解除窗口覆盖。
    if (fullscreen) DisposableEffect(window) { onDispose { window.releaseWindowBrightness() } }
    DisposableEffect(window, videoKey, cid, pip) {
        window.releaseWindowBrightness()
        onDispose { window.releaseWindowBrightness() }
    }
}

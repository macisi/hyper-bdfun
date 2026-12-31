package com.aritxonly.bdfun.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * 竖屏清屏的会话状态。
 *
 * 清屏只隐藏顶栏、标题/UP 信息、右侧操作和底部工具栏（含弹幕栏），进度条始终保留。
 * 状态跟随当前竖屏会话：翻到下一个视频时保持，退出竖屏时由 [onLeavePortrait] 清理。
 */
internal class PortraitClearScreenState {
    var active by mutableStateOf(false)
        private set

    /** 顶栏、标题/UP 信息、右侧操作和底部工具栏共用一个显隐条件。 */
    val chromeVisible: Boolean get() = !active

    fun toggle() {
        active = !active
    }

    /**
     * 画面单击：清屏时只退出清屏；否则才交给播放/暂停。
     * @return 是否把这次点击交给了播放/暂停
     */
    fun onSurfaceTap(togglePlayback: () -> Unit): Boolean {
        if (active) {
            active = false
            return false
        }
        togglePlayback()
        return true
    }

    /** 退出竖屏时清理，避免下一次进入沿用旧状态。 */
    fun onLeavePortrait() {
        active = false
    }
}

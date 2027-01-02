package com.aritxonly.bdfun.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf

class PortraitMode(
    val bottomLift: Boolean,
    val search: () -> Unit,
    /** 普通视频页（详情页点「竖屏」进入）保留当前页直连输出；竖屏信息流入口仍走图层合成。 */
    val enteredFromDetail: Boolean = true,
) {
    var directExit: (() -> Unit)? = null
    var showEntry by mutableStateOf(true)
    var foreground: PortraitPlaybackSlot? = null
    var selected: PortraitPreparedVideo? = null
    val prepared = androidx.compose.runtime.mutableStateMapOf<String, PortraitPreparedVideo>()
    val residents = mutableMapOf<String, PortraitPlaybackSlot>()
    var manualPause by mutableStateOf(false)
    internal val clearScreen = PortraitClearScreenState()
    var detailTab by mutableStateOf<Int?>(null)
    var active by mutableStateOf(false)
    var bufferReady by mutableStateOf(false)
    var failedVideo by mutableStateOf<String?>(null)
    var consecutiveFailures = 0
    var blocked by mutableStateOf(false)
    /** 竖屏模式的画面上长按加速；由播放器布局写入，退出竖屏时清理。 */
    var boostActions: StoryBoostActions? = null

    /** 落到下一个视频时清掉上一页的暂停与缓冲就绪标记；清屏属于观看会话，保持原状。 */
    fun onVideoSwitched() {
        manualPause = false
        bufferReady = false
    }

    /** 退出竖屏后清屏状态不能留给下一次进入。 */
    fun onLeavePortrait() {
        clearScreen.onLeavePortrait()
    }
}

val LocalPortraitSheetHeight = androidx.compose.runtime.compositionLocalOf { 0f }
val LocalPortraitMode = staticCompositionLocalOf<PortraitMode?> { null }
internal val LocalPortraitActions = staticCompositionLocalOf<VideoPlayerActions?> { null }

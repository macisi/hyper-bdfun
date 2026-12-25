package com.aritxonly.bdfun

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

internal enum class MainTabShortcut {
    HOME,
    LIVE,
    SEARCH,
}

/**
 * 跨 Activity 的主壳页面跳转请求。
 *
 * 视频页回首页、HyperOS 4 桌面长按快捷方式以及桌面小组件入口都会在 MainActivity 启动或
 * 回到前台时写入请求，由主壳在组合期内消费并清理，确保重建也不丢失目标。
 */
internal class MainTabRequestStateHolder {
    var pendingShortcut by mutableStateOf<MainTabShortcut?>(null)
        private set
    var requestSeq by mutableIntStateOf(0)
        private set

    val pendingHome: Boolean
        get() = pendingShortcut == MainTabShortcut.HOME

    fun requestHome() {
        pendingShortcut = MainTabShortcut.HOME
        requestSeq++
    }

    fun request(target: MainTabShortcut) {
        pendingShortcut = target
        requestSeq++
    }

    fun consumeHome() {
        if (pendingShortcut == MainTabShortcut.HOME) pendingShortcut = null
    }

    fun consumeShortcut() {
        pendingShortcut = null
    }
}

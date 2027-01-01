package com.bytedance.danmaku.render.engine

import android.view.View
import com.bytedance.danmaku.render.engine.control.DanmakuController

interface DanmakuRenderHost {
    val controller: DanmakuController
    val maxFrameRate: Int
    val renderedFrameCount: Long
    val isNativeFrameRateHighActive: Boolean
    fun setMaxFrameRate(fps: Int)
    fun requestRenderFrame(delayMs: Long = 0L)
    fun cancelRenderFrames()
    fun asView(): View
}

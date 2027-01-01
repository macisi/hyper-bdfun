package com.bytedance.danmaku.render.engine

import android.os.Looper
import android.os.SystemClock
import android.view.Choreographer
import android.view.View

/**
 * [DanmakuView] 与 [DanmakuSurfaceView] 共用的 Choreographer 帧调度状态机。
 * 统一管理限帧步进（[RenderFrameCadence]）、延迟唤醒合并、主线程切换以及高刷投票触发时机。
 */
internal class DanmakuFrameScheduler(
    private val view: View,
    private val canRender: () -> Boolean,
    private val onFrame: (frameTimeNs: Long) -> Unit,
    private val onVoteChanged: (active: Boolean) -> Unit,
    private val onCancel: () -> Unit = {},
) {
    private val cadence = RenderFrameCadence()
    private var framePending = false
    private var needsFrame = false
    private var wakeAtMs = 0L

    private val wakeFrame = Runnable {
        wakeAtMs = 0L
        enqueueFrame()
    }

    private val renderFrame = Choreographer.FrameCallback { timeNs ->
        framePending = false
        if (canRender() && needsFrame) {
            if (cadence.shouldRender(timeNs)) {
                needsFrame = false
                cadence.onFrame(timeNs)
                onFrame(timeNs)
            } else {
                enqueueFrame()
            }
        } else {
            onVoteChanged(false)
        }
    }

    val maxFrameRate: Int
        get() = cadence.maxFrameRate

    val isActive: Boolean
        get() = framePending || needsFrame

    fun setMaxFrameRate(fps: Int) {
        val previous = cadence.maxFrameRate
        cadence.setMaxFrameRate(fps)
        onVoteChanged(isActive)
        if (fps != previous && (fps <= 0 || (previous > 0 && fps > previous)) && canRender()) {
            requestRenderFrame()
        }
    }

    fun requestRenderFrame(delayMs: Long = 0L) {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            view.post { requestRenderFrame(delayMs) }
            return
        }
        needsFrame = true
        if (!canRender()) return
        if (delayMs <= 0L) {
            view.removeCallbacks(wakeFrame)
            wakeAtMs = 0L
            enqueueFrame()
        } else if (!framePending) {
            val deadline = SystemClock.uptimeMillis() + delayMs
            if (wakeAtMs == 0L || deadline < wakeAtMs) {
                view.removeCallbacks(wakeFrame)
                wakeAtMs = deadline
                view.postDelayed(wakeFrame, delayMs)
            }
        }
    }

    fun cancelRenderFrames() {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            view.post { cancelRenderFrames() }
            return
        }
        view.removeCallbacks(wakeFrame)
        if (framePending) Choreographer.getInstance().removeFrameCallback(renderFrame)
        framePending = false
        wakeAtMs = 0L
        needsFrame = false
        onCancel()
        cadence.reset()
        onVoteChanged(false)
    }

    fun updateVisibilityScheduling() {
        if (canRender()) requestRenderFrame() else cancelRenderFrames()
    }

    fun onDrawCompleted() {
        if (!framePending) {
            onVoteChanged(false)
        }
    }

    private fun enqueueFrame() {
        if (!canRender()) return
        onVoteChanged(true)
        if (framePending) return
        framePending = true
        Choreographer.getInstance().postFrameCallback(renderFrame)
    }
}

/** 按当前弹幕活跃状态向系统 LTPO 投票高刷或撤回偏好（`runCatching` 兼容低 API 单测沙箱）。 */
internal fun View.applyRequestedFrameRateHigh(highRefresh: Boolean) {
    runCatching {
        setRequestedFrameRate(
            if (highRefresh) {
                View.REQUESTED_FRAME_RATE_CATEGORY_HIGH
            } else {
                View.REQUESTED_FRAME_RATE_CATEGORY_NO_PREFERENCE
            },
        )
    }
}

/*
 * Copyright (C) 2022 ByteDance Inc
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package com.bytedance.danmaku.render.engine

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.os.Build
import android.os.Looper
import android.os.SystemClock
import android.util.AttributeSet
import android.view.Choreographer
import android.view.MotionEvent
import android.view.View
import androidx.annotation.RequiresApi
import com.bytedance.danmaku.render.engine.control.DanmakuController

/**
 * Created by dss886 on 2018/11/6.
 * The view danmaku will be drawn on.
 */
@Suppress("unused")
class DanmakuView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0,
) : View(context, attrs, defStyleAttr) {

    @Suppress("MemberVisibilityCanBePrivate")
    val controller: DanmakuController = DanmakuController(this)

    private val cadence = RenderFrameCadence()
    private var framePending = false
    private var needsFrame = false
    private var wakeAtMs = 0L
    private var lastVsyncTimeNs = 0L
    private var viewVoteHighActive = false
    internal val isNativeFrameRateHighActive: Boolean
        get() = viewVoteHighActive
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
                lastVsyncTimeNs = timeNs
                invalidate()
            } else {
                enqueueFrame()
            }
        } else {
            syncNativeFrameRateVote(active = false)
        }
    }

    /**
     * 实际绘制的帧数，供调试页验证限帧结果。
     * 只在真正 draw 时累加，所以它反映的是用户看到的更新次数，不是调度次数。
     */
    @Volatile
    var renderedFrameCount: Long = 0L
        private set

    /** 当前最大帧率上限；0 表示跟随屏幕刷新率（120Hz 自适应）。 */
    val maxFrameRate: Int
        get() = cadence.maxFrameRate

    /** 限制最大帧率；fps <= 0 表示不限制（跟随屏幕刷新率 / 120Hz 自适应）。 */
    fun setMaxFrameRate(fps: Int) {
        val previous = cadence.maxFrameRate
        cadence.setMaxFrameRate(fps)
        syncNativeFrameRateVote(active = framePending || needsFrame)
        if (fps != previous && (fps <= 0 || (previous > 0 && fps > previous)) && canRender()) {
            requestRenderFrame()
        }
    }

    internal fun requestRenderFrame(delayMs: Long = 0L) {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            post { requestRenderFrame(delayMs) }
            return
        }
        needsFrame = true
        if (!canRender()) return
        if (delayMs <= 0L) {
            removeCallbacks(wakeFrame)
            wakeAtMs = 0L
            enqueueFrame()
        } else if (!framePending) {
            val deadline = SystemClock.uptimeMillis() + delayMs
            if (wakeAtMs == 0L || deadline < wakeAtMs) {
                removeCallbacks(wakeFrame)
                wakeAtMs = deadline
                postDelayed(wakeFrame, delayMs)
            }
        }
    }

    internal fun cancelRenderFrames() {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            post { cancelRenderFrames() }
            return
        }
        removeCallbacks(wakeFrame)
        if (framePending) Choreographer.getInstance().removeFrameCallback(renderFrame)
        framePending = false
        wakeAtMs = 0L
        needsFrame = false
        lastVsyncTimeNs = 0L
        cadence.reset()
        syncNativeFrameRateVote(active = false)
    }

    private fun canRender() = isAttachedToWindow && isShown && windowVisibility == VISIBLE

    private fun enqueueFrame() {
        if (!canRender()) return
        syncNativeFrameRateVote(active = true)
        if (framePending) return
        framePending = true
        Choreographer.getInstance().postFrameCallback(renderFrame)
    }

    /**
     * 仅在活跃播放、开启 120Hz 自适应高刷弹幕（maxFrameRate == 0）且持续调度渲染帧时向 LTPO 投 HIGH 票；
     * 暂停、空窗休眠等待或关闭高刷弹幕时撤回为 NO_PREFERENCE，绝不在全屏 24/30fps 视频静止观看时把面板拉回 60Hz。
     */
    private fun syncNativeFrameRateVote(active: Boolean) {
        val wantHigh = active && controller.isPlaying && cadence.maxFrameRate <= 0 && canRender()
        if (wantHigh == viewVoteHighActive) return
        viewVoteHighActive = wantHigh
        if (Build.VERSION.SDK_INT >= 35) {
            DanmakuViewFrameRateApi35.applyCategory(this, wantHigh)
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        requestRenderFrame()
    }

    override fun onDetachedFromWindow() {
        cancelRenderFrames()
        super.onDetachedFromWindow()
    }

    override fun onVisibilityChanged(changedView: View, visibility: Int) {
        super.onVisibilityChanged(changedView, visibility)
        // View's constructor may call this before Kotlin fields have been initialized.
        if (controllerReady) updateVisibilityScheduling()
    }

    override fun onWindowVisibilityChanged(visibility: Int) {
        super.onWindowVisibilityChanged(visibility)
        if (controllerReady) updateVisibilityScheduling()
    }

    private var controllerReady = false
    init { controllerReady = true }

    private fun updateVisibilityScheduling() {
        if (canRender()) requestRenderFrame() else cancelRenderFrames()
    }

    override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
        super.onLayout(changed, left, top, right, bottom)
        controller.onLayoutSizeChanged(right - left, bottom - top)
    }

    override fun draw(canvas: Canvas) {
        super.draw(canvas)
        val frameTimeNs = lastVsyncTimeNs.takeIf { it > 0L } ?: System.nanoTime()
        lastVsyncTimeNs = 0L
        controller.draw(this, canvas, frameTimeNs)
        renderedFrameCount++
        if (!framePending) {
            syncNativeFrameRateVote(active = false)
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (controller.onTouchEvent(event)) {
            return true
        }
        return super.onTouchEvent(event)
    }
}

@RequiresApi(35)
private object DanmakuViewFrameRateApi35 {
    fun applyCategory(view: View, highRefresh: Boolean) {
        runCatching {
            view.setRequestedFrameRate(
                if (highRefresh) {
                    View.REQUESTED_FRAME_RATE_CATEGORY_HIGH
                } else {
                    View.REQUESTED_FRAME_RATE_CATEGORY_NO_PREFERENCE
                },
            )
        }
    }
}

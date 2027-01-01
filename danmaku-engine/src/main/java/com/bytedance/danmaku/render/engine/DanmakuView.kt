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
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import com.bytedance.danmaku.render.engine.control.DanmakuController

/**
 * 基于普通 [View] 的弹幕渲染宿主视图。
 */
@Suppress("unused")
class DanmakuView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0,
) : View(context, attrs, defStyleAttr), DanmakuRenderHost {

    @Suppress("MemberVisibilityCanBePrivate")
    override val controller: DanmakuController = DanmakuController(this)

    private var lastVsyncTimeNs = 0L
    private var viewVoteHighActive = false
    override val isNativeFrameRateHighActive: Boolean
        get() = viewVoteHighActive

    private val scheduler: DanmakuFrameScheduler = DanmakuFrameScheduler(
        view = this,
        canRender = ::canRender,
        onFrame = { timeNs ->
            lastVsyncTimeNs = timeNs
            invalidate()
        },
        onVoteChanged = ::syncNativeFrameRateVote,
        onCancel = { lastVsyncTimeNs = 0L },
    )

    /**
     * 实际绘制的帧数，供调试页验证限帧结果。
     * 只在真正 draw 时累加，所以它反映的是用户看到的更新次数，不是调度次数。
     */
    @Volatile
    override var renderedFrameCount: Long = 0L
        private set

    /** 当前最大帧率上限；0 表示跟随屏幕刷新率（120Hz 自适应）。 */
    override val maxFrameRate: Int
        get() = scheduler.maxFrameRate

    /** 限制最大帧率；fps <= 0 表示不限制（跟随屏幕刷新率 / 120Hz 自适应）。 */
    override fun setMaxFrameRate(fps: Int) = scheduler.setMaxFrameRate(fps)

    override fun requestRenderFrame(delayMs: Long) = scheduler.requestRenderFrame(delayMs)

    override fun cancelRenderFrames() = scheduler.cancelRenderFrames()

    private fun canRender() = isAttachedToWindow && isShown && windowVisibility == VISIBLE

    /**
     * 仅在活跃播放、开启 120Hz 自适应高刷弹幕（maxFrameRate == 0）且持续调度渲染帧时向 LTPO 投 HIGH 票；
     * 暂停、空窗休眠等待或关闭高刷弹幕时撤回为 NO_PREFERENCE，绝不在全屏 24/30fps 视频静止观看时把面板拉回 60Hz。
     */
    private fun syncNativeFrameRateVote(active: Boolean) {
        val wantHigh = active && controller.isPlaying && scheduler.maxFrameRate <= 0 && canRender()
        if (wantHigh == viewVoteHighActive) return
        viewVoteHighActive = wantHigh
        applyRequestedFrameRateHigh(wantHigh)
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
        if (controllerReady) scheduler.updateVisibilityScheduling()
    }

    override fun onWindowVisibilityChanged(visibility: Int) {
        super.onWindowVisibilityChanged(visibility)
        if (controllerReady) scheduler.updateVisibilityScheduling()
    }

    private var controllerReady = false
    init { controllerReady = true }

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
        scheduler.onDrawCompleted()
    }

    override fun asView(): View = this

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (controller.onTouchEvent(event)) {
            return true
        }
        return super.onTouchEvent(event)
    }
}

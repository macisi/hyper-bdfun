package com.bytedance.danmaku.render.engine

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.PorterDuff
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.Surface
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.view.View
import com.bytedance.danmaku.render.engine.control.DanmakuController

/**
 * 独立透明媒体覆盖层弹幕宿主（[SurfaceView]）。
 * 通过硬件加速的 [SurfaceHolder.lockHardwareCanvas] 直接提交透明图层给 SurfaceFlinger/HWC 合成，
 * 避免 60fps 弹幕重绘触发整窗 `VRI` Compose/HWUI 遍历；本覆盖层仅用 `FRAME_RATE_COMPATIBILITY_DEFAULT`
 * 自管弹幕帧率投票，与视频主层 `FIXED_SOURCE` 职责正交。
 */
class DanmakuSurfaceView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0,
) : SurfaceView(context, attrs, defStyleAttr), SurfaceHolder.Callback, DanmakuRenderHost {

    @Suppress("MemberVisibilityCanBePrivate")
    override val controller: DanmakuController = DanmakuController(this)

    private var surfaceReady = false
    private var controllerReady = false
    private var viewVoteHighActive = false
    private var lastSurfaceFrameRate = -1f

    private val scheduler: DanmakuFrameScheduler = DanmakuFrameScheduler(
        view = this,
        canRender = ::canRender,
        onFrame = { timeNs ->
            drawSurfaceFrame(timeNs)
            onDrawCompleted()
        },
        onVoteChanged = ::syncFrameRateVotes,
    )

    override val isNativeFrameRateHighActive: Boolean
        get() = viewVoteHighActive

    @Volatile
    override var renderedFrameCount: Long = 0L
        private set

    override val maxFrameRate: Int
        get() = scheduler.maxFrameRate

    init {
        setZOrderMediaOverlay(true)
        holder.setFormat(PixelFormat.TRANSLUCENT)
        holder.addCallback(this)
        controllerReady = true
    }

    override fun setMaxFrameRate(fps: Int) = scheduler.setMaxFrameRate(fps)

    override fun requestRenderFrame(delayMs: Long) = scheduler.requestRenderFrame(delayMs)

    override fun cancelRenderFrames() = scheduler.cancelRenderFrames()

    override fun asView(): View = this

    private fun canRender() = surfaceReady && isAttachedToWindow && isShown && windowVisibility == VISIBLE

    private fun onDrawCompleted() {
        scheduler.onDrawCompleted()
    }

    private fun drawSurfaceFrame(frameTimeNs: Long) {
        if (!surfaceReady || width <= 0 || height <= 0) return
        val surface = holder.surface ?: return
        if (!surface.isValid) return
        val canvas = runCatching { holder.lockHardwareCanvas() }.getOrNull() ?: return
        try {
            canvas.drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR)
            controller.draw(this, canvas, frameTimeNs)
            renderedFrameCount++
        } finally {
            runCatching { holder.unlockCanvasAndPost(canvas) }
        }
    }

    private fun syncFrameRateVotes(active: Boolean) {
        val activePlayback = active && controller.isPlaying && canRender()
        val wantHigh = activePlayback && scheduler.maxFrameRate <= 0
        if (wantHigh != viewVoteHighActive) {
            viewVoteHighActive = wantHigh
            applyRequestedFrameRateHigh(wantHigh)
        }
        val targetSurfaceFps = if (activePlayback && scheduler.maxFrameRate > 0) {
            scheduler.maxFrameRate.toFloat()
        } else {
            0f
        }
        if (surfaceReady && targetSurfaceFps != lastSurfaceFrameRate) {
            val surface = holder.surface?.takeIf { it.isValid } ?: return
            runCatching {
                surface.setFrameRate(
                    targetSurfaceFps,
                    Surface.FRAME_RATE_COMPATIBILITY_DEFAULT,
                    Surface.CHANGE_FRAME_RATE_ONLY_IF_SEAMLESS,
                )
            }
            lastSurfaceFrameRate = targetSurfaceFps
        }
    }

    override fun surfaceCreated(holder: SurfaceHolder) {
        surfaceReady = true
        lastSurfaceFrameRate = -1f
        syncFrameRateVotes(active = scheduler.isActive)
        requestRenderFrame()
    }

    override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
        controller.onLayoutSizeChanged(width, height)
        requestRenderFrame()
    }

    override fun surfaceDestroyed(holder: SurfaceHolder) {
        surfaceReady = false
        lastSurfaceFrameRate = -1f
        cancelRenderFrames()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        requestRenderFrame()
    }

    override fun onDetachedFromWindow() {
        surfaceReady = false
        cancelRenderFrames()
        super.onDetachedFromWindow()
    }

    override fun onVisibilityChanged(changedView: View, visibility: Int) {
        super.onVisibilityChanged(changedView, visibility)
        if (controllerReady) scheduler.updateVisibilityScheduling()
    }

    override fun onWindowVisibilityChanged(visibility: Int) {
        super.onWindowVisibilityChanged(visibility)
        if (controllerReady) scheduler.updateVisibilityScheduling()
    }

    override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
        super.onLayout(changed, left, top, right, bottom)
        controller.onLayoutSizeChanged(right - left, bottom - top)
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (controller.onTouchEvent(event)) {
            return true
        }
        return super.onTouchEvent(event)
    }
}

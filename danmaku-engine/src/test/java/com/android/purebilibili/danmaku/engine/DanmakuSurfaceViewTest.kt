package com.android.purebilibili.danmaku.engine

import android.app.Activity
import android.graphics.PixelFormat
import android.os.Looper
import android.view.View
import com.bytedance.danmaku.render.engine.DanmakuSurfaceView
import com.bytedance.danmaku.render.engine.DanmakuView
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.util.ReflectionHelpers
import java.time.Duration
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], manifest = Config.NONE)
class DanmakuSurfaceViewTest {

    @Test
    fun surfaceModeRenderViewHostsDanmakuSurfaceViewAndSwitchesFrameRateCapsSafely() {
        val activityController = Robolectric.buildActivity(Activity::class.java).create()
        val activity = activityController.get()
        val renderView = DanmakuRenderView(activity, useSurfaceView = true)
        assertTrue(renderView.useSurfaceView)
        val surfaceView = renderView.getChildAt(0) as DanmakuSurfaceView

        activity.setContentView(renderView)
        activityController.start().resume().visible()
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(20))
        ReflectionHelpers.getField<Any?>(surfaceView, "mAttachInfo")?.let { attachInfo ->
            ReflectionHelpers.setField(attachInfo, "mWindowVisibility", View.VISIBLE)
        }
        renderView.measure(
            View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(600, View.MeasureSpec.EXACTLY),
        )
        renderView.layout(0, 0, 1080, 600)

        assertEquals(0, renderView.maxFrameRate)
        renderView.setMaxFrameRate(60)
        assertEquals(60, renderView.maxFrameRate)
        renderView.setMaxFrameRate(0)
        assertEquals(0, renderView.maxFrameRate)

        val item = DanmakuItem().apply {
            danmakuId = 1L
            text = "独立 Surface 弹幕"
            showAtTime = 0L
            layerType = DANMAKU_LAYER_SCROLL
        }
        surfaceView.surfaceCreated(surfaceView.holder)
        surfaceView.surfaceChanged(surfaceView.holder, PixelFormat.TRANSLUCENT, 1080, 600)
        renderView.engine.replaceWindow(DanmakuWindow(1, listOf(1), listOf(item)), 0L)
        renderView.engine.start(0L)
        assertTrue(renderView.isNativeFrameRateHighActive)

        Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(40))

        renderView.engine.pause()
        assertFalse(renderView.isNativeFrameRateHighActive)

        renderView.engine.start(16L)
        surfaceView.surfaceDestroyed(surfaceView.holder)
        assertFalse(renderView.isNativeFrameRateHighActive)

        renderView.releaseRenderer()
    }

    @Test
    fun surfaceModeRenderViewKeepsDefaultViewModeBackwardsCompatible() {
        val activity = Robolectric.buildActivity(Activity::class.java).create().get()
        val renderView = DanmakuRenderView(activity)
        assertFalse(renderView.useSurfaceView)
        assertTrue(renderView.getChildAt(0) is DanmakuView)
        renderView.releaseRenderer()
    }
}

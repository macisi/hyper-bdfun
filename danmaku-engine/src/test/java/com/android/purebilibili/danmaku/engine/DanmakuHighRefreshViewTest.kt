package com.android.purebilibili.danmaku.engine

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.view.View
import com.android.purebilibili.danmaku.engine.DANMAKU_LAYER_SCROLL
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
class DanmakuHighRefreshViewTest {
    @Test
    fun renderViewSwitchesBetween120HzAdaptiveAnd60FpsCapSafelyOnSdk33() {
        val activityController = Robolectric.buildActivity(Activity::class.java).create()
        val activity = activityController.get()
        val renderView = DanmakuRenderView(activity)
        activity.setContentView(renderView)
        activityController.start().resume().visible()
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(20))
        renderView.measure(
            View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(600, View.MeasureSpec.EXACTLY),
        )
        renderView.layout(0, 0, 1080, 600)

        val bitmap = Bitmap.createBitmap(1080, 600, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        assertEquals(0, renderView.maxFrameRate)
        renderView.setMaxFrameRate(60)
        assertEquals(60, renderView.maxFrameRate)
        renderView.setMaxFrameRate(0)
        assertEquals(0, renderView.maxFrameRate)

        val item = DanmakuItem().apply {
            danmakuId = 1L
            text = "120Hz 高刷弹幕"
            showAtTime = 0L
            layerType = DANMAKU_LAYER_SCROLL
        }
        renderView.engine.replaceWindow(DanmakuWindow(1, listOf(1), listOf(item)), 0L)
        renderView.engine.start(0L)
        renderView.draw(canvas)
        assertTrue(renderView.renderedFrameCount >= 1L)

        renderView.releaseRenderer()
        bitmap.recycle()
    }

    @Test
    fun nativeFrameRateHighVoteFollowsActivePlaybackAndWithdrawsWhenPausedOrBlank() {
        val activityController = Robolectric.buildActivity(Activity::class.java).create()
        val activity = activityController.get()
        val danmakuView = DanmakuView(activity)
        activity.setContentView(danmakuView)
        activityController.start().resume().visible()
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(20))
        ReflectionHelpers.getField<Any?>(danmakuView, "mAttachInfo")?.let { attachInfo ->
            ReflectionHelpers.setField(attachInfo, "mWindowVisibility", View.VISIBLE)
        }
        danmakuView.measure(
            View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(600, View.MeasureSpec.EXACTLY),
        )
        danmakuView.layout(0, 0, 1080, 600)

        val engine = ByteDanceDanmakuEngine(danmakuView)
        val bitmap = Bitmap.createBitmap(1080, 600, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        // 暂停态附着与单帧静态绘制绝不投 HIGH 票。
        assertFalse(danmakuView.isNativeFrameRateHighActive)
        danmakuView.draw(canvas)
        assertFalse(danmakuView.isNativeFrameRateHighActive)

        val item = DanmakuItem().apply {
            danmakuId = 1L
            text = "120Hz 高刷弹幕"
            showAtTime = 0L
            layerType = DANMAKU_LAYER_SCROLL
        }
        engine.replaceWindow(DanmakuWindow(1, listOf(1), listOf(item)), 0L)
        engine.start(0L)
        assertTrue(danmakuView.isNativeFrameRateHighActive)

        danmakuView.draw(canvas)
        assertTrue(danmakuView.isNativeFrameRateHighActive)

        // 切到 60fps 限帧时撤回 HIGH，恢复 0 后重投 HIGH。
        danmakuView.setMaxFrameRate(60)
        assertFalse(danmakuView.isNativeFrameRateHighActive)
        danmakuView.setMaxFrameRate(0)
        assertTrue(danmakuView.isNativeFrameRateHighActive)

        // 暂停后立即撤回 HIGH 票。
        engine.pause()
        assertFalse(danmakuView.isNativeFrameRateHighActive)

        // 播放中若屏上无弹幕且不续帧（pauseInvalidateWhenBlank），draw 结束后撤回 HIGH 票。
        engine.stop()
        engine.replaceWindow(DanmakuWindow(1, emptyList(), emptyList()), 0L)
        engine.start(0L)
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(20))
        danmakuView.draw(canvas)
        assertFalse(danmakuView.isNativeFrameRateHighActive)

        engine.close()
        bitmap.recycle()
    }
}

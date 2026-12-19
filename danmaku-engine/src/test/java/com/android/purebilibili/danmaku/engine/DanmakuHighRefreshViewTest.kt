package com.android.purebilibili.danmaku.engine

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], manifest = Config.NONE)
class DanmakuHighRefreshViewTest {
    @Test
    fun renderViewSwitchesBetween120HzAdaptiveAnd60FpsCapSafelyOnSdk33() {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        val renderView = DanmakuRenderView(activity)
        activity.setContentView(renderView)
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
            text = "120Hz 高刷弹幕"
            showAtTime = 0L
            layerType = DANMAKU_LAYER_SCROLL
        }
        renderView.engine.replaceWindow(DanmakuWindow(1, listOf(1), listOf(item)), 0L)
        renderView.engine.start(0L)

        val bitmap = Bitmap.createBitmap(1080, 600, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        renderView.draw(canvas)
        assertTrue(renderView.renderedFrameCount >= 1L)

        renderView.releaseRenderer()
        bitmap.recycle()
    }
}

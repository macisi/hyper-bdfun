package com.bytedance.danmaku.render.engine.render.draw.text

import android.app.Activity
import com.bytedance.danmaku.render.engine.DanmakuView
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], manifest = Config.NONE)
class TextBitmapCacheTest {
    @Test
    fun cacheEnforcesDimensionAndByteBudgetAndReclaimsOnRelease() {
        val cache = TextBitmapCache(
            maxTotalBytes = 1024L,
            maxBitmapWidth = 64,
            maxBitmapHeight = 32,
        )
        assertNull(cache.allocate(65, 16))
        assertNull(cache.allocate(16, 33))
        assertNull(cache.allocate(0, 16))

        // 16 x 16 x 4 = 1024 bytes
        val first = cache.allocate(16, 16)
        assertNotNull(first)
        assertEquals(1024L, cache.currentBytes)

        // 超出总字节预算应拒绝分配
        assertNull(cache.allocate(2, 2))

        cache.release(first)
        assertTrue(first.isRecycled)
        assertEquals(0L, cache.currentBytes)

        val second = cache.allocate(8, 8)
        assertNotNull(second)
        assertEquals(256L, cache.currentBytes)
        cache.release(second)
        assertEquals(0L, cache.currentBytes)
    }

    @Test
    fun commonAlphaConfigDoesNotMutateDanmakuViewAlpha() {
        val activity = Robolectric.buildActivity(Activity::class.java).create().get()
        val view = DanmakuView(activity)
        assertEquals(1f, view.alpha)

        view.controller.config.common.alpha = 128
        assertEquals(1f, view.alpha)
        assertEquals(128, view.controller.config.common.alpha)
    }
}

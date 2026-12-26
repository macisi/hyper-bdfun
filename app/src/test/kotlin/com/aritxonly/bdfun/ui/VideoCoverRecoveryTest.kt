package com.aritxonly.bdfun.ui

import coil3.request.CachePolicy
import coil3.request.transitionFactory
import coil3.transition.CrossfadeTransition
import coil3.transition.Transition
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], manifest = Config.NONE)
class VideoCoverRecoveryTest {
    @Test
    fun buildImageRequestHonorsCrossfadeFalseAndRetryExtraKey() {
        val context = RuntimeEnvironment.getApplication()
        val url = "https://i0.hdslb.com/bfs/archive/sample.jpg@480w_270h_1c.webp"

        val listReq = buildImageRequest(context, url, crossfade = false, size = 720)
        assertEquals(Transition.Factory.NONE, listReq.transitionFactory)
        assertEquals(CachePolicy.ENABLED, listReq.memoryCachePolicy)
        assertEquals(CachePolicy.ENABLED, listReq.diskCachePolicy)

        val fadeReq = buildImageRequest(context, url, crossfade = true, size = 720)
        assertTrue(fadeReq.transitionFactory is CrossfadeTransition.Factory)

        val retrySameUrl = buildImageRequest(context, url, crossfade = false, size = 720, bypassCache = true, retryKey = 1)
        val retryAgain = buildImageRequest(context, url, crossfade = false, size = 720, bypassCache = true, retryKey = 2)
        assertEquals(CachePolicy.WRITE_ONLY, retrySameUrl.memoryCachePolicy)
        assertEquals(CachePolicy.WRITE_ONLY, retrySameUrl.diskCachePolicy)
        assertNotEquals(listReq, retrySameUrl)
        assertNotEquals(retrySameUrl, retryAgain)
    }

    @Test
    fun resolveCoverRequestSpecProgressesThroughCacheBypassAndBaseUrlFallback() {
        val raw = "http://i1.hdslb.com/bfs/archive/cover.jpg@480w_270h_1c.webp?foo=1"

        val attempt0 = resolveCoverRequestSpec(raw, 0)
        assertEquals("https://i1.hdslb.com/bfs/archive/cover.jpg@480w_270h_1c.webp?foo=1", attempt0.url)
        assertEquals(false, attempt0.bypassCache)
        assertEquals(0, attempt0.retryKey)

        val attempt1 = resolveCoverRequestSpec(raw, 1)
        assertEquals("https://i1.hdslb.com/bfs/archive/cover.jpg@480w_270h_1c.webp?foo=1", attempt1.url)
        assertEquals(true, attempt1.bypassCache)
        assertEquals(1, attempt1.retryKey)

        val attempt2 = resolveCoverRequestSpec(raw, 2)
        assertEquals("https://i1.hdslb.com/bfs/archive/cover.jpg?foo=1", attempt2.url)
        assertEquals(true, attempt2.bypassCache)
        assertEquals(2, attempt2.retryKey)
    }

    @Test
    fun normalizeAndStripHandleProtocolRelativeAndBlankInputs() {
        assertEquals("", normalizeCoverUrl("   "))
        assertEquals("https://i2.hdslb.com/a.jpg", normalizeCoverUrl("//i2.hdslb.com/a.jpg"))
        assertEquals("https://i2.hdslb.com/a.jpg", stripBiliCoverResizeSuffix("https://i2.hdslb.com/a.jpg@720w.webp"))
        assertEquals("https://i2.hdslb.com/a.jpg", stripBiliCoverResizeSuffix("https://i2.hdslb.com/a.jpg"))
    }
}

package com.aritxonly.bdfun.ui

import com.aritxonly.bdfun.feature.video.presentation.VideoPlaybackPlatform
import java.lang.reflect.Proxy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class PortraitPlayerPoolTest {
    private class FakePlayer(val id: String, val events: MutableList<String>) {
        val instance = Proxy.newProxyInstance(
            VideoPlaybackPlatform::class.java.classLoader,
            arrayOf(VideoPlaybackPlatform::class.java),
        ) { _, method, _ ->
            when (method.name) {
                "pause" -> { events += "$id:pause"; null }
                "release" -> { events += "$id:release"; null }
                else -> error("Unexpected call: ${method.name}")
            }
        } as VideoPlaybackPlatform
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsNonPositiveMaxSize() {
        PortraitPlayerPool(maxSize = 0) { error("should not create") }
    }

    @Test fun capsAtThreeRecyclesLruUnpinnedAndNotifiesEvictedOwner() {
        val events = mutableListOf<String>()
        var nextId = 0
        val pool = PortraitPlayerPool(maxSize = 3) { FakePlayer("p${++nextId}", events).instance }

        val p0 = pool.acquire("BV0") { events += "evict:BV0" }
        pool.markActive("BV0")
        val p1 = pool.acquire("BV1") { events += "evict:BV1" }
        val p2 = pool.acquire("BV2") { events += "evict:BV2" }
        assertEquals(3, pool.size)
        assertNotSame(p0, p1)
        assertNotSame(p1, p2)

        // BV0 is active (pinned) and oldest; BV1 is oldest unpinned so BV1 must be recycled & notified.
        val p3 = pool.acquire("BV3") { events += "evict:BV3" }
        assertEquals(3, pool.size)
        assertSame(p1, p3)
        assertEquals(listOf("p2:pause", "evict:BV1"), events)

        // Releasing owner keeps player warm and reusable without invoking stale eviction callback.
        pool.releaseOwner("BV2")
        assertSame(p2, pool.acquire("BV4"))
        assertEquals(listOf("p2:pause", "evict:BV1", "p3:pause"), events)

        pool.releaseAll()
        assertEquals(0, pool.size)
        assertEquals(listOf("p2:pause", "evict:BV1", "p3:pause", "p1:release", "p2:release", "p3:release"), events)
    }

    @Test fun detachedPlayerSurvivesReleaseAllForBackgroundHandoff() {
        val events = mutableListOf<String>()
        var nextId = 0
        val pool = PortraitPlayerPool(maxSize = 3) { FakePlayer("p${++nextId}", events).instance }

        val p0 = pool.acquire("page:0")
        val p1 = pool.acquire("page:1")
        assertTrue(pool.detachPlayer(p0))
        assertFalse(pool.detachPlayer(p0))
        assertEquals(1, pool.size)

        pool.releaseAll()
        assertEquals(0, pool.size)
        // Only p1 is released; p0 remains alive for background playback handoff.
        assertEquals(listOf("p2:release"), events)
    }
}

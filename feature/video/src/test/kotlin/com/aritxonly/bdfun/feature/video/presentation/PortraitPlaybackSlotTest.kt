package com.aritxonly.bdfun.ui

import com.aritxonly.bdfun.core.application.PlaybackController
import com.aritxonly.bdfun.core.application.PlaybackSnapshot
import com.aritxonly.bdfun.core.application.PlaybackSource
import com.aritxonly.bdfun.core.application.PlaybackSourceRefresher
import com.aritxonly.bdfun.core.application.PlaybackVideoOutputMode
import com.aritxonly.bdfun.core.application.PlaybackVideoTarget
import com.aritxonly.bdfun.feature.video.presentation.VideoPlaybackPlatform
import java.lang.reflect.Proxy
import org.junit.Assert.*
import org.junit.Test

class PortraitPlaybackSlotTest {
    private class Engine(private val name: String, private val events: MutableList<String>) {
        val sources = mutableListOf<PlaybackSource>()
        var listener: PlaybackController.Listener? = null
        val player = Proxy.newProxyInstance(
            VideoPlaybackPlatform::class.java.classLoader,
            arrayOf(VideoPlaybackPlatform::class.java),
        ) { _, method, args ->
            when (method.name) {
                "getUserAgent" -> "test-agent"
                "refresh" -> PlaybackSnapshot()
                "prepare" -> { sources += args!![0] as PlaybackSource; events += "$name:prepare"; null }
                "updateSourceRefresher" -> { events += "$name:refresher"; null }
                "play" -> { events += "$name:play"; null }
                "pause" -> { events += "$name:pause"; null }
                "release" -> { events += "$name:release"; null }
                "setSpeed" -> { events += "$name:speed"; null }
                "addListener" -> { listener = args!![0] as PlaybackController.Listener; null }
                "removeListener" -> { listener = null; null }
                else -> error("Unexpected player call: ${method.name}")
            }
        } as VideoPlaybackPlatform
    }

    private fun source(
        bvid: String,
        cid: Long,
        speed: Float = 1f,
        target: PlaybackVideoTarget? = null,
    ) = PlaybackSource(
        videoUrl = "https://example.test/$bvid", userAgent = "test-agent",
        autoPlay = false, mediaKey = "$bvid:$cid", speed = speed, videoTarget = target,
    )

    @Test fun preparesPausedAndMatchingActivationPlays() {
        val events = mutableListOf<String>()
        val engine = Engine("next", events)
        val slot = PortraitPlaybackSlot { _ -> engine.player }
        slot.prepare(source("BVnext", 42, 1.25f))
        val source = engine.sources.single()
        assertFalse(source.autoPlay)
        assertEquals("BVnext:42", source.mediaKey)
        assertEquals(1.25f, source.speed, 0f)
        slot.activate("other")
        assertEquals(listOf("next:prepare"), events)
        slot.activate("BVnext")
        assertEquals(listOf("next:prepare", "next:play"), events)
        engine.listener!!.onRenderedFirstFrame()
        assertEquals("BVnext:42", slot.frame)
    }

    @Test fun switchingAndReturningReusePreparedPlayersAndReleaseThem() {
        val events = mutableListOf<String>()
        val first = Engine("first", events)
        val second = Engine("second", events)
        val a = PortraitPlaybackSlot { _ -> first.player }
        val b = PortraitPlaybackSlot { _ -> second.player }
        a.prepare(source("BVa", 1))
        b.prepare(source("BVb", 2))
        a.activate("BVa")
        a.pause()
        b.activate("BVb")
        b.pause()
        a.activate("BVa")
        assertEquals(listOf("first:prepare", "second:prepare", "first:play", "first:pause",
            "second:play", "second:pause", "first:play"), events)
        assertEquals(1, first.sources.size)
        assertEquals(1, second.sources.size)
        a.dispose()
        b.dispose()
        assertEquals(listOf("first:release", "second:release"), events.takeLast(2))
    }

    @Test fun sameSourceUpdatesRefresherInPlaceAndTargetMismatchReprepares() {
        val events = mutableListOf<String>()
        val engine = Engine("slot", events)
        val slot = PortraitPlaybackSlot { _ -> engine.player }
        val sdr = PlaybackVideoTarget(80, PlaybackVideoOutputMode.Standard)
        val hdr = PlaybackVideoTarget(125, PlaybackVideoOutputMode.Hdr)
        val base = source("BVa", 1, target = sdr)
        slot.prepare(base)
        slot.prepare(base.copy(autoPlay = true, speed = 1.5f), PlaybackSourceRefresher { null })
        assertEquals(1, engine.sources.size)
        assertEquals(listOf("slot:prepare", "slot:refresher", "slot:speed", "slot:play"), events)
        // Video target change (SDR -> HDR) must re-prepare so SurfaceView passthrough is attached.
        slot.prepare(base.copy(autoPlay = true, videoTarget = hdr))
        assertEquals(2, engine.sources.size)
        slot.attach()
        slot.dispose()
        assertFalse(events.contains("slot:release"))
        slot.detach(transfer = false)
        assertEquals("slot:release", events.last())
    }

    @Test fun sameBvidRepreparePreservesFrameWhileDifferentBvidClearsIt() {
        val events = mutableListOf<String>()
        val engine = Engine("slot", events)
        val slot = PortraitPlaybackSlot { _ -> engine.player }
        slot.prepare(source("BVa", 1))
        engine.listener!!.onRenderedFirstFrame()
        assertEquals("BVa:1", slot.frame)
        slot.prepare(PlaybackSource(videoUrl = "https://example.test/BVa-hd", userAgent = "test-agent",
            autoPlay = true, mediaKey = "BVa:1"))
        assertEquals("BVa:1", slot.frame)
        slot.prepare(source("BVb", 2))
        assertNull(slot.frame)
    }

    @Test fun evictionDetachesListenerAndTransferDetachesFromPoolWithoutRelease() {
        val events = mutableListOf<String>()
        val first = Engine("p1", events)
        val second = Engine("p2", events)
        var evicted: (() -> Unit)? = null
        var transferred: VideoPlaybackPlatform? = null
        var acquiredCount = 0
        val slot = PortraitPlaybackSlot(
            onTransfer = { transferred = it },
        ) { onEvict ->
            evicted = onEvict
            if (++acquiredCount == 1) first.player else second.player
        }
        slot.prepare(source("BVa", 1))
        first.listener!!.onRenderedFirstFrame()
        assertEquals("BVa:1", slot.frame)
        // Pool evicts p1: listener must be detached and frame cleared.
        evicted!!.invoke()
        assertNull(first.listener)
        assertNull(slot.frame)
        // Re-preparing acquires p2 cleanly; transferring detaches without calling release.
        slot.prepare(source("BVa", 1))
        assertNotNull(second.listener)
        slot.attach()
        slot.detach(transfer = true)
        assertSame(second.player, transferred)
        assertNull(second.listener)
        slot.dispose()
        assertFalse(events.contains("p2:release"))
    }
}

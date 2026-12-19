package com.bytedance.danmaku.render.engine

import com.bytedance.danmaku.render.engine.render.RenderClock
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class RenderFrameCadenceTest {
    @Test
    fun `native refresh cadence has no skipped vsyncs on 60 90 120 and 144Hz`() {
        listOf(60, 90, 120, 144).forEach { hz ->
            val cadence = RenderFrameCadence()
            assertEquals(0, cadence.maxFrameRate)
            var rendered = 0
            repeat(hz * 10) { tick ->
                val time = tick * 1_000_000_000L / hz
                if (cadence.shouldRender(time)) {
                    cadence.onFrame(time)
                    rendered++
                }
            }
            assertEquals(hz * 10, rendered, "display=$hz Hz")
        }
    }

    @Test
    fun `duplicate callbacks are suppressed and resume has no frame debt`() {
        val cadence = RenderFrameCadence()
        cadence.onFrame(1_000_000_000L)
        assertFalse(cadence.shouldRender(1_000_000_000L))
        assertTrue(cadence.shouldRender(1_008_333_333L))
        cadence.onFrame(9_000_000_000L)
        assertFalse(cadence.shouldRender(9_000_000_000L))
        cadence.reset()
        assertTrue(cadence.shouldRender(9_000_000_000L))
    }

    /** 120/60/240/180 都是 60 的整数倍：限 60 时必须整 2/1/4/3 个 vsync 一次，帧率恰好 60。 */
    @Test
    fun `sixty fps cap is exact on panels that are a multiple of sixty`() {
        assertEquals(600, simulate(hz = 60, fps = 60, seconds = 10), "60Hz")
        assertEquals(600, simulate(hz = 120, fps = 60, seconds = 10), "120Hz")
        assertEquals(600, simulate(hz = 180, fps = 60, seconds = 10), "180Hz")
        assertEquals(600, simulate(hz = 240, fps = 60, seconds = 10), "240Hz")
    }

    @Test
    fun `sixty fps cap never exceeds target on other panels`() {
        val at90 = simulate(hz = 90, fps = 60, seconds = 10)
        val at144 = simulate(hz = 144, fps = 60, seconds = 10)
        assertEquals(450, at90, "90Hz 应为 2 个 vsync 一次 = 45 帧")
        assertEquals(480, at144, "144Hz 应为 3 个 vsync 一次 = 48 帧")
        assertTrue(at90 <= 600 && at144 <= 600)
    }

    @Test
    fun `jittered vsync timestamps keep the 120Hz sixty cadence`() {
        val cadence = RenderFrameCadence()
        cadence.setMaxFrameRate(60)
        var rendered = 0
        repeat(120 * 10) { tick ->
            val drift = ((tick % 2) * 2 - 1) * 60_000L
            val time = tick * 1_000_000_000L / 120 + drift
            if (cadence.shouldRender(time)) {
                cadence.onFrame(time)
                rendered++
            }
        }
        assertEquals(600, rendered)
    }

    @Test
    fun `enabling the cap mid playback does not let a frame through early`() {
        val cadence = RenderFrameCadence()
        cadence.onFrame(1_000_000_000L)
        cadence.setMaxFrameRate(60)
        assertEquals(60, cadence.maxFrameRate)
        assertFalse(cadence.shouldRender(1_008_333_333L))
        assertTrue(cadence.shouldRender(1_016_666_666L))
    }

    @Test
    fun `disabling the cap restores native 120Hz adaptive cadence`() {
        val cadence = RenderFrameCadence()
        cadence.setMaxFrameRate(60)
        cadence.onFrame(1_000_000_000L)
        cadence.setMaxFrameRate(0)
        assertEquals(0, cadence.maxFrameRate)
        assertTrue(cadence.shouldRender(1_008_333_333L))
    }

    @Test
    fun `ltpo dynamic vsync transitions between 24Hz 60Hz and 120Hz stay seamless`() {
        val cadence = RenderFrameCadence()
        cadence.setMaxFrameRate(0)
        var timeNs = 0L
        var rendered = 0
        listOf(24 to 24, 120 to 120, 60 to 60, 24 to 24).forEach { (hz, ticks) ->
            val stepNs = 1_000_000_000L / hz
            repeat(ticks) {
                timeNs += stepNs
                assertTrue(cadence.shouldRender(timeNs))
                cadence.onFrame(timeNs)
                rendered++
            }
        }
        assertEquals(24 + 120 + 60 + 24, rendered)
    }

    @Test
    fun `nanosecond render clock preserves sub millisecond 120Hz frame intervals`() {
        val clock = RenderClock()
        val vsyncStepNs = 8_333_333L
        clock.resumeNs(1_000_000_000L)
        repeat(120) { index ->
            val prevNs = clock.timeNs
            clock.advanceNs(1_000_000_000L + (index + 1) * vsyncStepNs)
            val deltaMs = (clock.timeNs - prevNs) / 1_000_000f
            assertTrue(abs(deltaMs - 8.333333f) < 0.001f, "deltaMs=$deltaMs")
        }
        assertEquals(999L, clock.timeMs)
    }

    private fun simulate(hz: Int, fps: Int, seconds: Int): Int {
        val cadence = RenderFrameCadence()
        cadence.setMaxFrameRate(fps)
        var rendered = 0
        repeat(hz * seconds) { tick ->
            val time = tick * 1_000_000_000L / hz
            if (cadence.shouldRender(time)) {
                cadence.onFrame(time)
                rendered++
            }
        }
        return rendered
    }
}

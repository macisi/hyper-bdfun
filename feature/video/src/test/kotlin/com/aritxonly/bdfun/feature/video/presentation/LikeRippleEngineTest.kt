package com.aritxonly.bdfun.feature.video.presentation

import com.aritxonly.bdfun.ui.LikeRippleEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LikeRippleEngineTest {

    @Test fun holdingAndBurstManageCrestLifecycleAndCapAtEight() {
        val engine = LikeRippleEngine()
        assertFalse(engine.hasActiveCrests)

        val t0 = 1_000_000_000L
        engine.startHolding(t0, widthPx = 500)
        assertTrue(engine.hasActiveCrests)
        assertEquals(1, engine.activeCrestCount)

        repeat(6) { index ->
            engine.spawnHoldingCrest(t0 + (index + 1) * 100_000_000L, widthPx = 500)
        }
        assertEquals(7, engine.activeCrestCount)

        engine.burst(t0 + 700_000_000L, widthPx = 500)
        assertEquals(8, engine.activeCrestCount)

        // 所有波峰过期后自动清空，避免帧循环空转。
        engine.pruneExpired(t0 + 5_000_000_000L)
        assertFalse(engine.hasActiveCrests)
        assertEquals(0, engine.activeCrestCount)
    }

    @Test fun releaseClearsActiveCrests() {
        val engine = LikeRippleEngine()
        engine.burst(nowNs = 100L, widthPx = 400)
        assertTrue(engine.hasActiveCrests)

        engine.release()
        assertFalse(engine.hasActiveCrests)
        assertEquals(0, engine.activeCrestCount)
    }
}

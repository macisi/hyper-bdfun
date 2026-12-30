package com.aritxonly.bdfun.core.testing

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TestClockAndExecutorTest {
    @Test fun fakeClockTracksSetAndAdvance() {
        val clock = FakeClock(1_000L)
        assertEquals(1_000L, clock())
        clock.advanceBy(250L)
        assertEquals(1_250L, clock())
        clock.set(9_000L)
        assertEquals(9_000L, clock())
    }

    @Test fun manualExecutorRunsFifoAndSupportsDrainAndClear() {
        val executor = ManualExecutor()
        val order = mutableListOf<Int>()
        executor.execute { order += 1 }
        executor.execute { order += 2 }
        executor.execute { order += 3 }
        assertEquals(3, executor.pendingCount)

        assertTrue(executor.runNext())
        assertEquals(listOf(1), order)
        assertEquals(2, executor.drain())
        assertEquals(listOf(1, 2, 3), order)
        assertFalse(executor.runNext())

        executor.execute { order += 4 }
        executor.clear()
        assertEquals(0, executor.pendingCount)
        assertEquals(0, executor.drain())
    }
}

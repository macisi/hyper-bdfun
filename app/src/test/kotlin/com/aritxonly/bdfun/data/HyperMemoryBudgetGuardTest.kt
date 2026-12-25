package com.aritxonly.bdfun.data

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], manifest = Config.NONE)
class HyperMemoryBudgetGuardTest {
    @Test
    fun triggersWhenOverBudgetAndRespectsCooldown() {
        assertTrue(
            shouldTriggerBudgetTrim(
                usageBytes = 512_000_000L,
                budgetBytes = 500_000_000L,
                nowMs = 20_000L,
                lastTrimAtMs = -1L,
            ),
        )
        assertTrue(
            shouldTriggerBudgetTrim(
                usageBytes = 256_000_000L,
                budgetBytes = 0L,
                nowMs = 30_000L,
                lastTrimAtMs = -1L,
            ),
        )
        assertFalse(
            shouldTriggerBudgetTrim(
                usageBytes = 0L,
                budgetBytes = 500_000_000L,
                nowMs = 20_000L,
                lastTrimAtMs = -1L,
            ),
        )
        assertFalse(
            shouldTriggerBudgetTrim(
                usageBytes = 400_000_000L,
                budgetBytes = 500_000_000L,
                nowMs = 20_000L,
                lastTrimAtMs = -1L,
            ),
        )
        assertFalse(
            shouldTriggerBudgetTrim(
                usageBytes = 550_000_000L,
                budgetBytes = 500_000_000L,
                nowMs = 25_000L,
                lastTrimAtMs = 20_000L,
                cooldownMs = 10_000L,
            ),
        )
        assertTrue(
            shouldTriggerBudgetTrim(
                usageBytes = 550_000_000L,
                budgetBytes = 500_000_000L,
                nowMs = 30_000L,
                lastTrimAtMs = 20_000L,
                cooldownMs = 10_000L,
            ),
        )
    }

    @Test
    fun registerGuardIsSafeNoOpBelowApi37_2() {
        val context = RuntimeEnvironment.getApplication()
        registerProcessMemoryBudgetGuard(context) {}
    }
}

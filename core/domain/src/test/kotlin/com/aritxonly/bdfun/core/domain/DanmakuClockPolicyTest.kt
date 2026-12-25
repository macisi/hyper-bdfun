package com.aritxonly.bdfun.core.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class DanmakuClockPolicyTest {
    @Test fun initialBaselineReturnsNone() {
        assertEquals(
            DanmakuClockAction.None,
            resolveDanmakuClockAction(
                previousObservedMs = Long.MIN_VALUE,
                currentMs = 12_000L,
                playing = true,
                elapsedSinceSyncMs = 500L,
            ),
        )
    }

    @Test fun seekAcrossBufferingAndPauseTriggersSeekImmediately() {
        assertEquals(
            DanmakuClockAction.Seek,
            resolveDanmakuClockAction(
                previousObservedMs = 10_000L,
                currentMs = 10_800L,
                playing = false,
                elapsedSinceSyncMs = 0L,
            ),
        )
        assertEquals(
            DanmakuClockAction.Seek,
            resolveDanmakuClockAction(
                previousObservedMs = 45_000L,
                currentMs = 12_000L,
                playing = true,
                elapsedSinceSyncMs = 16L,
            ),
        )
    }

    @Test fun normalHighSpeedFrameStepSyncsWithoutSeeking() {
        assertEquals(
            DanmakuClockAction.None,
            resolveDanmakuClockAction(
                previousObservedMs = 10_000L,
                currentMs = 10_066L,
                playing = true,
                elapsedSinceSyncMs = 16L,
            ),
        )
        assertEquals(
            DanmakuClockAction.Sync,
            resolveDanmakuClockAction(
                previousObservedMs = 10_000L,
                currentMs = 10_066L,
                playing = true,
                elapsedSinceSyncMs = 200L,
            ),
        )
    }

    @Test fun pausedSteadyStateDoesNothing() {
        assertEquals(
            DanmakuClockAction.None,
            resolveDanmakuClockAction(
                previousObservedMs = 10_000L,
                currentMs = 10_000L,
                playing = false,
                elapsedSinceSyncMs = 5_000L,
            ),
        )
    }
}

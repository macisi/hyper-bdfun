package com.aritxonly.bdfun.core.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class AudioQuickSeekPolicyTest {
    @Test fun singleStepForwardAndBackward() {
        assertEquals(45_000L, computeAudioQuickSeekTarget(30_000L, 120_000L, AUDIO_QUICK_SEEK_STEP_MS))
        assertEquals(15_000L, computeAudioQuickSeekTarget(30_000L, 120_000L, -AUDIO_QUICK_SEEK_STEP_MS))
    }

    @Test fun clampsAtStartAndEndBoundaries() {
        assertEquals(0L, computeAudioQuickSeekTarget(8_000L, 120_000L, -AUDIO_QUICK_SEEK_STEP_MS))
        assertEquals(120_000L, computeAudioQuickSeekTarget(112_000L, 120_000L, AUDIO_QUICK_SEEK_STEP_MS))
        assertEquals(20_000L, computeAudioQuickSeekTarget(5_000L, 0L, AUDIO_QUICK_SEEK_STEP_MS))
        assertEquals(0L, computeAudioQuickSeekTarget(5_000L, 0L, -AUDIO_QUICK_SEEK_STEP_MS))
    }

    @Test fun accumulatesRapidSameDirectionTapsBeforePlayerTickAdvances() {
        val acc = AudioQuickSeekAccumulator(mergeWindowMs = 900L)
        val first = acc.step(nowMs = 1_000L, positionMs = 60_000L, durationMs = 180_000L, deltaMs = -15_000L)
        val second = acc.step(nowMs = 1_300L, positionMs = 60_000L, durationMs = 180_000L, deltaMs = -15_000L)
        val third = acc.step(nowMs = 1_600L, positionMs = 60_000L, durationMs = 180_000L, deltaMs = -15_000L)
        assertEquals(AudioQuickSeekOutcome(45_000L, -15_000L, -1), first)
        assertEquals(AudioQuickSeekOutcome(30_000L, -30_000L, -1), second)
        assertEquals(AudioQuickSeekOutcome(15_000L, -45_000L, -1), third)
        assertEquals("后退 45 秒", formatAudioQuickSeekLabel(third.accumulatedDeltaMs))
    }

    @Test fun resetsOnDirectionReversalOrWindowExpiry() {
        val acc = AudioQuickSeekAccumulator(mergeWindowMs = 900L)
        acc.step(nowMs = 1_000L, positionMs = 60_000L, durationMs = 180_000L, deltaMs = 15_000L)
        val reversed = acc.step(nowMs = 1_200L, positionMs = 75_000L, durationMs = 180_000L, deltaMs = -15_000L)
        assertEquals(AudioQuickSeekOutcome(60_000L, -15_000L, -1), reversed)
        val expired = acc.step(nowMs = 2_500L, positionMs = 60_000L, durationMs = 180_000L, deltaMs = -15_000L)
        assertEquals(AudioQuickSeekOutcome(45_000L, -15_000L, -1), expired)
        assertEquals("前进 30 秒", formatAudioQuickSeekLabel(30_000L))
    }
}

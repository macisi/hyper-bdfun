package com.aritxonly.bdfun.core.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AudioSleepTimerPolicyTest {

    @Test
    fun fadeVolumeFollowsCosineCurveInLastFifteenSeconds() {
        assertEquals(1f, resolveSleepTimerFadeVolume(30_000L), 0.0001f)
        assertEquals(1f, resolveSleepTimerFadeVolume(SLEEP_TIMER_FADE_OUT_MS), 0.0001f)
        assertEquals(0.5f, resolveSleepTimerFadeVolume(SLEEP_TIMER_FADE_OUT_MS / 2L), 0.01f)
        assertTrue(resolveSleepTimerFadeVolume(12_000L) > resolveSleepTimerFadeVolume(4_000L))
        assertEquals(0f, resolveSleepTimerFadeVolume(0L), 0.0001f)
        assertEquals(0f, resolveSleepTimerFadeVolume(-500L), 0.0001f)
    }

    @Test
    fun stopAfterPlaybackEndedMatchesTrackAndPartSemantics() {
        val afterTrack = SleepTimerState(SleepTimerMode.AfterCurrentTrack)
        assertFalse(shouldStopAfterPlaybackEnded(afterTrack, hasNextPart = true))
        assertTrue(shouldStopAfterPlaybackEnded(afterTrack, hasNextPart = false))

        val afterPart = SleepTimerState(SleepTimerMode.AfterCurrentPart)
        assertTrue(shouldStopAfterPlaybackEnded(afterPart, hasNextPart = true))
        assertTrue(shouldStopAfterPlaybackEnded(afterPart, hasNextPart = false))

        assertFalse(shouldStopAfterPlaybackEnded(SleepTimerState(SleepTimerMode.Off), hasNextPart = false))
        assertFalse(shouldStopAfterPlaybackEnded(SleepTimerState(SleepTimerMode.Countdown, 9999L), hasNextPart = false))
    }

    @Test
    fun summaryLabelFormatsAllModesCleanly() {
        assertEquals("不开启", SleepTimerState(SleepTimerMode.Off).summaryLabel(nowMs = 1_000L))
        assertEquals("播完当前这首", SleepTimerState(SleepTimerMode.AfterCurrentTrack).summaryLabel())
        assertEquals("播完当前分 P", SleepTimerState(SleepTimerMode.AfterCurrentPart).summaryLabel())
        assertEquals("<1分钟", SleepTimerState(SleepTimerMode.Countdown, deadlineMs = 31_000L).summaryLabel(nowMs = 1_000L))
        assertEquals("2分钟", SleepTimerState(SleepTimerMode.Countdown, deadlineMs = 62_000L).summaryLabel(nowMs = 1_000L))
        assertEquals("不开启", SleepTimerState(SleepTimerMode.Countdown, deadlineMs = 1_000L).summaryLabel(nowMs = 1_000L))
    }
}

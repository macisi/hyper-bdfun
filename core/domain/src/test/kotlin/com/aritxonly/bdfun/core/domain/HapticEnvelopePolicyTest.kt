package com.aritxonly.bdfun.core.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HapticEnvelopePolicyTest {
    @Test
    fun lightTapsReturnNullWhileExpressiveCuesEndWithZeroIntensity() {
        assertNull(HapticEnvelopePolicy.envelopeFor(HapticCue.TAP_LIGHT))
        assertNull(HapticEnvelopePolicy.envelopeFor(HapticCue.TAB_SWITCH))
        assertNull(HapticEnvelopePolicy.envelopeFor(HapticCue.SEARCH_INPUT))

        val expressive = listOf(
            HapticCue.LIKE,
            HapticCue.COIN,
            HapticCue.FAVORITE,
            HapticCue.PULL_REFRESH_THRESHOLD,
            HapticCue.SEEK_BOUNDARY_TICK,
            HapticCue.TRIPLE_COMPLETE,
        )
        for (cue in expressive) {
            val env = HapticEnvelopePolicy.envelopeFor(cue)
            assertNotNull(env)
            assertEquals(0f, env!!.points.last().intensity, 0.001f)
        }
    }

    @Test
    fun tripleChargeStagesEscalatePeakIntensity() {
        val peaks = (0..3).map { stage ->
            HapticEnvelopePolicy.envelopeFor(HapticCue.TRIPLE_CHARGE_PULSE, stage)!!
                .points.maxOf { it.intensity }
        }
        assertTrue(peaks[0] < peaks[1] && peaks[1] < peaks[2] && peaks[2] < peaks[3])
    }

    @Test
    fun capabilityAdaptationRespectsMaxControlPointsAndDurationLimits() {
        val complete = HapticEnvelopePolicy.envelopeFor(HapticCue.TRIPLE_COMPLETE)!!
        val tightCaps = HapticEnvelopeCapabilities(
            maxControlPoints = 4,
            minPointDurationMs = 15L,
            maxPointDurationMs = 40L,
            maxTotalDurationMs = 90L,
        )
        val adapted = HapticEnvelopePolicy.adaptForCapabilities(complete, tightCaps)!!
        assertTrue(adapted.points.size <= 4)
        assertTrue(adapted.points.sumOf { it.durationMs } <= 90L)
        assertEquals(0f, adapted.points.last().intensity, 0.001f)

        val impossibleCaps = HapticEnvelopeCapabilities(
            maxControlPoints = 1,
            minPointDurationMs = 20L,
            maxPointDurationMs = 50L,
            maxTotalDurationMs = 100L,
        )
        assertNull(HapticEnvelopePolicy.adaptForCapabilities(complete, impossibleCaps))
    }

    @Test
    fun toAmplitudeWaveformProducesAlignedTimingsAndClampedAmplitudes() {
        val complete = HapticEnvelopePolicy.envelopeFor(HapticCue.TRIPLE_COMPLETE)!!
        val waveform = HapticEnvelopePolicy.toAmplitudeWaveform(complete)
        assertEquals(complete.points.size, waveform.timingsMs.size)
        assertEquals(complete.points.size, waveform.amplitudes.size)
        assertEquals(255, waveform.amplitudes.maxOrNull())
        assertEquals(0, waveform.amplitudes.last())
    }
}

package com.aritxonly.bdfun.core.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MiHapticHePolicyTest {
    @Test
    fun everyCueMapsToSystemPresetOrMiHapticHeJson() {
        for (cue in HapticCue.entries) {
            val preset = MiHapticHePolicy.presetKeyFor(cue)
            val heJson = MiHapticHePolicy.heJsonFor(cue)
            assertTrue("Cue $cue must map to preset or HE JSON", preset != null || heJson != null)
            assertNotNull("Cue $cue must have fallback preset", MiHapticHePolicy.fallbackPresetKeyFor(cue))
        }
    }

    @Test
    fun presetMappingKeepsLightCuesOnSystemChannel() {
        assertEquals("tap_light", MiHapticHePolicy.presetKeyFor(HapticCue.TAP_LIGHT))
        assertEquals("flick_light", MiHapticHePolicy.presetKeyFor(HapticCue.TAB_SWITCH))
        assertEquals("switch", MiHapticHePolicy.presetKeyFor(HapticCue.SWITCH_TOGGLE))
        assertEquals("gear_heavy", MiHapticHePolicy.presetKeyFor(HapticCue.SEEK_BOUNDARY_TICK))
        assertEquals("mesh_normal", MiHapticHePolicy.presetKeyFor(HapticCue.STEP_DETENT))
        assertEquals("popup_normal", MiHapticHePolicy.presetKeyFor(HapticCue.PULL_REFRESH_THRESHOLD))
        assertEquals("boundary_spatial", MiHapticHePolicy.presetKeyFor(HapticCue.BOUNDARY_LIMIT))
        assertEquals("hold", MiHapticHePolicy.presetKeyFor(HapticCue.HOLD_CONFIRM))
        assertNull(MiHapticHePolicy.heJsonFor(HapticCue.TAP_LIGHT))
        assertNotNull(MiHapticHePolicy.heJsonFor(HapticCue.SEEK_BOUNDARY_TICK))
    }

    @Test
    fun heEventsSatisfyHyperOsDynamicEffectValidationRules() {
        val heCues = listOf(
            HapticCue.LIKE to 0,
            HapticCue.COIN to 0,
            HapticCue.FAVORITE to 0,
            HapticCue.SEEK_BOUNDARY_TICK to 0,
            HapticCue.TRIPLE_CHARGE_PULSE to 0,
            HapticCue.TRIPLE_CHARGE_PULSE to 1,
            HapticCue.TRIPLE_CHARGE_PULSE to 2,
            HapticCue.TRIPLE_CHARGE_PULSE to 3,
            HapticCue.TRIPLE_COMPLETE to 0,
        )
        for ((cue, stage) in heCues) {
            val events = MiHapticHePolicy.eventsFor(cue, stage)!!
            assertTrue(events.size in 1..16)
            var prevRelTime = 0
            for (event in events) {
                assertTrue(event.relativeTimeMs in prevRelTime..50_000)
                assertTrue(event.intensity in 0..100)
                assertTrue(event.frequency in 0..100)
                prevRelTime = event.relativeTimeMs
                if (event is MiHapticEvent.Continuous) {
                    assertTrue(event.durationMs in 1..5_000)
                    // HyperOS 4 DynamicEffect.getSerializationDataHe_1_0 requires 4..16 curve points
                    assertTrue(event.curve.size in 4..16)
                    assertEquals(0, event.curve.first().timeMs)
                    assertEquals(0.0, event.curve.first().intensity, 0.0001)
                    assertEquals(event.durationMs, event.curve.last().timeMs)
                    assertEquals(0.0, event.curve.last().intensity, 0.0001)
                    var prevPtTime = 0
                    for (pt in event.curve) {
                        assertTrue(pt.timeMs in prevPtTime..event.durationMs)
                        assertTrue(pt.intensity in 0.0..1.0)
                        assertTrue(pt.frequency in -100..100)
                        prevPtTime = pt.timeMs
                    }
                }
            }
            val json = MiHapticHePolicy.heJsonFor(cue, stage)!!
            assertTrue(json.contains("\"Version\":1"))
            assertTrue(json.contains("\"Pattern\":["))
        }
    }

    @Test
    fun boundaryTickHasDoublePulseDistinctFromRegularScrubDetent() {
        val boundaryEvents = MiHapticHePolicy.eventsFor(HapticCue.SEEK_BOUNDARY_TICK)!!
        assertEquals(2, boundaryEvents.size)
        assertTrue(boundaryEvents.all { it is MiHapticEvent.Transient })
        assertTrue(boundaryEvents[1].relativeTimeMs > boundaryEvents[0].relativeTimeMs)
        assertNull(MiHapticHePolicy.eventsFor(HapticCue.STEP_DETENT))

        val boundarySteps = HapticWaveformPolicy.stepsFor(HapticCue.SEEK_BOUNDARY_TICK)
        val detentSteps = HapticWaveformPolicy.stepsFor(HapticCue.STEP_DETENT)
        assertEquals(2, boundarySteps.size)
        assertEquals(1, detentSteps.size)
        assertTrue(boundarySteps.maxOf { it.scale } > detentSteps.maxOf { it.scale })

        val boundaryFallback = HapticWaveformPolicy.fallbackOneShotFor(HapticCue.SEEK_BOUNDARY_TICK)
        val detentFallback = HapticWaveformPolicy.fallbackOneShotFor(HapticCue.STEP_DETENT)
        assertTrue(boundaryFallback.durationMs > detentFallback.durationMs)
        assertTrue(boundaryFallback.amplitude > detentFallback.amplitude)
    }

    @Test
    fun tripleChargeHeIntensitiesEscalateAcrossAllFourStages() {
        val peaks = (0..3).map { stage ->
            MiHapticHePolicy.eventsFor(HapticCue.TRIPLE_CHARGE_PULSE, stage)!!.maxOf { it.intensity }
        }
        assertTrue(peaks[0] < peaks[1] && peaks[1] < peaks[2] && peaks[2] < peaks[3])
    }

    @Test
    fun ratioBoundaryTrackerFiresOncePerEdgeEntryAndResetsOnLeave() {
        val tracker = RatioBoundaryTracker()
        tracker.reset(0.5f)
        assertFalse(tracker.onValue(0.8f))
        // 首次触顶 -> 触发一次
        assertTrue(tracker.onValue(1.0f))
        // 持续停在顶部 -> 不重复触发
        assertFalse(tracker.onValue(1.0f))
        assertFalse(tracker.onValue(0.998f))
        // 离开顶部后再次触顶 -> 再次触发
        assertFalse(tracker.onValue(0.90f))
        assertTrue(tracker.onValue(1.0f))
        // 触底 -> 触发一次，保持底部不重复
        assertFalse(tracker.onValue(0.20f))
        assertTrue(tracker.onValue(0.0f))
        assertFalse(tracker.onValue(0.0f))
        // 起点就在底部 -> 初始不误触发
        tracker.reset(0.0f)
        assertFalse(tracker.onValue(0.0f))
    }
}

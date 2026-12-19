package com.aritxonly.bdfun.core.domain

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HyperAudioPolicyTest {

    @Test
    fun resolveBackgroundAudioOffloadCoversAllTruthCombinations() {
        val bools = listOf(false, true)
        val speeds = listOf(0.5f, 0.98f, 0.995f, 1.0f, 1.005f, 1.02f, 3.0f, Float.NaN, Float.POSITIVE_INFINITY)

        for (audioOnlyBackground in bools) {
            for (loudnessEq in bools) {
                for (speed in speeds) {
                    val expected = audioOnlyBackground &&
                        !loudnessEq &&
                        speed.isFinite() &&
                        kotlin.math.abs(speed - 1.0f) <= 0.01f
                    val actual = resolveBackgroundAudioOffload(
                        audioOnlyBackground = audioOnlyBackground,
                        speed = speed,
                        loudnessEq = loudnessEq,
                    )
                    if (expected) {
                        assertTrue("Expected true for bg=$audioOnlyBackground eq=$loudnessEq speed=$speed", actual)
                    } else {
                        assertFalse("Expected false for bg=$audioOnlyBackground eq=$loudnessEq speed=$speed", actual)
                    }
                }
            }
        }
    }

    @Test
    fun resolveSpatialAudioPreferredCoversAllTruthCombinations() {
        val bools = listOf(false, true)
        val channelCounts = listOf(0, 1, 2, 4, 5, 6, 8)

        for (available in bools) {
            for (enabled in bools) {
                for (channelCount in channelCounts) {
                    for (explicitSpatialTrack in bools) {
                        val expected = available && enabled && (channelCount >= 6 || explicitSpatialTrack)
                        val actual = resolveSpatialAudioPreferred(
                            available = available,
                            enabled = enabled,
                            channelCount = channelCount,
                            explicitSpatialTrack = explicitSpatialTrack,
                        )
                        if (expected) {
                            assertTrue(
                                "Expected true for avail=$available en=$enabled ch=$channelCount spatial=$explicitSpatialTrack",
                                actual,
                            )
                        } else {
                            assertFalse(
                                "Expected false for avail=$available en=$enabled ch=$channelCount spatial=$explicitSpatialTrack",
                                actual,
                            )
                        }
                    }
                }
            }
        }
    }

    @Test
    fun resolveSpatialAudioPreferredDefaultThreeArgSignatureWorks() {
        assertFalse(resolveSpatialAudioPreferred(available = true, enabled = true, channelCount = 2))
        assertTrue(resolveSpatialAudioPreferred(available = true, enabled = true, channelCount = 6))
        assertFalse(resolveSpatialAudioPreferred(available = false, enabled = true, channelCount = 6))
        assertFalse(resolveSpatialAudioPreferred(available = true, enabled = false, channelCount = 8))
    }
}

package com.aritxonly.bdfun.core.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class AdaptiveVideoQualityPolicyTest {
    private val tracks = listOf(
        AdaptiveVideoTrack(64, 1280, 720, 1_200_000),
        AdaptiveVideoTrack(80, 1920, 1080, 3_000_000),
        AdaptiveVideoTrack(116, 1920, 1080, 4_000_000),
        AdaptiveVideoTrack(120, 3840, 2160, 8_000_000),
    )
    private val input = AdaptiveVideoQualityInput(
        tracks, currentId = 64, viewport = AdaptiveVideoViewport(3840, 2160),
        network = AdaptiveVideoNetwork(cellular = false, metered = false),
        recentMediaRatesBps = listOf(15_000_000, 14_000_000), audioBitrateBps = 200_000,
        speed = 1f, reserveMs = 12_000, rebufferCount = 0, nowMs = 15_000,
    )

    @Test fun upgradesRequireReserveFreshSamplesAndCooldown() {
        val policy = AdaptiveVideoQualityPolicy(startedAtMs = 0)
        assertEquals(64, policy.select(input.copy(nowMs = 14_999)))
        assertEquals(64, policy.select(input.copy(recentMediaRatesBps = listOf(15_000_000))))
        assertEquals(64, policy.select(input.copy(reserveMs = 9_999)))
        assertEquals(80, policy.select(input))
        assertEquals(80, policy.select(input.copy(currentId = 80, nowMs = 29_999)))
        assertEquals(116, policy.select(input.copy(currentId = 80, nowMs = 30_000)))
    }

    @Test fun viewportAndCellularLimitOnlyChooseEligibleTracks() {
        val policy = AdaptiveVideoQualityPolicy(startedAtMs = 0)
        assertEquals(80, policy.select(input.copy(viewport = AdaptiveVideoViewport(1770, 1000))))
        assertEquals(64, policy.select(input.copy(currentId = 120, viewport = AdaptiveVideoViewport(1200, 710))))
        assertEquals(116, policy.select(input.copy(currentId = 120, network = AdaptiveVideoNetwork(true, true))))
    }

    @Test fun meteredBudgetIncludesAudioAndPlaybackSpeed() {
        val policy = AdaptiveVideoQualityPolicy(startedAtMs = 0)
        val speeds = input.copy(
            recentMediaRatesBps = listOf(10_000_000, 10_000_000), audioBitrateBps = 1_000_000, speed = 1.5f,
        )
        assertEquals(64, policy.select(speeds.copy(network = AdaptiveVideoNetwork(false, true))))
        assertEquals(80, policy.select(speeds))
    }

    @Test fun downshiftsAtLowReserveAndHandlesOneStepPerRebuffer() {
        val policy = AdaptiveVideoQualityPolicy(startedAtMs = 0)
        assertEquals(64, policy.select(input.copy(currentId = 120, reserveMs = 3_999,
            recentMediaRatesBps = listOf(2_000_000))))
        val rebuffer = input.copy(currentId = 120, rebufferCount = 1, recentMediaRatesBps = emptyList())
        assertEquals(116, policy.select(rebuffer))
        assertEquals(116, policy.select(rebuffer.copy(currentId = 116)))
    }
}

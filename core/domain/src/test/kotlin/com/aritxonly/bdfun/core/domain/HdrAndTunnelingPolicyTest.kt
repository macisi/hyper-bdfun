package com.aritxonly.bdfun.core.domain

import org.junit.Assert.*
import org.junit.Test

class HdrAndTunnelingPolicyTest {
    @Test fun standardVideoDisablesHdrColorModeAndResetsHeadroom() {
        val sdr = decideHdrWindow(isHdr = false, isDolbyVision = false, fullscreen = true, interacting = false)
        assertFalse(sdr.hdrColorMode)
        assertEquals(HDR_HEADROOM_SYSTEM_DEFAULT, sdr.desiredHdrHeadroom, 0f)
        assertEquals(1f, sdr.danmakuAlphaScale, 0f)
    }

    @Test fun hdrAndDolbyVisionControlHeadroomByViewportAndInteraction() {
        val inlineHdr = decideHdrWindow(isHdr = true, fullscreen = false, interacting = false)
        assertTrue(inlineHdr.hdrColorMode)
        assertEquals(INLINE_HDR_HEADROOM, inlineHdr.desiredHdrHeadroom, 0.001f)
        assertEquals(HDR_DANMAKU_ALPHA_SCALE, inlineHdr.danmakuAlphaScale, 0.001f)

        val fsControls = decideHdrWindow(isHdr = true, fullscreen = true, interacting = true)
        assertEquals(INTERACTING_HDR_HEADROOM, fsControls.desiredHdrHeadroom, 0.001f)

        val fsIdleHdr = decideHdrWindow(isHdr = true, fullscreen = true, interacting = false)
        assertEquals(FULLSCREEN_HDR_HEADROOM, fsIdleHdr.desiredHdrHeadroom, 0.001f)

        val fsIdleDv = decideHdrWindow(isHdr = true, isDolbyVision = true, fullscreen = true, interacting = false)
        assertEquals(FULLSCREEN_DOLBY_VISION_HEADROOM, fsIdleDv.desiredHdrHeadroom, 0.001f)
        assertEquals(DOLBY_VISION_DANMAKU_ALPHA_SCALE, fsIdleDv.danmakuAlphaScale, 0.001f)

        val panelCapped = decideHdrWindow(isHdr = true, fullscreen = true, interacting = false, panelMaxHdrSdrRatio = 2.0f)
        assertEquals(2.0f, panelCapped.desiredHdrHeadroom, 0.001f)
    }

    @Test fun headroomSanitizerNeverEmitsIllegalZeroToOneValues() {
        assertEquals(0f, sanitizeDesiredHdrHeadroom(0f), 0f)
        assertEquals(0f, sanitizeDesiredHdrHeadroom(-2f), 0f)
        assertEquals(0f, sanitizeDesiredHdrHeadroom(Float.NaN), 0f)
        assertEquals(1.0f, sanitizeDesiredHdrHeadroom(0.4f), 0f)
        assertEquals(10_000f, sanitizeDesiredHdrHeadroom(99_999f), 0f)

        for (step in 0..10) {
            val v = interpolateHdrHeadroom(INLINE_HDR_HEADROOM, FULLSCREEN_DOLBY_VISION_HEADROOM, step / 10f)
            assertTrue("headroom=$v must be in [1.0, 10000.0]", v in 1.0f..10_000.0f)
        }
    }

    @Test fun tunneledPlaybackRespectsSettingSpeedLoudnessAndFallbackGuards() {
        assertTrue(resolveTunneledPlaybackEnabled(settingEnabled = true, loudnessEq = false, speed = 1.0f))
        assertFalse(resolveTunneledPlaybackEnabled(settingEnabled = false, loudnessEq = false, speed = 1.0f))
        assertFalse(resolveTunneledPlaybackEnabled(settingEnabled = true, loudnessEq = true, speed = 1.0f))
        assertFalse(resolveTunneledPlaybackEnabled(settingEnabled = true, loudnessEq = false, speed = 2.0f))
        assertFalse(resolveTunneledPlaybackEnabled(settingEnabled = true, loudnessEq = false, speed = 1.0f, videoEnabled = false))
        assertFalse(resolveTunneledPlaybackEnabled(settingEnabled = true, loudnessEq = false, speed = 1.0f, fallbackTriggered = true))
    }
}

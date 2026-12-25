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

    @Test fun hdrAndDolbyVisionAlwaysKeepSystemDefaultHeadroomWithoutSdrClamping() {
        val inlineHdr = decideHdrWindow(isHdr = true, fullscreen = false, interacting = false)
        assertTrue(inlineHdr.hdrColorMode)
        assertEquals(HDR_HEADROOM_SYSTEM_DEFAULT, inlineHdr.desiredHdrHeadroom, 0f)
        assertEquals(HDR_DANMAKU_ALPHA_SCALE, inlineHdr.danmakuAlphaScale, 0.001f)

        val inlineDv = decideHdrWindow(isHdr = false, isDolbyVision = true, fullscreen = false, interacting = false)
        assertTrue(inlineDv.hdrColorMode)
        assertEquals(HDR_HEADROOM_SYSTEM_DEFAULT, inlineDv.desiredHdrHeadroom, 0f)
        assertEquals(DOLBY_VISION_DANMAKU_ALPHA_SCALE, inlineDv.danmakuAlphaScale, 0.001f)

        val fsControls = decideHdrWindow(isHdr = true, fullscreen = true, interacting = true)
        assertTrue(fsControls.hdrColorMode)
        assertEquals(HDR_HEADROOM_SYSTEM_DEFAULT, fsControls.desiredHdrHeadroom, 0f)

        val fsIdleHdr = decideHdrWindow(isHdr = true, fullscreen = true, interacting = false)
        assertTrue(fsIdleHdr.hdrColorMode)
        assertEquals(HDR_HEADROOM_SYSTEM_DEFAULT, fsIdleHdr.desiredHdrHeadroom, 0f)

        val fsIdleDv = decideHdrWindow(isHdr = true, isDolbyVision = true, fullscreen = true, interacting = false)
        assertTrue(fsIdleDv.hdrColorMode)
        assertEquals(HDR_HEADROOM_SYSTEM_DEFAULT, fsIdleDv.desiredHdrHeadroom, 0f)
        assertEquals(DOLBY_VISION_DANMAKU_ALPHA_SCALE, fsIdleDv.danmakuAlphaScale, 0.001f)

        // 即使设备 DisplayManager 上报 highestHdrSdrRatio == 1.0f（缺省 HDR 亮度曲线机型），
        // 也绝不能把 desiredHdrHeadroom 压回 1.0f 锁死成 SDR。
        val sdrFloorPanelDv = decideHdrWindow(
            isHdr = false,
            isDolbyVision = true,
            fullscreen = true,
            interacting = false,
            panelMaxHdrSdrRatio = 1.0f,
        )
        assertTrue(sdrFloorPanelDv.hdrColorMode)
        assertEquals(HDR_HEADROOM_SYSTEM_DEFAULT, sdrFloorPanelDv.desiredHdrHeadroom, 0f)

        val lowRatioPanelHdr = decideHdrWindow(
            isHdr = true,
            fullscreen = false,
            interacting = true,
            panelMaxHdrSdrRatio = 2.0f,
        )
        assertTrue(lowRatioPanelHdr.hdrColorMode)
        assertEquals(HDR_HEADROOM_SYSTEM_DEFAULT, lowRatioPanelHdr.desiredHdrHeadroom, 0f)
    }

    @Test fun headroomSanitizerNeverEmitsIllegalZeroToOneValues() {
        assertEquals(0f, sanitizeDesiredHdrHeadroom(0f), 0f)
        assertEquals(0f, sanitizeDesiredHdrHeadroom(-2f), 0f)
        assertEquals(0f, sanitizeDesiredHdrHeadroom(Float.NaN), 0f)
        assertEquals(1.0f, sanitizeDesiredHdrHeadroom(0.4f), 0f)
        assertEquals(10_000f, sanitizeDesiredHdrHeadroom(99_999f), 0f)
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

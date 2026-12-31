package com.aritxonly.bdfun.core.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VideoPipPolicyTest {
    @Test
    fun fallsBackTo16By9OnMissingOrInvalidDimensions() {
        assertEquals(PipAspectRatio(16, 9), resolveVideoPipAspectRatio(0, 1080))
        assertEquals(PipAspectRatio(16, 9), resolveVideoPipAspectRatio(1920, 0))
        assertEquals(PipAspectRatio(16, 9), resolveVideoPipAspectRatio(-100, 100))
    }

    @Test
    fun preservesCommonLandscapeAndPortraitAspectRatios() {
        assertEquals(PipAspectRatio(1920, 1080), resolveVideoPipAspectRatio(1920, 1080))
        assertEquals(PipAspectRatio(1080, 1920), resolveVideoPipAspectRatio(1080, 1920))
        assertEquals(PipAspectRatio(1440, 1080), resolveVideoPipAspectRatio(1440, 1080))
        assertEquals(PipAspectRatio(2520, 1080), resolveVideoPipAspectRatio(2520, 1080))
    }

    @Test
    fun clampsUltraWideAndUltraTallToValidAndroidPipRange() {
        val ultraWide = resolveVideoPipAspectRatio(3840, 1080)
        val wideRatio = ultraWide.numerator.toFloat() / ultraWide.denominator.toFloat()
        assertTrue(wideRatio in 2.37f..2.39f)

        val ultraTall = resolveVideoPipAspectRatio(900, 2600)
        val tallRatio = ultraTall.numerator.toFloat() / ultraTall.denominator.toFloat()
        assertTrue(tallRatio in 0.419f..0.43f)
    }

    @Test
    fun autoEnterPipTruthTable() {
        assertTrue(
            shouldAutoEnterVideoPip(
                backgroundPlay = true,
                backgroundPip = true,
                audioOnly = false,
                playing = true,
                ended = false,
            ),
        )
        assertFalse(shouldAutoEnterVideoPip(false, true, false, true, false))
        assertFalse(shouldAutoEnterVideoPip(true, false, false, true, false))
        assertFalse(shouldAutoEnterVideoPip(true, true, true, true, false))
        assertFalse(shouldAutoEnterVideoPip(true, true, false, false, false))
        assertFalse(shouldAutoEnterVideoPip(true, true, false, true, true))
    }

    @Test
    fun manualEnterIsSkippedWhenSystemAutoEnterDrivesTheTransition() {
        assertTrue(shouldDeferPipToSystemAutoEnter(autoEnterEnabled = true))
        assertFalse(shouldDeferPipToSystemAutoEnter(autoEnterEnabled = false))
    }

    @Test
    fun subtitleVisibilityFollowsPipSubtitlesSetting() {
        assertTrue(shouldShowSubtitlesInPlayer(pictureInPicture = false, pipSubtitlesEnabled = true))
        assertTrue(shouldShowSubtitlesInPlayer(pictureInPicture = false, pipSubtitlesEnabled = false))
        assertTrue(shouldShowSubtitlesInPlayer(pictureInPicture = true, pipSubtitlesEnabled = true))
        assertFalse(shouldShowSubtitlesInPlayer(pictureInPicture = true, pipSubtitlesEnabled = false))
    }

    @Test
    fun danmakuVisibilityFollowsPipDanmakuSetting() {
        assertTrue(shouldShowDanmakuInPlayer(pictureInPicture = false, pipDanmakuEnabled = true))
        assertTrue(shouldShowDanmakuInPlayer(pictureInPicture = false, pipDanmakuEnabled = false))
        assertTrue(shouldShowDanmakuInPlayer(pictureInPicture = true, pipDanmakuEnabled = true))
        assertFalse(shouldShowDanmakuInPlayer(pictureInPicture = true, pipDanmakuEnabled = false))
    }
}

package com.aritxonly.bdfun.core.domain

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BackgroundPlaybackPolicyTest {
    @Test fun backgroundDiscRespectsExitSettingAndControlMode() {
        assertTrue(shouldShowBackgroundDisc(showDiscAfterVideo = true, exitVideoControl = 1, playbackActive = true))
        assertFalse(shouldShowBackgroundDisc(showDiscAfterVideo = false, exitVideoControl = 1, playbackActive = true))
        assertFalse(shouldShowBackgroundDisc(showDiscAfterVideo = true, exitVideoControl = 0, playbackActive = true))
        assertFalse(shouldShowBackgroundDisc(showDiscAfterVideo = true, exitVideoControl = 1, playbackActive = false))
    }
}

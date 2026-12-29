package com.aritxonly.bdfun.core.domain

import org.junit.Assert.*
import org.junit.Test

class BackgroundPlaybackPolicyTest {
    @Test fun invisiblePageDoesNotTriggerExitPreference() {
        // Home、锁屏、画中画被遮住均只改变可见性，页面没有 finish。
        assertFalse(shouldPauseForVideoPageExit(true, false, false))
        assertTrue(shouldPauseForVideoPageExit(true, true, false))
        assertFalse(shouldPauseForVideoPageExit(false, true, false))
        assertFalse(shouldPauseForVideoPageExit(true, true, true))
    }

    @Test fun playingOrBufferingWithPlaybackIntentNeedsService() {
        assertTrue(shouldKeepPlaybackAlive(true, true, true))
    }

    @Test fun userPauseDisabledBackgroundAndMissingSessionDoNotStartService() {
        assertFalse(shouldKeepPlaybackAlive(true, true, false))
        assertFalse(shouldKeepPlaybackAlive(false, true, true))
        assertFalse(shouldKeepPlaybackAlive(true, false, true))
    }

    @Test fun backgroundDiscRespectsExitSettingAndControlMode() {
        assertTrue(shouldShowBackgroundDisc(showDiscAfterVideo = true, exitVideoControl = 1, playbackActive = true))
        assertFalse(shouldShowBackgroundDisc(showDiscAfterVideo = false, exitVideoControl = 1, playbackActive = true))
        assertFalse(shouldShowBackgroundDisc(showDiscAfterVideo = true, exitVideoControl = 0, playbackActive = true))
        assertFalse(shouldShowBackgroundDisc(showDiscAfterVideo = true, exitVideoControl = 1, playbackActive = false))
    }

    @Test fun disposeHandOffRequiresExitSettingAndRequest() {
        assertTrue(
            shouldHandOffOnPlayerPageDispose(
                finishing = true,
                changingConfiguration = false,
                continueAfterVideoExit = true,
                handOffRequested = true,
                playing = true,
            ),
        )
        assertFalse(
            shouldHandOffOnPlayerPageDispose(
                finishing = true,
                changingConfiguration = false,
                continueAfterVideoExit = false,
                handOffRequested = true,
                playing = true,
            ),
        )
        assertFalse(
            shouldHandOffOnPlayerPageDispose(
                finishing = true,
                changingConfiguration = false,
                continueAfterVideoExit = true,
                handOffRequested = false,
                playing = true,
            ),
        )
        assertFalse(
            shouldHandOffOnPlayerPageDispose(
                finishing = true,
                changingConfiguration = false,
                continueAfterVideoExit = true,
                handOffRequested = true,
                playing = true,
                unavailable = true,
            ),
        )
    }
}

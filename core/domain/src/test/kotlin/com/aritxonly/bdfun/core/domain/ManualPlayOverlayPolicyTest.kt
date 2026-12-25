package com.aritxonly.bdfun.core.domain

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ManualPlayOverlayPolicyTest {
    private val base = ManualPlayOverlayState(
        autoPlayEnabled = false,
        playing = false,
        playWhenReady = false,
        ended = false,
        buffering = false,
        overlayBlocked = false,
    )

    @Test fun showsWhenAutoPlayDisabledAndIdle() {
        assertTrue(shouldShowManualPlayOverlay(base))
    }

    @Test fun hidesWhenAutoPlayEnabled() {
        assertFalse(shouldShowManualPlayOverlay(base.copy(autoPlayEnabled = true)))
    }

    @Test fun hidesWhenPlayingBufferingEndedOrBlocked() {
        assertFalse(shouldShowManualPlayOverlay(base.copy(playing = true)))
        assertFalse(shouldShowManualPlayOverlay(base.copy(playWhenReady = true)))
        assertFalse(shouldShowManualPlayOverlay(base.copy(ended = true)))
        assertFalse(shouldShowManualPlayOverlay(base.copy(buffering = true)))
        assertFalse(shouldShowManualPlayOverlay(base.copy(overlayBlocked = true)))
    }
}

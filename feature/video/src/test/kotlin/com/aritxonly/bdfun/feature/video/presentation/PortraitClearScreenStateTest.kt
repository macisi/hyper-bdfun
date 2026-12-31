package com.aritxonly.bdfun.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PortraitClearScreenStateTest {
    @Test
    fun clearScreenHidesChromeAndRestoresIt() {
        val state = PortraitClearScreenState()
        assertTrue(state.chromeVisible)
        assertFalse(state.active)

        state.toggle()

        assertTrue(state.active)
        assertFalse(state.chromeVisible)
        state.toggle()
        assertTrue(state.chromeVisible)
    }

    @Test
    fun surfaceTapExitsClearScreenWithoutTogglingPlayback() {
        val state = PortraitClearScreenState()
        state.toggle()
        var playbackToggles = 0
        state.onSurfaceTap { playbackToggles++ }

        assertFalse(state.active)
        assertEquals(0, playbackToggles)

        assertTrue(state.onSurfaceTap { playbackToggles++ })
        assertFalse(state.active)
        assertEquals(1, playbackToggles)
    }

    @Test
    fun switchingVideoKeepsClearScreenAndResetsManualPause() {
        val mode = PortraitMode(bottomLift = false, search = {})
        mode.clearScreen.toggle()
        mode.manualPause = true

        mode.onVideoSwitched()

        assertTrue(mode.clearScreen.active)
        assertFalse(mode.manualPause)
    }

    @Test
    fun leavingAndReenteringPortraitStartsWithChromeVisible() {
        val mode = PortraitMode(bottomLift = false, search = {})
        mode.clearScreen.toggle()
        mode.onLeavePortrait()

        assertFalse(mode.clearScreen.active)
        assertTrue(mode.clearScreen.chromeVisible)

        val reentered = PortraitMode(bottomLift = false, search = {})
        assertFalse(reentered.clearScreen.active)
        assertTrue(reentered.clearScreen.chromeVisible)
    }
}

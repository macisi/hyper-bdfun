package com.aritxonly.bdfun.feature.localvideo.application

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalVideoUiStateHolderTest {
    @Test fun handleBackClosesPanelThenRevealsLockThenAllowsExit() {
        val holder = LocalVideoUiStateHolder()
        assertFalse(holder.handleBack())

        holder.openPanel(LocalPlayerPanel.Subtitles)
        assertTrue(holder.handleBack())
        assertEquals(LocalPlayerPanel.None, holder.state.value.panel)

        holder.toggleLock()
        assertTrue(holder.state.value.locked)
        holder.hideControls()
        assertFalse(holder.state.value.controlsVisible)
        assertTrue(holder.handleBack())
        assertTrue(holder.state.value.controlsVisible)

        holder.toggleLock()
        assertFalse(holder.handleBack())
    }

    @Test fun scrubbingAndControlsUpdateInteractionTick() {
        val holder = LocalVideoUiStateHolder()
        val initialTick = holder.state.value.interactionTick
        holder.setScrubbing(true, 12_000L)
        assertTrue(holder.state.value.scrubbing)
        assertEquals(12_000L, holder.state.value.scrubPositionMs)
        assertTrue(holder.state.value.interactionTick > initialTick)

        holder.toggleControls()
        assertFalse(holder.state.value.controlsVisible)
        holder.setHud(LocalGestureHud.Volume(70))
        assertEquals(LocalGestureHud.Volume(70), holder.state.value.hud)
    }
}

package com.aritxonly.bdfun.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CardFadeStateHolderTest {
    @Test fun normalCardStartsIdleAndKeepsTheFadeForReversal() {
        val state = CardFadeStateHolder(false)
        assertFalse(state.started)
        assertEquals(0f, state.initialAlpha, 0f)
        state.markStarted()
        assertTrue(state.started)
        assertEquals(0f, state.initialAlpha, 0f)
    }

    @Test fun returningToPendingUndoStartsFullyVisible() {
        val state = CardFadeStateHolder(true)
        assertTrue(state.started)
        assertEquals(1f, state.initialAlpha, 0f)
    }
}

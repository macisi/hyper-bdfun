package com.aritxonly.bdfun.ui

import androidx.navigationevent.NavigationEvent
import org.junit.Assert.assertEquals
import org.junit.Test

class FingerBackProgressTest {
    private fun event(edge: Int, x: Float, y: Float = 200f, progress: Float = 0.9f) =
        NavigationEvent(swipeEdge = edge, touchX = x, touchY = y, progress = progress)

    @Test fun tracksLeftAndRightEdgeDisplacementAndClamps() {
        val leftStart = event(NavigationEvent.EDGE_LEFT, 10f)
        assertEquals(0.25f, fingerBackProgress(leftStart, event(NavigationEvent.EDGE_LEFT, 110f), 400), 0.0001f)
        assertEquals(0f, fingerBackProgress(leftStart, event(NavigationEvent.EDGE_LEFT, 0f), 400), 0.0001f)
        assertEquals(1f, fingerBackProgress(leftStart, event(NavigationEvent.EDGE_LEFT, 600f), 400), 0.0001f)

        val rightStart = event(NavigationEvent.EDGE_RIGHT, 390f)
        assertEquals(0.5f, fingerBackProgress(rightStart, event(NavigationEvent.EDGE_RIGHT, 190f), 400), 0.0001f)
        assertEquals(0f, fingerBackProgress(rightStart, event(NavigationEvent.EDGE_RIGHT, 400f), 400), 0.0001f)
    }

    @Test fun fallsBackToSystemProgressWhenTouchOrWidthIsInvalid() {
        val zero = event(NavigationEvent.EDGE_LEFT, 0f, y = 0f, progress = 0.42f)
        assertEquals(0.42f, fingerBackProgress(zero, zero, 400), 0.0001f)
        val valid = event(NavigationEvent.EDGE_LEFT, 10f, y = 10f, progress = 0.33f)
        assertEquals(0.33f, fingerBackProgress(valid, event(NavigationEvent.EDGE_LEFT, 100f, y = 10f, progress = 0.33f), 0), 0.0001f)
        val nan = event(NavigationEvent.EDGE_LEFT, Float.NaN, y = 10f, progress = 0.55f)
        assertEquals(0.55f, fingerBackProgress(valid, nan, 400), 0.0001f)
        val noneStart = event(NavigationEvent.EDGE_NONE, 0f, y = 0f, progress = 0f)
        val noneMove = event(NavigationEvent.EDGE_NONE, 0f, y = 0f, progress = 0.35f)
        assertEquals(0.35f, fingerBackProgress(noneStart, noneMove, 500), 0.0001f)
    }
}

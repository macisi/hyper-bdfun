package com.aritxonly.bdfun.core.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HyperFreeformWindowPolicyTest {
    @Test fun fullScreenAndNormalWindowStayStandard() {
        assertFalse(isCompactFreeformWindow(isInMultiWindowMode = false, widthDp = 300f, heightDp = 300f))
        assertFalse(isCompactFreeformWindow(isInMultiWindowMode = true, widthDp = 393f, heightDp = 850f))
        assertEquals(
            VideoWindowDisplayMode.Standard,
            resolveVideoWindowDisplayMode(false, false, 300f, 300f),
        )
        assertEquals(
            VideoWindowDisplayMode.Standard,
            resolveVideoWindowDisplayMode(false, true, 360f, 400f),
        )
    }

    @Test fun compactFreeformDetectedByWidthOrHeightInMultiWindow() {
        assertEquals(
            VideoWindowDisplayMode.FreeformCompact,
            resolveVideoWindowDisplayMode(false, true, 340f, 320f),
        )
        assertEquals(
            VideoWindowDisplayMode.FreeformCompact,
            resolveVideoWindowDisplayMode(false, true, 280f, 480f),
        )
        assertTrue(resolveVideoWindowDisplayMode(false, true, 280f, 480f).isFreeformCanvas)
    }

    @Test fun miniFreeformDetectedForUltraSmallBounds() {
        assertEquals(
            VideoWindowDisplayMode.FreeformMini,
            resolveVideoWindowDisplayMode(false, true, 200f, 300f),
        )
        assertEquals(
            VideoWindowDisplayMode.FreeformMini,
            resolveVideoWindowDisplayMode(false, true, 360f, 210f),
        )
    }

    @Test fun pipTakesPrecedenceAndManualOverrideRestoresStandard() {
        assertEquals(
            VideoWindowDisplayMode.PictureInPicture,
            resolveVideoWindowDisplayMode(true, true, 200f, 180f),
        )
        assertEquals(
            VideoWindowDisplayMode.Standard,
            resolveVideoWindowDisplayMode(false, true, 280f, 320f, manualFullPageOverride = true),
        )
    }
}

package com.aritxonly.bdfun.core.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LetterboxOverlayPolicyTest {
    @Test fun zeroBarWhenVideoMatchesOrIsTallerThanContainer() {
        assertEquals(0f, resolveVerticalLetterboxBarDp(800f, 450f, 16f / 9f), 0.1f)
        assertEquals(0f, resolveVerticalLetterboxBarDp(600f, 800f, 9f / 16f), 0.1f)
    }

    @Test fun compact16By10FullscreenTucksSubtitlesIntoBottomLetterboxBar() {
        // 16:10 (940x587.5dp) playing 16:9 has ~29.4dp bottom black bar
        val insets = resolveLetterboxOverlayInsets(
            containerWidthDp = 940f,
            containerHeightDp = 587.5f,
            videoAspectRatio = 16f / 9f,
            fullscreen = true,
            controlsVisible = false,
            subtitleGuard = true,
        )
        assertEquals(29.375f, insets.verticalBarDp, 0.2f)
        assertTrue(insets.subtitleBottomPaddingDp in 10f..insets.verticalBarDp)
        assertTrue(insets.danmakuBottomMarginDp >= insets.verticalBarDp + 24f)
    }

    @Test fun splitPane16By9RaisesDanmakuMarginAboveDeepLetterboxBar() {
        val insets = resolveLetterboxOverlayInsets(
            containerWidthDp = 644f,
            containerHeightDp = 587.5f,
            videoAspectRatio = 16f / 9f,
            fullscreen = false,
            controlsVisible = false,
            subtitleGuard = true,
        )
        assertTrue(insets.verticalBarDp > 100f)
        assertTrue(insets.danmakuBottomMarginDp > 125f)
    }

    @Test fun visibleControlsKeepSubtitlesClearedAboveScrubber() {
        val insets = resolveLetterboxOverlayInsets(
            containerWidthDp = 940f,
            containerHeightDp = 587.5f,
            videoAspectRatio = 16f / 9f,
            fullscreen = true,
            controlsVisible = true,
            subtitleGuard = true,
        )
        assertEquals(116f, insets.subtitleBottomPaddingDp, 0.01f)
    }
}

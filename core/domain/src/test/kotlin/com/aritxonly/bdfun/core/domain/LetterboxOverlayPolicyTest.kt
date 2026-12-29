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

    @Test fun portraitInline16By9ElevatesSubtitleAboveHardcodedBottomText() {
        val hidden = resolveLetterboxOverlayInsets(
            containerWidthDp = 400f,
            containerHeightDp = 225f,
            videoAspectRatio = 16f / 9f,
            fullscreen = false,
            controlsVisible = false,
            subtitleGuard = true,
            hasChapterBar = false,
        )
        assertEquals(27f, hidden.subtitleBottomPaddingDp, 0.2f)

        val withChapter = resolveLetterboxOverlayInsets(
            containerWidthDp = 400f,
            containerHeightDp = 225f,
            videoAspectRatio = 16f / 9f,
            fullscreen = false,
            controlsVisible = false,
            subtitleGuard = true,
            hasChapterBar = true,
        )
        assertTrue(withChapter.subtitleBottomPaddingDp >= 36f)
    }

    @Test fun portraitFullscreen16By9AnchorsInsideVideoFrameNotScreenBottom() {
        val insets = resolveLetterboxOverlayInsets(
            containerWidthDp = 400f,
            containerHeightDp = 880f,
            videoAspectRatio = 16f / 9f,
            fullscreen = true,
            controlsVisible = false,
            subtitleGuard = true,
            portraitFullscreenControls = true,
        )
        assertTrue(insets.verticalBarDp > 300f)
        assertTrue(insets.subtitleBottomPaddingDp > insets.verticalBarDp + 20f)
    }

    @Test fun portraitStoryAndVerticalFullscreenClearBottomChrome() {
        val story = resolveLetterboxOverlayInsets(
            containerWidthDp = 400f,
            containerHeightDp = 880f,
            videoAspectRatio = 9f / 16f,
            fullscreen = true,
            controlsVisible = true,
            subtitleGuard = true,
            storyMode = true,
        )
        assertTrue(story.subtitleBottomPaddingDp >= 210f)

        val verticalControls = resolveLetterboxOverlayInsets(
            containerWidthDp = 400f,
            containerHeightDp = 880f,
            videoAspectRatio = 9f / 16f,
            fullscreen = true,
            controlsVisible = true,
            subtitleGuard = true,
            portraitFullscreenControls = true,
        )
        assertTrue(verticalControls.subtitleBottomPaddingDp >= 160f)
    }
}

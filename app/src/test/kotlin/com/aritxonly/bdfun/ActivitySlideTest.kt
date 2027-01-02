package com.aritxonly.bdfun

import android.content.Intent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ActivitySlideTest {

    @Test
    fun `activitySlideTransform interpolates page backdrop alpha and dim across edges`() {
        val start = activitySlideTransform(-0.5f)
        assertEquals(0f, start.page, 0.0001f)
        assertEquals(-0.25f, start.backdrop, 0.0001f)
        assertEquals(0.9f, start.alpha, 0.0001f)
        assertEquals(0.5f, start.dim, 0.0001f)

        val mid = activitySlideTransform(0.5f)
        assertEquals(0.5f, mid.page, 0.0001f)
        assertEquals(-0.125f, mid.backdrop, 0.0001f)
        assertEquals(0.95f, mid.alpha, 0.0001f)
        assertEquals(0.25f, mid.dim, 0.0001f)

        val end = activitySlideTransform(1.5f)
        assertEquals(1f, end.page, 0.0001f)
        assertEquals(0f, end.backdrop, 0.0001f)
        assertEquals(1f, end.alpha, 0.0001f)
        assertEquals(0f, end.dim, 0.0001f)
    }

    @Test
    fun `selectSlidePageIndex ignores dispatcher veil and snapshot tags`() {
        val candidates = listOf(
            SlidePageCandidate(tag = SCROLL_TO_TOP_DISPATCHER_TAG, isCompose = false),
            SlidePageCandidate(tag = SLIDE_VEIL_TAG, isCompose = false),
            SlidePageCandidate(tag = null, isCompose = true),
            SlidePageCandidate(tag = SLIDE_SNAPSHOT_TAG, isCompose = false),
        )
        assertEquals(2, selectSlidePageIndex(candidates))
    }

    @Test
    fun `selectSlidePageIndex rejects ambiguous multiple compose views`() {
        val candidates = listOf(
            SlidePageCandidate(tag = null, isCompose = true),
            SlidePageCandidate(tag = null, isCompose = true),
        )
        assertNull(selectSlidePageIndex(candidates))
    }

    @Test
    fun `selectSlidePageIndex falls back to single non compose view`() {
        val candidates = listOf(
            SlidePageCandidate(tag = SLIDE_VEIL_TAG, isCompose = false),
            SlidePageCandidate(tag = null, isCompose = false),
        )
        assertEquals(1, selectSlidePageIndex(candidates))
    }

    @Test
    fun `shouldExcludeFromSlide skips main video and portrait hosts`() {
        assertTrue(shouldExcludeFromSlide(MainActivity::class.java))
        assertTrue(shouldExcludeFromSlide(VideoActivity::class.java))
        assertTrue(shouldExcludeFromSlide(PortraitFeedActivity::class.java))
        assertFalse(shouldExcludeFromSlide(LiveRoomActivity::class.java))
        assertFalse(shouldExcludeFromSlide(LocalVideoActivity::class.java))
        assertFalse(shouldExcludeFromSlide(FeedDetailActivity::class.java))
        assertFalse(shouldExcludeFromSlide(SettingsActivity::class.java))
        assertFalse(shouldExcludeFromSlide(LibraryActivity::class.java))
    }

    @Test
    fun `hasUnsupportedSlideFlags allows uri read grant only`() {
        assertFalse(hasUnsupportedSlideFlags(0))
        assertFalse(hasUnsupportedSlideFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
        assertTrue(hasUnsupportedSlideFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        assertTrue(
            hasUnsupportedSlideFlags(
                Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_CLEAR_TOP,
            ),
        )
    }
}

package com.aritxonly.bdfun.core.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalVideoPolicyTest {
    @Test fun resolvesDisplayNameAndDecodedUriFallback() {
        assertEquals("movie.mp4", resolveLocalVideoTitle("  movie.mp4  ", "content://a/b/other.mkv"))
        assertEquals("我的 视频.mp4", resolveLocalVideoTitle(null, "file:///sdcard/%E6%88%91%E7%9A%84%20%E8%A7%86%E9%A2%91.mp4?x=1#t=2"))
        assertEquals("本地视频", resolveLocalVideoTitle("", ""))
        assertEquals("本地视频", resolveLocalVideoTitle("   ", "content://provider/"))
    }

    @Test fun resolvesSubtitleAndVideoMimeTypes() {
        assertEquals("text/vtt", resolveSubtitleMimeType("movie.VTT?token=1"))
        assertEquals("text/x-ssa", resolveSubtitleMimeType("sub.ass"))
        assertEquals("text/x-ssa", resolveSubtitleMimeType("sub.ssa"))
        assertEquals("application/ttml+xml", resolveSubtitleMimeType("sub.ttml"))
        assertEquals("application/x-subrip", resolveSubtitleMimeType("sub.srt"))
        assertEquals("video/x-matroska", resolveVideoMimeType("clip.MKV"))
        assertEquals("video/webm", resolveVideoMimeType("clip.webm"))
        assertEquals("video/quicktime", resolveVideoMimeType("clip.mov"))
        assertEquals("video/mp2t", resolveVideoMimeType("clip.m2ts"))
        assertEquals("video/mp4", resolveVideoMimeType("clip.unknown"))
    }

    @Test fun progressKeyAndRestoreClearRules() {
        assertEquals("film.mp4|1024", localVideoProgressKey(" film.mp4 ", 1024L, "content://x"))
        assertEquals("content://x", localVideoProgressKey("film.mp4", -1L, "content://x"))
        assertFalse(shouldRestoreLocalProgress(4_999L, 60_000L))
        assertTrue(shouldRestoreLocalProgress(5_000L, 60_000L))
        assertTrue(shouldRestoreLocalProgress(10_000L, 0L))
        assertFalse(shouldRestoreLocalProgress(56_000L, 60_000L))
        assertTrue(shouldClearLocalProgress(55_000L, 60_000L))
        assertFalse(shouldClearLocalProgress(54_999L, 60_000L))
        assertFalse(shouldClearLocalProgress(10_000L, 0L))
    }

    @Test fun parsesHttpRangeHeaderVariants() {
        assertEquals(0L..99L, parseHttpRangeHeader("bytes=0-99", 1000L))
        assertEquals(500L..999L, parseHttpRangeHeader("bytes=500-", 1000L))
        assertEquals(900L..999L, parseHttpRangeHeader("bytes=-100", 1000L))
        assertEquals(0L..999L, parseHttpRangeHeader("bytes=-5000", 1000L))
        assertEquals(0L..999L, parseHttpRangeHeader("bytes=0-9999", 1000L))
        assertNull(parseHttpRangeHeader("bytes=1000-1100", 1000L))
        assertNull(parseHttpRangeHeader("bytes=200-100", 1000L))
        assertNull(parseHttpRangeHeader("items=0-10", 1000L))
        assertNull(parseHttpRangeHeader(null, 1000L))
    }

    @Test fun computesAutoLandscapeAndFormats() {
        assertEquals(true, shouldAutoLandscape(1920, 1080, isTablet = false))
        assertEquals(false, shouldAutoLandscape(1080, 1920, isTablet = false))
        assertNull(shouldAutoLandscape(1920, 1080, isTablet = true))
        assertNull(shouldAutoLandscape(0, 1080, isTablet = false))
        assertEquals(0L, clampLocalSeekMs(-500L, 10_000L))
        assertEquals(10_000L, clampLocalSeekMs(12_000L, 10_000L))
        assertEquals(LocalVideoResizeMode.Fill, LocalVideoResizeMode.Fit.next())
        assertEquals("1.0x", formatLocalSpeedLabel(1.0f))
        assertEquals("0.75x", formatLocalSpeedLabel(0.75f))
        assertEquals("03:07", formatLocalDurationMs(187_000L))
        assertEquals("1:02:03", formatLocalDurationMs(3_723_000L))
        assertEquals(16 to 9, resolveLocalVideoAspectRatio(0, 0))
        assertEquals(420 to 1000, resolveLocalVideoAspectRatio(100, 1000))
        assertEquals(2380 to 1000, resolveLocalVideoAspectRatio(3000, 500))
    }
}

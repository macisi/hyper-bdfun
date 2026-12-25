package com.aritxonly.bdfun.core.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaybackUrlExpiryPolicyTest {
    @Test fun extractsPlainAndXmlEscapedDeadlines() {
        val mpd = """
            <Representation><BaseURL>https://upos.example.com/v.m4s?e=1&amp;deadline=2000&amp;gen=playurlv2</BaseURL></Representation>
            <Representation><BaseURL>https://upos.example.com/a.m4s?deadline=2500&uipk=5</BaseURL></Representation>
        """.trimIndent()
        assertEquals(listOf(2000L, 2500L), extractPlaybackUrlDeadlines(mpd))
    }

    @Test fun sixtySecondSafetyLeadTriggersBeforeExactDeadline() {
        val url = "https://upos.example.com/video.m4s?e=1&deadline=1060&order=0"
        assertFalse(isPlaybackUrlExpired(url, nowEpochSec = 999L))
        assertTrue(isPlaybackUrlExpired(url, nowEpochSec = 1000L))
        assertTrue(isPlaybackUrlExpired(url, nowEpochSec = 1061L))
    }

    @Test fun offlineFileAndDeadlineFreeUrlsNeverExpire() {
        assertFalse(isPlaybackUrlExpired("file:///data/user/0/cache/video.m4s?deadline=1", nowEpochSec = 9_999_999L))
        assertFalse(isPlaybackUrlExpired("https://upos.example.com/video.m4s?os=bcache", nowEpochSec = 9_999_999L))
        assertFalse(isPlaybackUrlExpired(null, nowEpochSec = 9_999_999L))
    }

    @Test fun expiresIfAnyTrackInDashSourceExpired() {
        assertTrue(
            isAnyPlaybackUrlExpired(
                listOf(
                    "https://upos.example.com/v.m4s?deadline=5000",
                    "https://upos.example.com/a.m4s?deadline=1030",
                ),
                nowEpochSec = 1000L,
            ),
        )
    }
}

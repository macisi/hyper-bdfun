package com.aritxonly.bdfun.core.domain

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaybackCollectionPolicyTest {
    @Test fun onlyHistoryStopsAutoContinue() {
        assertFalse(PlaybackCollectionSource.History.supportsAutoContinue())
        listOf(
            PlaybackCollectionSource.Favorites,
            PlaybackCollectionSource.WatchLater,
        ).forEach { assertTrue(it.supportsAutoContinue()) }
    }
}

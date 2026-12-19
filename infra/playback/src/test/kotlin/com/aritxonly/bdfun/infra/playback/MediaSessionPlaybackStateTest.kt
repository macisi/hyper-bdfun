package com.aritxonly.bdfun.infra.playback

import androidx.media3.common.Player
import com.aritxonly.bdfun.core.application.PlaybackFailure
import com.aritxonly.bdfun.core.application.PlaybackPhase
import com.aritxonly.bdfun.core.application.PlaybackSnapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaSessionPlaybackStateTest {
    @Test fun bufferingKeepsIntentButUserPauseWins() {
        val buffering = PlaybackSnapshot(phase = PlaybackPhase.Buffering, playWhenReady = true)
        val activeBuffering = mediaSessionPlaybackState(buffering)
        assertEquals(Player.STATE_BUFFERING, activeBuffering.playbackState)
        assertTrue(activeBuffering.playWhenReady)
        assertFalse(activeBuffering.isPlaying)

        val pausedBuffering = mediaSessionPlaybackState(buffering.copy(playWhenReady = false))
        assertEquals(Player.STATE_BUFFERING, pausedBuffering.playbackState)
        assertFalse(pausedBuffering.playWhenReady)
        assertFalse(pausedBuffering.isPlaying)
    }

    @Test fun endedErrorAndPlayingRemainDistinct() {
        val ended = mediaSessionPlaybackState(PlaybackSnapshot(phase = PlaybackPhase.Ended, playWhenReady = true))
        assertEquals(Player.STATE_ENDED, ended.playbackState)
        assertFalse(ended.isPlaying)

        val failed = mediaSessionPlaybackState(PlaybackSnapshot(error = PlaybackFailure("network", null)))
        assertEquals(Player.STATE_IDLE, failed.playbackState)
        assertEquals("network", failed.errorCode)
        assertFalse(failed.playWhenReady)

        val playing = mediaSessionPlaybackState(PlaybackSnapshot(phase = PlaybackPhase.Ready, playing = true, playWhenReady = true))
        assertEquals(Player.STATE_READY, playing.playbackState)
        assertTrue(playing.playWhenReady)
        assertTrue(playing.isPlaying)
        assertNull(playing.errorCode)
    }
}

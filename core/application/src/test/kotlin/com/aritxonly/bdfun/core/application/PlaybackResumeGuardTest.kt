package com.aritxonly.bdfun.core.application

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaybackResumeGuardTest {
    @Test fun unfinishedPausedPlaybackCanResumeAfterInterruption() {
        assertTrue(PlaybackSnapshot(phase = PlaybackPhase.Ready, playWhenReady = false, ended = false).canResumeAfterInterruption())
        assertTrue(PlaybackSnapshot(phase = PlaybackPhase.Buffering, playWhenReady = false, ended = false).canResumeAfterInterruption())
    }

    @Test fun endedOrAlreadyPlayingOrIdleCannotAutoResume() {
        assertFalse(PlaybackSnapshot(phase = PlaybackPhase.Ready, playWhenReady = false, ended = true).canResumeAfterInterruption())
        assertFalse(PlaybackSnapshot(phase = PlaybackPhase.Ready, playWhenReady = true, ended = false).canResumeAfterInterruption())
        assertFalse(PlaybackSnapshot(phase = PlaybackPhase.Ended, playWhenReady = false, ended = false).canResumeAfterInterruption())
        assertFalse(PlaybackSnapshot(phase = PlaybackPhase.Idle, playWhenReady = false, ended = false).canResumeAfterInterruption())
    }
}

package com.aritxonly.bdfun.core.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaybackLifecyclePolicyTest {
    @Test fun leavingChildVideoPagePausesAndClearsPendingResume() {
        val decision = resolveStopLifecycleDecision(
            backgroundPlay = true,
            inPip = false,
            leavingPage = true,
            fromVideoPage = true,
            continueAfterVideoExit = true,
            ended = false,
            playWhenReady = true,
        )
        assertEquals(
            StopLifecycleDecision(
                pausePlayback = true,
                recordPendingResume = false,
                clearPendingResume = true,
                enterBackgroundAudioOnly = false,
            ),
            decision,
        )
    }

    @Test fun backgroundPlayActiveClearsPendingResumeToPreventEndedRestart() {
        val decision = resolveStopLifecycleDecision(
            backgroundPlay = true,
            inPip = false,
            leavingPage = false,
            fromVideoPage = false,
            continueAfterVideoExit = false,
            ended = false,
            playWhenReady = true,
        )
        assertEquals(
            StopLifecycleDecision(
                pausePlayback = false,
                recordPendingResume = false,
                clearPendingResume = true,
                enterBackgroundAudioOnly = true,
            ),
            decision,
        )
    }

    @Test fun backgroundPlayPausedLeavesPendingResumeUntouched() {
        val decision = resolveStopLifecycleDecision(
            backgroundPlay = true,
            inPip = false,
            leavingPage = false,
            fromVideoPage = false,
            continueAfterVideoExit = false,
            ended = false,
            playWhenReady = false,
        )
        assertEquals(
            StopLifecycleDecision(
                pausePlayback = false,
                recordPendingResume = false,
                clearPendingResume = false,
                enterBackgroundAudioOnly = false,
            ),
            decision,
        )
    }

    @Test fun noBackgroundPlayPausesAndRecordsPendingResumeOnlyWhenPlaying() {
        val playing = resolveStopLifecycleDecision(
            backgroundPlay = false,
            inPip = false,
            leavingPage = false,
            fromVideoPage = false,
            continueAfterVideoExit = false,
            ended = false,
            playWhenReady = true,
        )
        assertTrue(playing.pausePlayback)
        assertTrue(playing.recordPendingResume)
        assertFalse(playing.enterBackgroundAudioOnly)

        val ended = resolveStopLifecycleDecision(
            backgroundPlay = false,
            inPip = false,
            leavingPage = false,
            fromVideoPage = false,
            continueAfterVideoExit = false,
            ended = true,
            playWhenReady = true,
        )
        assertTrue(ended.pausePlayback)
        assertFalse(ended.recordPendingResume)
    }

    @Test fun pipAndExitContinueDoNotPauseOrMutatePendingResume() {
        val pip = resolveStopLifecycleDecision(
            backgroundPlay = false,
            inPip = true,
            leavingPage = false,
            fromVideoPage = false,
            continueAfterVideoExit = false,
            ended = false,
            playWhenReady = true,
        )
        assertEquals(StopLifecycleDecision(false, false, false, false), pip)

        val exitContinue = resolveStopLifecycleDecision(
            backgroundPlay = true,
            inPip = false,
            leavingPage = true,
            fromVideoPage = false,
            continueAfterVideoExit = true,
            ended = false,
            playWhenReady = true,
        )
        assertEquals(StopLifecycleDecision(false, false, false, false), exitContinue)
    }

    @Test fun pendingResumeSkipsWhenPlaybackAlreadyEnded() {
        assertFalse(shouldExecutePendingResume(ended = true))
        assertTrue(shouldExecutePendingResume(ended = false))
    }

    @Test fun leavingRootAfterClearedFromVideoPageKeepsPlayingWhenContinueEnabled() {
        val decision = resolveStopLifecycleDecision(
            backgroundPlay = false,
            inPip = false,
            leavingPage = true,
            fromVideoPage = false,
            continueAfterVideoExit = true,
            ended = false,
            playWhenReady = true,
        )
        assertEquals(StopLifecycleDecision(false, false, false, false), decision)
    }

    @Test fun leavingPageWithContinueDisabledPausesEvenWhenBackgroundPlayEnabled() {
        val decision = resolveStopLifecycleDecision(
            backgroundPlay = true,
            inPip = false,
            leavingPage = true,
            fromVideoPage = false,
            continueAfterVideoExit = false,
            ended = false,
            playWhenReady = true,
        )
        assertTrue(decision.pausePlayback)
        assertFalse(decision.enterBackgroundAudioOnly)
    }
}

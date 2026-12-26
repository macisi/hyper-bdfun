package com.aritxonly.bdfun.ui

import com.aritxonly.bdfun.core.domain.shouldContinueOnVideoExit
import com.aritxonly.bdfun.playback.VideoExitAction
import com.aritxonly.bdfun.playback.resolveReturningToVideoPage
import com.aritxonly.bdfun.playback.resolveVideoExitAction
import org.junit.Assert.*
import org.junit.Test

class VideoExitOwnershipTest {
    @Test fun relatedVideoCannotContinueOnReturnToThePreviousVideo() {
        assertFalse(shouldContinueOnVideoExit(enabled = true, returningToVideo = true))
        assertFalse(shouldContinueOnVideoExit(enabled = false, returningToVideo = true))
        assertTrue(shouldContinueOnVideoExit(enabled = true, returningToVideo = false))
        assertFalse(shouldContinueOnVideoExit(enabled = false, returningToVideo = false))
    }

    @Test fun exitActionHandsOffOnBackgroundControlAndOnlyWhenPipIsNotEntered() {
        assertEquals(
            VideoExitAction.HandOffAndFinish,
            resolveVideoExitAction(
                continueAfterVideoExit = true,
                returningToVideo = false,
                exitVideoControl = 1,
                pipEntered = { error("PiP should not be attempted when exitVideoControl != 0") },
            ),
        )
        assertEquals(
            VideoExitAction.EnterPip,
            resolveVideoExitAction(
                continueAfterVideoExit = true,
                returningToVideo = false,
                exitVideoControl = 0,
                pipEntered = { true },
            ),
        )
        assertEquals(
            VideoExitAction.HandOffAndFinish,
            resolveVideoExitAction(
                continueAfterVideoExit = true,
                returningToVideo = false,
                exitVideoControl = 0,
                pipEntered = { false },
            ),
        )
        assertEquals(
            VideoExitAction.PauseAndFinish,
            resolveVideoExitAction(
                continueAfterVideoExit = true,
                returningToVideo = true,
                exitVideoControl = 1,
                pipEntered = { true },
            ),
        )
        assertEquals(
            VideoExitAction.PauseAndFinish,
            resolveVideoExitAction(
                continueAfterVideoExit = false,
                returningToVideo = false,
                exitVideoControl = 0,
                pipEntered = { true },
            ),
        )
    }

    @Test fun returningToRootClearsStaleFromVideoPageUnlessRootWasOpenedFromVideo() {
        assertFalse(resolveReturnedFromVideoPageExtra(snapshotBackStackSize = 1, hasTransitionParent = false, rootFromVideoPage = false))
        assertTrue(resolveReturnedFromVideoPageExtra(snapshotBackStackSize = 1, hasTransitionParent = false, rootFromVideoPage = true))
        assertTrue(resolveReturnedFromVideoPageExtra(snapshotBackStackSize = 2, hasTransitionParent = false, rootFromVideoPage = false))
        assertTrue(resolveReturnedFromVideoPageExtra(snapshotBackStackSize = 1, hasTransitionParent = true, rootFromVideoPage = false))

        assertFalse(resolveReturningToVideoPage(hasTransitionParent = false, backStackSize = 1, intentFromVideoPage = false))
        assertTrue(resolveReturningToVideoPage(hasTransitionParent = true, backStackSize = 1, intentFromVideoPage = false))
        assertTrue(resolveReturningToVideoPage(hasTransitionParent = false, backStackSize = 2, intentFromVideoPage = false))
        assertTrue(resolveReturningToVideoPage(hasTransitionParent = false, backStackSize = 1, intentFromVideoPage = true))

        // Regression: systemReturn discards transitionParent via finishBrowsingReplacement(),
        // so returning to root (backStackSize == 1) must clear fromVideoPage even if the child had a parent.
        assertFalse(resolveSystemReturnFromVideoPageExtra(snapshotBackStackSize = 1, rootFromVideoPage = false))
        assertTrue(resolveSystemReturnFromVideoPageExtra(snapshotBackStackSize = 1, rootFromVideoPage = true))
        assertTrue(resolveSystemReturnFromVideoPageExtra(snapshotBackStackSize = 2, rootFromVideoPage = false))
    }

    private val pauses = com.aritxonly.bdfun.core.application.PlaybackPauseRegistry()
    @Test fun aResumingVideoPausesTheOtherPageBeforeItPlays() {
        val first = Any()
        val related = Any()
        val calls = mutableListOf<String>()
        pauses.register(first) { allowResume -> calls += "first:$allowResume" }
        pauses.register(related) { allowResume -> calls += "related:$allowResume" }
        pauses.pauseOthers(first)
        pauses.pauseOthers(related)
        assertEquals(listOf("related:true", "first:true"), calls)
    }
    @Test fun finishingOldActivityDoesNotPauseTheNewVideo() {
        val old = Any()
        val next = Any()
        val calls = mutableListOf<String>()
        val oldHook: (Boolean) -> Unit = { calls += "old:$it" }
        val newHook: (Boolean) -> Unit = { calls += "new:$it" }
        pauses.register(old, oldHook)
        pauses.register(next, newHook)
        try {
            pauses.pauseFor(old)
            assertEquals(listOf("old:false"), calls)
        } finally {
            pauses.unregister(oldHook)
            pauses.unregister(newHook)
        }
    }
    @Test fun dismissedPipCannotAutomaticallyResume() {
        val owner = Any()
        var allowResume = true
        val hook: (Boolean) -> Unit = { allowResume = it }
        pauses.register(owner, hook)
        try {
            pauses.pauseFor(owner)
            assertFalse(allowResume)
        } finally { pauses.unregister(hook) }
    }
    @Test fun destroyedPlayerIsNotCalledAgain() {
        val owner = Any()
        var calls = 0
        val hook: (Boolean) -> Unit = { calls++ }
        pauses.register(owner, hook)
        pauses.unregister(hook)
        pauses.pauseFor(owner)
        assertEquals(0, calls)
    }
    @Test fun pauseOthersSilencesPriorPagesWhilePreservingActiveOwner() {
        val v1 = Any()
        val v2 = Any()
        val v3 = Any()
        val paused = mutableListOf<String>()
        pauses.register(v1) { paused += "v1:$it" }
        pauses.register(v2) { paused += "v2:$it" }
        pauses.register(v3) { paused += "v3:$it" }
        pauses.pauseOthers(v3)
        assertEquals(listOf("v1:true", "v2:true"), paused)
    }
}

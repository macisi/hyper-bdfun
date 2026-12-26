package com.aritxonly.bdfun.core.domain

data class StopLifecycleDecision(
    val pausePlayback: Boolean,
    val recordPendingResume: Boolean,
    val clearPendingResume: Boolean,
    val enterBackgroundAudioOnly: Boolean,
)

fun resolveStopLifecycleDecision(
    backgroundPlay: Boolean,
    inPip: Boolean,
    leavingPage: Boolean,
    fromVideoPage: Boolean,
    continueAfterVideoExit: Boolean,
    ended: Boolean,
    playWhenReady: Boolean,
): StopLifecycleDecision {
    if (leavingPage && (fromVideoPage || !continueAfterVideoExit)) {
        return StopLifecycleDecision(
            pausePlayback = true,
            recordPendingResume = false,
            clearPendingResume = true,
            enterBackgroundAudioOnly = false,
        )
    }
    if (inPip || (leavingPage && continueAfterVideoExit)) {
        return StopLifecycleDecision(
            pausePlayback = false,
            recordPendingResume = false,
            clearPendingResume = false,
            enterBackgroundAudioOnly = false,
        )
    }
    val intentPlaying = playbackIntentIsPlaying(ended, playWhenReady)
    if (!backgroundPlay) {
        return StopLifecycleDecision(
            pausePlayback = true,
            recordPendingResume = intentPlaying,
            clearPendingResume = false,
            enterBackgroundAudioOnly = false,
        )
    }
    return if (intentPlaying) {
        StopLifecycleDecision(
            pausePlayback = false,
            recordPendingResume = false,
            clearPendingResume = true,
            enterBackgroundAudioOnly = true,
        )
    } else {
        StopLifecycleDecision(
            pausePlayback = false,
            recordPendingResume = false,
            clearPendingResume = false,
            enterBackgroundAudioOnly = false,
        )
    }
}

fun shouldExecutePendingResume(ended: Boolean): Boolean = !ended

package com.aritxonly.bdfun.ui

import androidx.compose.animation.core.tween
import androidx.compose.runtime.MonotonicFrameClock
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FeedUpExitPullTest {
    @Test fun alreadySettledAnimationDoesNotRequestAFrame() {
        var frames = 0
        val clock = object : MonotonicFrameClock {
            override suspend fun <R> withFrameNanos(onFrame: (Long) -> R): R {
                frames++
                return onFrame(frames * 16_000_000L)
            }
        }
        runBlocking(clock) {
            var progress = 1f
            val pull = FeedUpPullController(this, { progress }, { progress = it }, 200f, 1000f, tween(80)) { }
            pull.animateTo(1f)
            yield()
            assertEquals(0, frames)
            pull.previewBack(.2f)
            pull.cancelBack()
            yield()
            assertEquals(1f, progress, .0001f)
            assertTrue(frames > 0)
        }
    }

    @Test fun cancelPreservesSelectionAndCommitExitsOnce() {
        val clock = object : MonotonicFrameClock {
            var time = 0L
            override suspend fun <R> withFrameNanos(onFrame: (Long) -> R): R {
                time += 16_000_000L
                return onFrame(time)
            }
        }
        runBlocking(clock) {
            var progress = 1f
            var exits = 0
            val pull = FeedUpPullController(this, { progress }, { progress = it }, 200f, 1000f, tween(80)) { exits++ }
            pull.previewBack(.25f)
            pull.previewBack(.1f)
            assertEquals(.9f, progress, .0001f)
            pull.cancelBack()
            yield()
            assertEquals(1f, progress, .0001f)
            assertEquals(0, exits)
            pull.previewBack(.3f)
            pull.commitBack()
            yield()
            assertEquals(0f, progress, .0001f)
            assertEquals(1, exits)
        }
    }

    @Test fun backTracksWindowDistanceAndCanReverseDuringSettle() {
        assertEquals(.9f, feedUpBackProgress(1f, .1f), .0001f)
        assertEquals(.6f, feedUpBackProgress(.6f, 0f), .0001f)
        assertEquals(.1f, feedUpBackProgress(.6f, .5f), .0001f)
        assertEquals(.5f, feedUpBackProgress(.6f, .1f), .0001f)
        assertEquals(0f, feedUpBackProgress(.6f, .9f), .0001f)
    }

    @Test
    fun pullProgressFollowsDragDistance() {
        assertEquals(1f, feedUpExitProgress(0f, 500f))
        assertEquals(0.5f, feedUpExitProgress(250f, 500f))
        assertEquals(0f, feedUpExitProgress(500f, 500f))
        // 拉过头或往回拉都不能越界。
        assertEquals(0f, feedUpExitProgress(900f, 500f))
        assertEquals(1f, feedUpExitProgress(-80f, 500f))
    }

    @Test
    fun shortSlowPullSpringsBack() {
        val progress = feedUpExitProgress(80f, 500f)
        assertFalse(shouldCompleteFeedUpExit(progress, velocityPxPerSec = 200f, flingVelocityPxPerSec = 3000f))
    }

    @Test
    fun farPullCompletesEvenWithoutFling() {
        val progress = feedUpExitProgress(400f, 500f)
        assertTrue(shouldCompleteFeedUpExit(progress, velocityPxPerSec = 0f, flingVelocityPxPerSec = 3000f))
    }

    @Test
    fun fastFlingCompletesFromSmallDistance() {
        val progress = feedUpExitProgress(20f, 500f)
        assertTrue(shouldCompleteFeedUpExit(progress, velocityPxPerSec = 3200f, flingVelocityPxPerSec = 3000f))
    }
}

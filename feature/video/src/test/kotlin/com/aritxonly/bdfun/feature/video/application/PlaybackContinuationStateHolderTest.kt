package com.aritxonly.bdfun.feature.video.application

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaybackContinuationStateHolderTest {
    @Test fun continuationStartsTargetSourceOnlyOnce() {
        val holder = PlaybackContinuationStateHolder()
        holder.request(12L)
        assertTrue(holder.peek(12L))
        assertTrue(holder.consume(12L))
        assertFalse(holder.peek(12L))
        assertFalse(holder.consume(12L))
    }

    @Test fun consumingAnotherPageKeepsPendingTarget() {
        val holder = PlaybackContinuationStateHolder()
        holder.request(12L)
        assertFalse(holder.consume(13L))
        assertTrue(holder.consume(12L))
    }

    @Test fun failedSourceCancelsPendingContinuation() {
        val holder = PlaybackContinuationStateHolder()
        holder.request(12L)
        holder.cancel(12L)
        assertFalse(holder.consume(12L))
    }

    @Test fun newRequestReplacesPreviousTarget() {
        val holder = PlaybackContinuationStateHolder()
        holder.request(12L)
        holder.request(13L)
        assertFalse(holder.consume(12L))
        assertTrue(holder.consume(13L))
    }

    @Test fun cancelingAnotherPageKeepsCurrentTarget() {
        val holder = PlaybackContinuationStateHolder()
        holder.request(12L)
        holder.cancel(13L)
        assertTrue(holder.consume(12L))
    }
}

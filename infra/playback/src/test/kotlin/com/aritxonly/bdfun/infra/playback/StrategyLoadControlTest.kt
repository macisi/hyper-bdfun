package com.aritxonly.bdfun.infra.playback

import android.content.ComponentCallbacks2
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Timeline
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.LoadControl
import androidx.media3.exoplayer.analytics.PlayerId
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.upstream.DefaultAllocator
import com.aritxonly.bdfun.core.domain.buffering.BufferHistoryStore
import com.aritxonly.bdfun.core.domain.buffering.BufferSession
import com.aritxonly.bdfun.core.domain.buffering.WatchHistory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(UnstableApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], manifest = Config.NONE)
class StrategyLoadControlTest {
    @Before
    fun setUp() {
        StrategyLoadControl.clearRegistryForTest()
    }

    private fun session(enabled: Boolean): BufferSession {
        val store = object : BufferHistoryStore {
            override fun read(account: String) = WatchHistory()
            override fun observe(account: String, watchedMs: Long, abandoned: Boolean) = Unit
        }
        return BufferSession(store).also { it.configure("test", enabled) }
    }

    private fun loadParameters(playWhenReady: Boolean, bufferedMs: Long = 10_000L): LoadControl.Parameters =
        LoadControl.Parameters(
            PlayerId.UNSET,
            Timeline.EMPTY,
            MediaSource.MediaPeriodId(Any()),
            bufferedMs * 1_000L,
            bufferedMs * 1_000L,
            1f,
            playWhenReady,
            false,
            0L,
            0L,
        )

    @Test fun highDemandIsBoundedByHeapAndPressure() {
        val mib = 1024 * 1024
        assertEquals(64 * mib, playbackByteLimit(768, false, 4_000_000))
        assertEquals(192 * mib, playbackByteLimit(768, false, 24_000_000))
        assertEquals(96 * mib, playbackByteLimit(384, false, 24_000_000))
        assertEquals(48 * mib, playbackByteLimit(768, true, 24_000_000))
    }

    @Test fun switchRequiresSustainedDeficitLowReserveAndCooldown() {
        val policy = SlowTransferPolicy()
        fun sample(second: Long, reserve: Long = 5_000, bytes: Long = 100_000) =
            policy.sample(second * 1_000, bytes, 1_000, 2_000_000, reserve)
        assertFalse(sample(1))
        assertTrue(policy.constrained)
        assertFalse(sample(2))
        assertFalse(sample(3, reserve = 8_000))
        assertTrue(sample(4))
        for (second in 5L..33L) assertFalse(sample(second))
        assertTrue(sample(34))
        assertFalse(sample(35, bytes = 500_000))
        assertFalse(policy.constrained)
        assertFalse(sample(36))
        assertFalse(sample(37))
        assertFalse(sample(47))
        assertFalse(sample(48))
        assertFalse(sample(79))
    }

    @Test fun fixedModeConstructsRealMedia3LoadControl() {
        assertNotNull(StrategyLoadControl(session(false)).getAllocator(PlayerId.UNSET))
    }

    @Test fun adaptiveModeConstructsRealMedia3LoadControl() {
        assertNotNull(StrategyLoadControl(session(true)).getAllocator(PlayerId.UNSET))
    }

    @Test fun inactivePreloadBuffersShrinkToZeroOnUiHiddenAndRejectNewPreload() {
        val pool = DefaultAllocator(true, C.DEFAULT_BUFFER_SEGMENT_SIZE)
        val control = StrategyLoadControl(session(false), pool = pool)
        control.onPrepared(PlayerId.UNSET)
        // 模拟预加载分配并归还块：收缩前保留缓冲上限。
        assertFalse(control.shouldContinueLoading(loadParameters(playWhenReady = false, bufferedMs = 180_000L)))
        val preloaded = pool.allocate()
        pool.release(preloaded)

        trimStrategyLoadControlMemory(ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN)

        assertEquals(0, control.currentTargetBufferBytes)
        // 即使后台只剩少量已缓冲，被修剪后的非活跃预加载也不会重新放大预算。
        assertFalse(control.shouldContinueLoading(loadParameters(playWhenReady = false, bufferedMs = 1_000L)))
        assertEquals(0, control.currentTargetBufferBytes)
    }

    @Test fun activePlaybackRetainsLeanBudgetOnUiHiddenAndRestoresOnForeground() {
        val pool = DefaultAllocator(true, C.DEFAULT_BUFFER_SEGMENT_SIZE)
        val control = StrategyLoadControl(session(false), pool = pool)
        control.onPrepared(PlayerId.UNSET)
        control.shouldContinueLoading(loadParameters(playWhenReady = true, bufferedMs = 1_000L))
        val initialLimit = control.currentTargetBufferBytes

        trimStrategyLoadControlMemory(ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN)
        val hiddenBudget = control.currentTargetBufferBytes
        assertTrue(hiddenBudget in 1 until initialLimit)

        // 后台播放期间 playWhenReady 持续为 true，下一次 shouldContinueLoading 不得冲掉收紧后的上限。
        control.shouldContinueLoading(loadParameters(playWhenReady = true, bufferedMs = 1_000L))
        assertEquals(hiddenBudget, control.currentTargetBufferBytes)

        trimStrategyLoadControlMemory(ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL)
        val criticalBudget = control.currentTargetBufferBytes
        assertTrue(criticalBudget in 1..16 * 1024 * 1024)
        control.shouldContinueLoading(loadParameters(playWhenReady = true, bufferedMs = 1_000L))
        assertEquals(criticalBudget, control.currentTargetBufferBytes)

        // 显式回到前台恢复后，预算才恢复正常值。
        restoreStrategyLoadControlMemory()
        assertEquals(initialLimit, control.currentTargetBufferBytes)
        control.shouldContinueLoading(loadParameters(playWhenReady = true, bufferedMs = 1_000L))
        assertEquals(initialLimit, control.currentTargetBufferBytes)
    }

    @Test fun releasedLoadControlIsRemovedFromTrimRegistry() {
        val control = StrategyLoadControl(session(false))
        assertEquals(1, StrategyLoadControl.trackedCountForTest())
        control.onReleased(PlayerId.UNSET)
        assertEquals(0, StrategyLoadControl.trackedCountForTest())
    }
}

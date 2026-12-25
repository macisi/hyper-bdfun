package com.aritxonly.bdfun.infra.playback

import android.net.Uri
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.HttpDataSource
import com.aritxonly.bdfun.core.application.PlaybackSource
import com.aritxonly.bdfun.core.application.PlaybackSourceRefresher
import com.aritxonly.bdfun.core.application.RefreshedPlaybackSource
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.IOException

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], manifest = Config.NONE)
class Media3SourceRefreshCoordinatorTest {
    private class RecordingHost(
        var positionMs: Long = 12_000L,
        var autoPlay: Boolean = true,
        var speed: Float = 1.25f,
        var currentRevision: Long = 1L,
    ) : Media3RefreshHost {
        val committed = mutableListOf<PlaybackSource>()
        override fun currentPositionMs(): Long = positionMs
        override fun currentAutoPlay(): Boolean = autoPlay
        override fun currentSpeed(): Float = speed
        override fun isRevisionCurrent(revision: Long): Boolean = revision == currentRevision
        override fun commitRefreshedSource(source: PlaybackSource) {
            committed += source
        }
    }

    private fun expiredSource(url: String = "https://upos.example.com/old.m4s?deadline=1000") = PlaybackSource(
        videoUrl = url,
        audioUrl = "https://upos.example.com/old-a.m4s?deadline=2000",
        userAgent = "UA",
        mediaKey = "BV1xx:10",
    )

    private fun freshSource(url: String = "https://upos.example.com/new.m4s?deadline=9000") = PlaybackSource(
        videoUrl = url,
        audioUrl = "https://upos.example.com/new-a.m4s?deadline=9000",
        userAgent = "UA",
        mediaKey = "BV1xx:10",
    )

    @Test fun freshSourceSkipsProactiveRefresh() = runBlocking {
        val host = RecordingHost()
        val coordinator = Media3SourceRefreshCoordinator(this, host) { 2_000_000L }
        var refreshCalls = 0
        coordinator.bind(1L, PlaybackSourceRefresher { refreshCalls++; null })
        assertFalse(coordinator.tryRefresh(1L, freshSource(), force = false, onFallback = {}))
        assertEquals(0, refreshCalls)
    }

    @Test fun concurrentPlayAndSeekShareOneRefreshAndApplyLatestPosition() = runBlocking {
        val host = RecordingHost(autoPlay = false, speed = 1.5f)
        val gate = CompletableDeferred<RefreshedPlaybackSource?>()
        var calls = 0
        var uiCommitted = 0
        val coordinator = Media3SourceRefreshCoordinator(this, host) { 2_000_000L }
        coordinator.bind(1L, PlaybackSourceRefresher { calls++; gate.await() })

        assertTrue(coordinator.tryRefresh(1L, expiredSource(), force = false, requestedPositionMs = 12_000L, requestedAutoPlay = true, onFallback = {}))
        assertTrue(coordinator.tryRefresh(1L, expiredSource(), force = false, requestedPositionMs = 45_000L, requestedAutoPlay = null, onFallback = {}))
        yield()
        assertEquals(1, calls)

        gate.complete(RefreshedPlaybackSource(freshSource()) { uiCommitted++ })
        yield()
        assertEquals(1, uiCommitted)
        assertEquals(1, host.committed.size)
        assertEquals(45_000L, host.committed.single().resumePositionMs)
        assertTrue(host.committed.single().autoPlay)
        assertEquals(1.5f, host.committed.single().speed, 0.001f)
    }

    @Test fun revisionChangeMidFlightDiscardsStaleRefresh() = runBlocking {
        val host = RecordingHost(currentRevision = 1L)
        val gate = CompletableDeferred<RefreshedPlaybackSource?>()
        var uiCommitted = 0
        var fallbackCalled = false
        val coordinator = Media3SourceRefreshCoordinator(this, host) { 2_000_000L }
        coordinator.bind(1L, PlaybackSourceRefresher { gate.await() })

        assertTrue(coordinator.tryRefresh(1L, expiredSource(), force = false, onFallback = { fallbackCalled = true }))
        yield()
        host.currentRevision = 2L
        coordinator.bind(2L, null)
        gate.complete(RefreshedPlaybackSource(freshSource()) { uiCommitted++ })
        yield()

        assertEquals(0, uiCommitted)
        assertTrue(host.committed.isEmpty())
        assertFalse(fallbackCalled)
    }

    @Test fun failedRefreshFallsBackAndSuppressesImmediateRetryLoop() = runBlocking {
        val host = RecordingHost()
        var fallbacks = 0
        var calls = 0
        val coordinator = Media3SourceRefreshCoordinator(this, host) { 2_000_000L }
        coordinator.bind(1L, PlaybackSourceRefresher { calls++; null })

        assertTrue(coordinator.tryRefresh(1L, expiredSource(), force = true, onFallback = { fallbacks++ }))
        yield()
        assertEquals(1, fallbacks)
        assertFalse(coordinator.tryRefresh(1L, expiredSource(), force = true, onFallback = { fallbacks++ }))
        assertEquals(1, calls)
    }

    @Test fun forcedRefreshCooldownBlocksRepeat403WithinThirtySeconds() = runBlocking {
        val host = RecordingHost()
        var nowMs = 2_000_000L
        var calls = 0
        val coordinator = Media3SourceRefreshCoordinator(this, host) { nowMs }
        coordinator.bind(1L, PlaybackSourceRefresher { calls++; RefreshedPlaybackSource(freshSource()) })

        assertTrue(coordinator.tryRefresh(1L, freshSource(), force = true, onFallback = {}))
        yield()
        assertEquals(1, calls)

        nowMs += 5_000L
        assertFalse(coordinator.tryRefresh(1L, freshSource(), force = true, onFallback = {}))

        nowMs += 30_000L
        assertTrue(coordinator.tryRefresh(1L, freshSource(), force = true, onFallback = {}))
        yield()
        assertEquals(2, calls)
    }

    @Test fun detects403And410InNestedHttpCauseChain() {
        val spec = DataSpec(Uri.parse("https://upos.example.com/v.m4s"))
        val e403 = IOException(HttpDataSource.InvalidResponseCodeException(403, null, null, emptyMap(), spec, ByteArray(0)))
        val e410 = HttpDataSource.InvalidResponseCodeException(410, null, null, emptyMap(), spec, ByteArray(0))
        val e500 = HttpDataSource.InvalidResponseCodeException(500, null, null, emptyMap(), spec, ByteArray(0))
        assertTrue(isExpiredMediaHttpError(e403))
        assertTrue(isExpiredMediaHttpError(e410))
        assertFalse(isExpiredMediaHttpError(e500))
    }
}

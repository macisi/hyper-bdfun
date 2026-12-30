package com.aritxonly.bdfun.feature.video.application

import com.aritxonly.bdfun.core.application.PlaybackFailure
import com.aritxonly.bdfun.core.application.PlaybackSnapshot
import com.aritxonly.bdfun.core.domain.PlaybackAudioPreference
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayerSourceCoordinatorEdgeTest {
    private suspend fun awaitUntil(timeoutMs: Long = 2_000L, check: () -> Boolean) {
        withTimeout(timeoutMs) {
            while (!check()) yield()
        }
    }

    @Test
    fun reclaimedInitialAudioFallbackDoesNotToastAgain() = runBlocking {
        val env = PlayerSourceTestEnv(
            parentScope = this,
            initialState = PlayerSourceInitialState(
                preparedMediaKey = "BV1reclaimFb:10",
                preparedAudioUrl = "https://cdn.test/a/std.m4s",
                audioPreference = PlaybackAudioPreference.Standard,
                initialAudioFallbackActive = true,
            ),
            initialPlaybackAudioFallback = true,
        )
        yield()
        assertTrue(env.toasts.isEmpty())
        assertEquals(PlaybackAudioPreference.Standard, env.coordinator.state.value.audioPreference)

        env.playback.audioFallbackFlow.value = false
        yield()
        env.playback.audioFallbackFlow.value = true
        awaitUntil { env.toasts.size == 1 }
        env.coordinator.close()
    }

    @Test
    fun compatibilityStreamNullOrExceptionTriggersTerminalFailure() = runBlocking {
        val env = PlayerSourceTestEnv(this)
        env.compatibilityHandler = { throw IllegalStateException("network boom") }
        val q80 = sampleQuality(80, videoUrl = "https://cdn.test/v/80.m4s", rawVideoUrl = "https://cdn.test/v/80.m4s")
        val info = samplePlayInfo(
            qualities = listOf(q80),
            audioUrl = "https://cdn.test/a/std.m4s",
            rawAudioUrl = "https://cdn.test/a/std.m4s",
            fallbackUrl = null,
        )
        val detail = sampleVideoDetail("BV1nullcompat", 10L)
        env.coordinator.sync(PlayerSourceRequest("BV1nullcompat", 10L, info, q80, false, false, detail = detail)).join()

        assertFalse(env.coordinator.onPlaybackError(PlaybackFailure("DECODER", "boom")))
        awaitUntil { env.terminalErrors == listOf("BV1nullcompat") }
        assertTrue(env.toasts.contains("播放失败，请尝试切换清晰度"))
        assertFalse(env.coordinator.state.value.usingFallback)
        env.coordinator.close()
    }

    @Test
    fun destroyedWindowGateAbortsPrepareWithoutMutatingPreparedState() = runBlocking {
        val env = PlayerSourceTestEnv(this)
        env.windowGateHandler = { null }
        val q80 = sampleQuality(80)
        val info = samplePlayInfo(qualities = listOf(q80))

        env.coordinator.sync(PlayerSourceRequest("BV1abort", 10L, info, q80, false, false)).join()
        assertTrue(env.playback.preparedSources.isEmpty())
        assertNull(env.coordinator.state.value.preparedMediaKey)
        env.coordinator.close()
    }

    @Test
    fun audioMuxedOnlyFallbackTracksAudioOnlyWithMissingSeparateAudioTrack() = runBlocking {
        val env = PlayerSourceTestEnv(this)
        val q80 = sampleQuality(80)
        val muxedOnlyInfo = samplePlayInfo(
            qualities = listOf(q80),
            audioUrl = null,
            rawAudioUrl = null,
            fallbackUrl = "https://durl.test/muxed.mp4",
        )
        env.coordinator.sync(PlayerSourceRequest("BV1mux", 10L, muxedOnlyInfo, q80, false, audioOnly = true)).join()
        assertTrue(env.coordinator.state.value.audioMuxedOnlyFallback)

        env.coordinator.sync(PlayerSourceRequest("BV1mux", 10L, muxedOnlyInfo, q80, false, audioOnly = false)).join()
        assertFalse(env.coordinator.state.value.audioMuxedOnlyFallback)
        env.coordinator.close()
    }

    @Test
    fun audioOnlyPartSwitchSavesPreviousProgressAndSkipsLocalResumeForNextTrack() = runBlocking {
        val env = PlayerSourceTestEnv(this)
        env.progress.resumePositions["BV1listen" to 20L] = 55_000L
        val q80 = sampleQuality(80)
        val infoP1 = samplePlayInfo(qualities = listOf(q80), audioUrl = "https://cdn.test/p1/a.m4s")
        val infoP2 = samplePlayInfo(qualities = listOf(q80), audioUrl = "https://cdn.test/p2/a.m4s")

        env.coordinator.sync(PlayerSourceRequest("BV1listen", 10L, infoP1, q80, false, audioOnly = true)).join()
        env.playback.publish(PlaybackSnapshot(positionMs = 21_000L, durationMs = 90_000L, ready = true))
        env.coordinator.sync(PlayerSourceRequest("BV1listen", 20L, infoP2, q80, false, audioOnly = true)).join()

        assertEquals(listOf(SavedProgressRecord("BV1listen", 10L, 21_000L, 90_000L)), env.progress.saved)
        assertEquals(0L, env.playback.preparedSources.last().resumePositionMs)
        env.coordinator.close()
    }

    @Test
    fun audioOnlyErrorSkipsRetryOriginalWhenRawAudioMatchesMirrorAndAdvancesCascade() = runBlocking {
        val env = PlayerSourceTestEnv(this)
        env.compatibilityHandler = { "https://compat.test/audio_only.mp4" }
        val q80 = sampleQuality(
            80,
            videoUrl = "https://cdn-mirror.test/v/80.m4s",
            rawVideoUrl = "https://origin.test/v/80.m4s",
        )
        val info = samplePlayInfo(
            qualities = listOf(q80),
            audioUrl = "https://cdn-a.test/a/std.m4s",
            rawAudioUrl = "https://cdn-a.test/a/std.m4s",
            fallbackUrl = null,
        )
        val detail = sampleVideoDetail("BV1aoSameAudio", 10L)
        env.coordinator.sync(PlayerSourceRequest("BV1aoSameAudio", 10L, info, q80, false, audioOnly = true, detail = detail)).join()
        assertEquals(1, env.playback.preparedSources.size)

        // rawVideoUrl != videoUrl, but active audio URL has no distinct origin URL -> must NOT wedge on source-keep.
        assertFalse(env.coordinator.onPlaybackError(PlaybackFailure("AUDIO_IO", "cdn 500")))
        awaitUntil { env.playback.preparedSources.size == 2 }
        assertEquals("https://compat.test/audio_only.mp4", env.playback.preparedSources.last().videoUrl)
        assertTrue(env.coordinator.state.value.usingFallback)
        assertTrue(env.coordinator.state.value.audioMuxedOnlyFallback)

        assertTrue(env.coordinator.onPlaybackError(PlaybackFailure("DECODER", "compat failed")))
        assertEquals(listOf("BV1aoSameAudio"), env.terminalErrors)
        env.coordinator.close()
    }

    @Test
    fun audioOnlyErrorRetriesOriginalFirstWhenDistinctRawAudioExists() = runBlocking {
        val env = PlayerSourceTestEnv(this)
        val q80 = sampleQuality(
            80,
            videoUrl = "https://cdn-mirror.test/v/80.m4s",
            rawVideoUrl = "https://origin.test/v/80.m4s",
        )
        val info = samplePlayInfo(
            qualities = listOf(q80),
            audioUrl = "https://cdn-mirror.test/a/std.m4s",
            rawAudioUrl = "https://origin.test/a/std.m4s",
            fallbackUrl = "https://durl.test/fallback.mp4",
        )
        env.coordinator.sync(PlayerSourceRequest("BV1aoDiffAudio", 10L, info, q80, false, audioOnly = true)).join()
        assertEquals("https://cdn-mirror.test/a/std.m4s", env.playback.preparedSources.last().audioUrl)

        assertFalse(env.coordinator.onPlaybackError(PlaybackFailure("IO", "mirror audio failed")))
        awaitUntil { env.playback.preparedSources.size == 2 }
        assertEquals("https://origin.test/a/std.m4s", env.playback.preparedSources.last().audioUrl)
        assertFalse(env.coordinator.state.value.usingFallback)

        assertFalse(env.coordinator.onPlaybackError(PlaybackFailure("IO", "origin audio failed")))
        awaitUntil { env.playback.preparedSources.size == 3 }
        assertEquals("https://durl.test/fallback.mp4", env.playback.preparedSources.last().videoUrl)
        assertTrue(env.coordinator.state.value.usingFallback)

        assertTrue(env.coordinator.onPlaybackError(PlaybackFailure("IO", "fallback failed")))
        assertEquals(listOf("BV1aoDiffAudio"), env.terminalErrors)
        env.coordinator.close()
    }

    @Test
    fun committedRecoveryFlagAndPlayerErrorPreventFalseSourceKeepDedupe() = runBlocking {
        val env = PlayerSourceTestEnv(this)
        val q80 = sampleQuality(
            80,
            videoUrl = "https://cdn-a.test/v/80.m4s?sign=1",
            rawVideoUrl = "https://cdn-b.test/v/80.m4s?sign=2",
        )
        val info = samplePlayInfo(
            qualities = listOf(q80),
            audioUrl = "https://cdn-a.test/a/std.m4s?sign=1",
            rawAudioUrl = "https://cdn-b.test/a/std.m4s?sign=2",
        )
        env.coordinator.sync(PlayerSourceRequest("BV1recGuard", 10L, info, q80, false, audioOnly = false)).join()
        assertEquals(1, env.playback.preparedSources.size)

        // Commit RetryOriginal (prepared.usingOriginal = true).
        assertFalse(env.coordinator.onPlaybackError(PlaybackFailure("IO", "mirror failed")))
        awaitUntil { env.playback.preparedSources.size == 2 }
        assertEquals("https://cdn-b.test/v/80.m4s?sign=2", env.playback.preparedSources.last().videoUrl)

        // Now reset recovery via audio preference change: even though canonical URLs match, committed recovery flag forces re-prepare to clean DASH.
        env.coordinator.selectAudioPreference(PlaybackAudioPreference.Standard)?.join()
        assertEquals(3, env.playback.preparedSources.size)
        assertEquals("https://cdn-a.test/v/80.m4s?sign=1", env.playback.preparedSources.last().videoUrl)

        // Also when player snapshot holds an active error, same URLs must not short-circuit to source-keep.
        env.playback.publish(PlaybackSnapshot(error = PlaybackFailure("IO", "stalled")))
        env.coordinator.selectAudioPreference(PlaybackAudioPreference.Auto)?.join()
        assertEquals(4, env.playback.preparedSources.size)
        env.coordinator.close()
    }

    @Test
    fun expiredUrlRefreshAfterEnteringAudioOnlyAndChangingQualityUsesLiveContext() = runBlocking {
        val env = PlayerSourceTestEnv(this)
        val q80 = sampleQuality(80, videoUrl = "https://cdn.test/v/80_old.m4s", rawVideoUrl = "https://cdn.test/v/80_old.m4s")
        val q64 = sampleQuality(64, videoUrl = "https://cdn.test/v/64_old.m4s", rawVideoUrl = "https://cdn.test/v/64_old.m4s")
        val oldInfo = samplePlayInfo(
            qualities = listOf(q80, q64),
            audioUrl = "https://cdn.test/a/old.m4s",
            rawAudioUrl = "https://cdn.test/a/old.m4s",
        )
        val freshQ80 = sampleQuality(80, videoUrl = "https://cdn.test/v/80_new.m4s", rawVideoUrl = "https://cdn.test/v/80_new.m4s")
        val freshQ64 = sampleQuality(64, videoUrl = "https://cdn.test/v/64_new.m4s", rawVideoUrl = "https://cdn.test/v/64_new.m4s")
        val freshInfo = samplePlayInfo(
            qualities = listOf(freshQ80, freshQ64),
            audioUrl = "https://cdn.test/a/new.m4s",
            rawAudioUrl = "https://cdn.test/a/new.m4s",
        )
        var committed = false
        env.refreshHandler = { freshInfo to { committed = true } }

        // Initial prepare in video mode at 80P captures the refresher.
        env.coordinator.sync(PlayerSourceRequest("BV1liveRef", 10L, oldInfo, q80, false, audioOnly = false)).join()
        assertEquals(1, env.playback.preparedSources.size)
        val refresher = env.playback.preparedRefreshers.single()!!

        // Enter Audio-Only Mode and switch quality to 64P: both take source-keep, so refresher is NOT replaced.
        env.coordinator.sync(PlayerSourceRequest("BV1liveRef", 10L, oldInfo, q80, false, audioOnly = true)).join()
        env.coordinator.sync(PlayerSourceRequest("BV1liveRef", 10L, oldInfo, q64, false, audioOnly = true)).join()
        assertEquals(1, env.playback.preparedSources.size)

        // Trigger 403/410 refresh -> must use LIVE audioOnly=true and LIVE quality=64P.
        env.playback.publish(PlaybackSnapshot(positionMs = 31_000L, durationMs = 120_000L, ready = true))
        val refreshed = refresher.refresh()!!
        assertTrue(refreshed.source.audioOnly)
        assertTrue(refreshed.source.dash?.audioOnly == true)
        assertEquals(64, refreshed.source.videoTarget?.qualityId)
        assertEquals("https://cdn.test/a/new.m4s", refreshed.source.audioUrl)
        assertEquals(31_000L, refreshed.source.resumePositionMs)

        refreshed.onCommitted()
        assertTrue(committed)
        assertNull(env.coordinator.handoffSnapshot().videoUrl)
        assertEquals("https://cdn.test/a/new.m4s", env.coordinator.handoffSnapshot().audioUrl)

        // Exiting Audio-Only Mode afterward must re-prepare video at the live 64P fresh URL.
        env.coordinator.sync(PlayerSourceRequest("BV1liveRef", 10L, freshInfo, freshQ64, false, audioOnly = false)).join()
        assertEquals(2, env.playback.preparedSources.size)
        assertEquals("https://cdn.test/v/64_new.m4s", env.playback.preparedSources.last().videoUrl)
        assertFalse(env.playback.preparedSources.last().audioOnly)
        env.coordinator.close()
    }
}

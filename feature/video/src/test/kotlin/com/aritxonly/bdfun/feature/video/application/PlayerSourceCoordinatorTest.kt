package com.aritxonly.bdfun.feature.video.application

import com.aritxonly.bdfun.core.application.PlaybackFailure
import com.aritxonly.bdfun.core.application.PlaybackSnapshot
import com.aritxonly.bdfun.core.application.PlaybackSource
import com.aritxonly.bdfun.core.application.PlaybackSourceRefresher
import com.aritxonly.bdfun.core.domain.PlaybackAudioPreference
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayerSourceCoordinatorTest {
    private suspend fun awaitUntil(timeoutMs: Long = 2_000L, check: () -> Boolean) {
        withTimeout(timeoutMs) {
            while (!check()) yield()
        }
    }

    @Test
    fun canonicalUrlDedupeSkipsRePrepareAcrossCdnMirrorsAndSelectsQualityWhenLeavingAuto() = runBlocking {
        val env = PlayerSourceTestEnv(this)
        val q80A = sampleQuality(80, videoUrl = "https://mirror-1.cdn.test/path/80.m4s?deadline=100&sign=aaa")
        val infoA = samplePlayInfo(
            qualities = listOf(q80A, sampleQuality(64)),
            audioUrl = "https://mirror-1.cdn.test/path/audio.m4s?deadline=100&sign=aaa",
        )
        env.coordinator.sync(PlayerSourceRequest("BV1dedupe", 10L, infoA, q80A, autoQuality = true, audioOnly = false)).join()
        assertEquals(1, env.playback.preparedSources.size)

        // 同一内容换 CDN 节点和签名参数，不应触发重新 prepare
        val q80B = sampleQuality(80, videoUrl = "https://mirror-2.cdn.test/path/80.m4s?deadline=999&sign=zzz")
        val infoB = samplePlayInfo(
            qualities = listOf(q80B, sampleQuality(64)),
            audioUrl = "https://mirror-2.cdn.test/path/audio.m4s?deadline=999&sign=zzz",
        )
        env.coordinator.sync(PlayerSourceRequest("BV1dedupe", 10L, infoB, q80B, autoQuality = true, audioOnly = false)).join()
        assertEquals(1, env.playback.preparedSources.size)

        // 从自动画质切到手动同一规范流时，应原地调用 selectVideoQuality 而不重建播放源
        env.coordinator.sync(PlayerSourceRequest("BV1dedupe", 10L, infoB, q80B, autoQuality = false, audioOnly = false)).join()
        assertEquals(1, env.playback.preparedSources.size)
        assertEquals(listOf(80), env.playback.selectedVideoQualities)
        env.coordinator.close()
    }

    @Test
    fun reclaimedPlaybackDeduplicatesIdenticalCanonicalStreamWithoutPrepare() = runBlocking {
        val env = PlayerSourceTestEnv(
            parentScope = this,
            initialState = PlayerSourceInitialState(
                preparedMediaKey = "BV1reclaim:10",
                preparedVideoUrl = "https://cdn-old.test/v/80.m4s?sign=old",
                preparedAudioUrl = "https://cdn-old.test/a/std.m4s?sign=old",
                renderedMediaKey = "BV1reclaim:10",
                audioPreference = PlaybackAudioPreference.HiRes,
            ),
        )
        val q80 = sampleQuality(80, videoUrl = "https://cdn-new.test/v/80.m4s?sign=new")
        val info = samplePlayInfo(
            qualities = listOf(q80, sampleQuality(64)),
            audioUrl = "https://cdn-new.test/a/std.m4s?sign=new",
        )
        env.coordinator.sync(PlayerSourceRequest("BV1reclaim", 10L, info, q80, autoQuality = false, audioOnly = false)).join()
        assertEquals(0, env.playback.preparedSources.size)
        assertEquals("BV1reclaim:10", env.coordinator.state.value.renderedMediaKey)
        assertEquals(PlaybackAudioPreference.HiRes, env.coordinator.state.value.audioPreference)
        env.coordinator.close()
    }

    @Test
    fun exitingAudioOnlyModeRePreparesVideoUrlWhileQualityChangeInAudioOnlyStaysQuiet() = runBlocking {
        val env = PlayerSourceTestEnv(this)
        val q80 = sampleQuality(80, videoUrl = "https://cdn.test/v/80.m4s")
        val q64 = sampleQuality(64, videoUrl = "https://cdn.test/v/64.m4s")
        val info = samplePlayInfo(qualities = listOf(q80, q64), audioUrl = "https://cdn.test/a/std.m4s")

        // 进入 Audio-Only Mode：关闭视频轨，preparedVideoUrl 置空
        env.coordinator.sync(PlayerSourceRequest("BV1audio", 10L, info, q80, autoQuality = false, audioOnly = true)).join()
        assertEquals(1, env.playback.preparedSources.size)
        assertTrue(env.playback.preparedSources.last().audioOnly)
        assertEquals(listOf(false), env.videoEnabledCalls)
        assertNull(env.coordinator.handoffSnapshot().videoUrl)
        assertEquals("https://cdn.test/a/std.m4s", env.coordinator.handoffSnapshot().audioUrl)

        // Audio-Only Mode 下切换视频档位：音轨未变，不重建播放器
        env.coordinator.sync(PlayerSourceRequest("BV1audio", 10L, info, q64, autoQuality = false, audioOnly = true)).join()
        assertEquals(1, env.playback.preparedSources.size)

        // 退出 Audio-Only Mode：按当前 64P 档位重新 prepare 视频流
        env.coordinator.sync(PlayerSourceRequest("BV1audio", 10L, info, q64, autoQuality = false, audioOnly = false)).join()
        assertEquals(2, env.playback.preparedSources.size)
        assertFalse(env.playback.preparedSources.last().audioOnly)
        assertEquals("https://cdn.test/v/64.m4s", env.playback.preparedSources.last().videoUrl)
        assertEquals("https://cdn.test/v/64.m4s", env.coordinator.handoffSnapshot().videoUrl)
        env.coordinator.close()
    }

    @Test
    fun errorRecoveryCascadesRetryOriginalToRetryFallbackToFail() = runBlocking {
        val env = PlayerSourceTestEnv(this)
        val q80 = sampleQuality(
            80,
            videoUrl = "https://cdn.test/v/80.m4s",
            rawVideoUrl = "https://origin.test/v/80.m4s",
        )
        val info = samplePlayInfo(
            qualities = listOf(q80, sampleQuality(64)),
            audioUrl = "https://cdn.test/a/std.m4s",
            rawAudioUrl = "https://origin.test/a/std.m4s",
            fallbackUrl = "https://durl.test/fallback.mp4",
        )
        env.coordinator.sync(PlayerSourceRequest("BV1fb", 10L, info, q80, autoQuality = false, audioOnly = false)).join()
        assertEquals("https://cdn.test/v/80.m4s", env.playback.preparedSources.last().videoUrl)

        // 1) RetryOriginal
        assertFalse(env.coordinator.onPlaybackError(PlaybackFailure("HTTP_403", "forbidden")))
        awaitUntil { env.playback.preparedSources.size == 2 }
        assertEquals("https://origin.test/v/80.m4s", env.playback.preparedSources.last().videoUrl)
        assertEquals("https://origin.test/a/std.m4s", env.playback.preparedSources.last().audioUrl)
        assertNull(env.playback.preparedSources.last().dash)
        assertFalse(env.coordinator.state.value.usingFallback)

        // 2) RetryFallback
        assertFalse(env.coordinator.onPlaybackError(PlaybackFailure("HTTP_403", "origin failed")))
        awaitUntil { env.playback.preparedSources.size == 3 }
        assertEquals("https://durl.test/fallback.mp4", env.playback.preparedSources.last().videoUrl)
        assertNull(env.playback.preparedSources.last().audioUrl)
        assertTrue(env.coordinator.state.value.usingFallback)
        assertTrue(env.toasts.contains("当前清晰度播放失败，已切换到兼容画质"))

        // 3) Fail
        assertTrue(env.coordinator.onPlaybackError(PlaybackFailure("DECODER_ERROR", "durl failed")))
        assertEquals(listOf("BV1fb"), env.terminalErrors)
        assertTrue(env.toasts.contains("播放失败，请尝试切换清晰度"))
        env.coordinator.close()
    }

    @Test
    fun errorRecoveryUsesCompatibilityStreamWhenFallbackUrlMissingAndFailsAfterward() = runBlocking {
        val env = PlayerSourceTestEnv(this)
        env.compatibilityHandler = { "https://compat.test/stream.mp4" }
        val q80 = sampleQuality(
            80,
            videoUrl = "https://cdn.test/v/80.m4s",
            rawVideoUrl = "https://origin.test/v/80.m4s",
        )
        val info = samplePlayInfo(
            qualities = listOf(q80, sampleQuality(64)),
            audioUrl = "https://cdn.test/a/std.m4s",
            rawAudioUrl = "https://origin.test/a/std.m4s",
            fallbackUrl = null,
        )
        val detail = sampleVideoDetail("BV1compat", 10L)
        env.coordinator.sync(PlayerSourceRequest("BV1compat", 10L, info, q80, false, false, detail = detail)).join()

        // 1) RetryOriginal
        assertFalse(env.coordinator.onPlaybackError(PlaybackFailure("HTTP_403", "cdn")))
        awaitUntil { env.playback.preparedSources.size == 2 }
        assertEquals("https://origin.test/v/80.m4s", env.playback.preparedSources.last().videoUrl)

        // 2) CompatibilityStream（独立窄端口解析，与投屏完全解耦）
        assertFalse(env.coordinator.onPlaybackError(PlaybackFailure("HTTP_403", "origin")))
        awaitUntil { env.playback.preparedSources.size == 3 }
        assertEquals(1, env.compatibilityRequests.size)
        assertEquals("https://compat.test/stream.mp4", env.playback.preparedSources.last().videoUrl)
        assertTrue(env.coordinator.state.value.usingFallback)

        // 3) 兼容流再失败 -> 终端失败
        assertTrue(env.coordinator.onPlaybackError(PlaybackFailure("DECODER", "compat failed")))
        assertEquals(listOf("BV1compat"), env.terminalErrors)

        // 4) 切手动清晰度一次性复位回退态，不触发乒乓二次 prepare
        val q64 = info.qualities[1]
        env.coordinator.sync(PlayerSourceRequest("BV1compat", 10L, info, q64, false, false, detail = detail)).join()
        assertEquals(4, env.playback.preparedSources.size)
        assertFalse(env.coordinator.state.value.usingFallback)
        assertEquals(q64.videoUrl, env.playback.preparedSources.last().videoUrl)
        env.coordinator.close()
    }

    @Test
    fun transientNetworkErrorFailsImmediatelyAndStaleCompatibilityResolutionIsDropped() = runBlocking {
        val env = PlayerSourceTestEnv(this)
        val compatGate = CompletableDeferred<String?>()
        env.compatibilityHandler = { compatGate.await() }
        val q80 = sampleQuality(80, videoUrl = "https://cdn.test/v/80.m4s", rawVideoUrl = "https://cdn.test/v/80.m4s")
        val info = samplePlayInfo(
            qualities = listOf(q80, sampleQuality(64)),
            audioUrl = "https://cdn.test/a/std.m4s",
            rawAudioUrl = "https://cdn.test/a/std.m4s",
            fallbackUrl = null,
        )
        val detail = sampleVideoDetail("BV1race", 10L)
        env.coordinator.sync(PlayerSourceRequest("BV1race", 10L, info, q80, false, false, detail = detail)).join()

        // 瞬断网络错误直接提示网络异常，不走回退级联
        assertTrue(env.coordinator.onPlaybackError(PlaybackFailure("ERROR_CODE_IO_NETWORK_CONNECTION_FAILED", "offline")))
        assertTrue(env.toasts.contains("网络连接中断，请检查网络后重试"))
        assertFalse(env.coordinator.state.value.usingFallback)
        assertTrue(env.compatibilityRequests.isEmpty())

        // 同源跳过 RetryOriginal，直接进入异步 CompatibilityStream，期间切换清晰度须作废旧请求
        assertFalse(env.coordinator.onPlaybackError(PlaybackFailure("DECODER", "fail")))
        awaitUntil { env.compatibilityRequests.size == 1 }
        env.coordinator.sync(PlayerSourceRequest("BV1race", 10L, info, info.qualities[1], false, false, detail = detail)).join()
        compatGate.complete("https://stale.test/compat.mp4")
        yield()
        assertFalse(env.coordinator.state.value.usingFallback)
        assertEquals(2, env.playback.preparedSources.size)
        env.coordinator.close()
    }

    @Test
    fun audioFallbackActiveSyncsPreferenceAndPreparedAudioUrlWithoutRePrepare() = runBlocking {
        val env = PlayerSourceTestEnv(
            parentScope = this,
            initialState = PlayerSourceInitialState(audioPreference = PlaybackAudioPreference.HiRes),
        )
        val q80 = sampleQuality(80)
        val info = samplePlayInfo(
            qualities = listOf(q80, sampleQuality(64)),
            audioUrl = "https://cdn.test/a/standard.m4s",
            flacUrl = "https://cdn.test/a/hires.m4s",
        )
        val request = PlayerSourceRequest("BV1hires", 10L, info, q80, autoQuality = false, audioOnly = false)
        env.coordinator.sync(request).join()
        assertEquals("https://cdn.test/a/hires.m4s", env.coordinator.handoffSnapshot().audioUrl)

        env.playback.audioFallbackFlow.value = true
        awaitUntil { env.coordinator.state.value.audioPreference == PlaybackAudioPreference.Standard }
        assertEquals("https://cdn.test/a/standard.m4s", env.coordinator.handoffSnapshot().audioUrl)
        assertTrue(env.toasts.contains("当前设备无损音轨解码异常，已自动切换至标准音质"))

        // 同步后的 preparedAudioUrl 与标准音轨一致，再次 sync 不会重建播放源
        env.coordinator.sync(request).join()
        assertEquals(1, env.playback.preparedSources.size)
        env.coordinator.close()
    }

    @Test
    fun audioPreferenceSwitchWorksInPlaceAndRePreparesWithoutRevisionCounter() = runBlocking {
        val env = PlayerSourceTestEnv(this)
        val q80 = sampleQuality(80)
        val info = samplePlayInfo(
            qualities = listOf(q80, sampleQuality(64)),
            audioUrl = "https://cdn.test/a/standard.m4s",
            dolbyUrl = "https://cdn.test/a/dolby.m4s",
            flacUrl = "https://cdn.test/a/flac.m4s",
            fallbackUrl = "https://durl.test/fallback.mp4",
        )
        val req = PlayerSourceRequest("BV1pref", 10L, info, q80, autoQuality = false, audioOnly = false)
        env.coordinator.sync(req).join()
        assertEquals(1, env.playback.preparedSources.size)

        // 1) DASH 原位切音轨：不重建播放源，且同步 preparedAudioUrl
        env.playback.inPlaceAudioSwitchSupported = true
        assertNull(env.coordinator.selectAudioPreference(PlaybackAudioPreference.HiRes))
        assertEquals(PlaybackAudioPreference.HiRes, env.coordinator.state.value.audioPreference)
        assertEquals("https://cdn.test/a/flac.m4s", env.coordinator.handoffSnapshot().audioUrl)
        assertEquals(1, env.playback.preparedSources.size)
        env.coordinator.sync(req).join()
        assertEquals(1, env.playback.preparedSources.size)

        // 2) 非 DASH 切音轨：直接触发重新 prepare，无 revision 计数器
        env.playback.inPlaceAudioSwitchSupported = false
        env.coordinator.selectAudioPreference(PlaybackAudioPreference.Standard)?.join()
        assertEquals(2, env.playback.preparedSources.size)
        assertEquals("https://cdn.test/a/standard.m4s", env.playback.preparedSources.last().audioUrl)

        // 3) 处于回退态时切音轨偏好：复位 fallback 并强制重建 DASH 源
        env.playback.inPlaceAudioSwitchSupported = true
        env.coordinator.onPlaybackError(PlaybackFailure("E1", "cdn"))
        awaitUntil { env.playback.preparedSources.size == 3 }
        env.coordinator.onPlaybackError(PlaybackFailure("E2", "origin"))
        awaitUntil { env.playback.preparedSources.size == 4 }
        assertTrue(env.coordinator.state.value.usingFallback)

        env.coordinator.selectAudioPreference(PlaybackAudioPreference.Dolby)?.join()
        assertEquals(5, env.playback.preparedSources.size)
        assertFalse(env.coordinator.state.value.usingFallback)
        assertEquals("https://cdn.test/a/dolby.m4s", env.playback.preparedSources.last().audioUrl)
        env.coordinator.close()
    }

    @Test
    fun expiredUrlRefreshPreservesProgressAndCommitsWithoutDuplicatePrepare() = runBlocking {
        val env = PlayerSourceTestEnv(this)
        env.currentSpeed = 1.5f
        val q80Old = sampleQuality(80, videoUrl = "https://cdn.test/v/80.m4s?deadline=100")
        val oldInfo = samplePlayInfo(
            qualities = listOf(q80Old, sampleQuality(64)),
            audioUrl = "https://cdn.test/a/std.m4s?deadline=100",
        )
        val q80Fresh = sampleQuality(80, videoUrl = "https://cdn.test/v/80-fresh.m4s?deadline=9000")
        val freshInfo = samplePlayInfo(
            qualities = listOf(q80Fresh, sampleQuality(64)),
            audioUrl = "https://cdn.test/a/std-fresh.m4s?deadline=9000",
            fallbackUrl = "https://durl.test/fresh.mp4",
        )
        var committed = 0
        env.refreshHandler = { freshInfo to { committed++ } }

        env.coordinator.sync(PlayerSourceRequest("BV1exp", 10L, oldInfo, q80Old, false, false)).join()
        val refresher = env.playback.preparedRefreshers.single()
        assertNotNull(refresher)

        // 模拟播到 42.5 秒后触发过期续期
        env.playback.publish(PlaybackSnapshot(positionMs = 42_500L, durationMs = 120_000L, ready = true, playing = true))
        val refreshed = refresher!!.refresh()
        assertNotNull(refreshed)
        assertEquals(42_500L, refreshed!!.source.resumePositionMs)
        assertEquals(1.5f, refreshed.source.speed, 0.001f)
        assertEquals("https://cdn.test/v/80-fresh.m4s?deadline=9000", refreshed.source.videoUrl)
        assertEquals("https://cdn.test/a/std-fresh.m4s?deadline=9000", refreshed.source.audioUrl)

        refreshed.onCommitted()
        assertEquals(1, committed)
        assertEquals("https://cdn.test/v/80-fresh.m4s?deadline=9000", env.coordinator.handoffSnapshot().videoUrl)

        // 上层收到 commitInfo 后的 freshInfo 重推 sync，应当去重跳过
        env.coordinator.sync(PlayerSourceRequest("BV1exp", 10L, freshInfo, q80Fresh, false, false)).join()
        assertEquals(1, env.playback.preparedSources.size)
        env.coordinator.close()
    }

    @Test
    fun midSessionPartSwitchSavesPreviousProgressRestoresNextResumeAndResetsAudioPreference() = runBlocking {
        val env = PlayerSourceTestEnv(this)
        env.defaultAudioPref = PlaybackAudioPreference.Auto
        env.progress.resumePositions["BV1parts" to 20L] = 18_000L
        val q80 = sampleQuality(80)
        val infoP1 = samplePlayInfo(
            qualities = listOf(q80, sampleQuality(64)),
            audioUrl = "https://cdn.test/p1/audio.m4s",
            flacUrl = "https://cdn.test/p1/flac.m4s",
        )
        val infoP2 = samplePlayInfo(
            qualities = listOf(sampleQuality(80, videoUrl = "https://cdn.test/p2/80.m4s"), sampleQuality(64)),
            audioUrl = "https://cdn.test/p2/audio.m4s",
        )

        env.coordinator.sync(PlayerSourceRequest("BV1parts", 10L, infoP1, q80, false, false)).join()
        env.playback.inPlaceAudioSwitchSupported = true
        env.coordinator.selectAudioPreference(PlaybackAudioPreference.Standard)
        assertEquals(PlaybackAudioPreference.Standard, env.coordinator.state.value.audioPreference)

        env.playback.publish(PlaybackSnapshot(positionMs = 35_000L, durationMs = 100_000L, ready = true))
        env.coordinator.sync(PlayerSourceRequest("BV1parts", 20L, infoP2, infoP2.qualities[0], false, false)).join()

        assertEquals(listOf(SavedProgressRecord("BV1parts", 10L, 35_000L, 100_000L)), env.progress.saved)
        assertEquals(18_000L, env.playback.preparedSources.last().resumePositionMs)
        assertEquals(PlaybackAudioPreference.Auto, env.coordinator.state.value.audioPreference)
        env.coordinator.close()
    }

    @Test
    fun prepareSinkInterceptsForPortraitSlotAndFirstFrameUpdatesRenderedMediaKey() = runBlocking {
        val intercepted = mutableListOf<Pair<PlaybackSource, PlaybackSourceRefresher?>>()
        val env = PlayerSourceTestEnv(
            parentScope = this,
            customSink = PlayerSourcePrepareSink { source, refresher -> intercepted += source to refresher },
        )
        val q80 = sampleQuality(80, videoUrl = "file:///cache/v.m4s")
        val info = samplePlayInfo(qualities = listOf(q80), audioUrl = "file:///cache/a.m4s")

        env.coordinator.sync(PlayerSourceRequest("BV1slot", 99L, info, q80, false, false)).join()
        assertEquals(0, env.playback.preparedSources.size)
        assertEquals(1, intercepted.size)
        assertEquals("BV1slot:99", intercepted.single().first.mediaKey)
        assertNull(intercepted.single().second) // 本地缓存不挂在线续期器

        assertNull(env.coordinator.state.value.renderedMediaKey)
        env.coordinator.onRenderedFirstFrame()
        assertEquals("BV1slot:99", env.coordinator.state.value.renderedMediaKey)
        env.coordinator.close()
    }
}

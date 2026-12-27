@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.aritxonly.bdfun.infra.playback

import android.content.ComponentCallbacks2
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Looper
import androidx.media3.datasource.ByteArrayDataSource
import androidx.media3.exoplayer.SeekParameters
import androidx.media3.exoplayer.dash.DashMediaSource
import com.aritxonly.bdfun.core.application.PlaybackDashSource
import com.aritxonly.bdfun.core.application.PlaybackDashTrack
import com.aritxonly.bdfun.core.application.PlaybackSource
import com.aritxonly.bdfun.core.domain.PlaybackAudioPreference
import com.aritxonly.bdfun.core.domain.buffering.BufferHistoryStore
import com.aritxonly.bdfun.core.domain.buffering.BufferSession
import com.aritxonly.bdfun.core.domain.buffering.WatchHistory
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowNetworkCapabilities

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], manifest = Config.NONE)
class HyperMediaPreloadManagerTest {
    private object EmptyBufferHistoryStore : BufferHistoryStore {
        override fun read(account: String): WatchHistory = WatchHistory()
        override fun observe(account: String, watchedMs: Long, abandoned: Boolean) = Unit
    }

    @Before
    fun setUp() {
        HyperMediaPreloadManager.release()
        setUnmetered(true)
    }

    @After
    fun tearDown() {
        HyperMediaPreloadManager.release()
    }

    private fun setUnmetered(unmetered: Boolean) {
        val connectivity = requireNotNull(RuntimeEnvironment.getApplication().getSystemService(ConnectivityManager::class.java))
        val capability = ShadowNetworkCapabilities.newInstance()
        if (unmetered) shadowOf(capability).addCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
        shadowOf(connectivity).setNetworkCapabilities(connectivity.activeNetwork, capability)
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun sampleSource(
        key: String,
        videoUrl: String = "https://example.test/$key/video.m4s",
        audioUrl: String? = "https://example.test/$key/audio.m4s",
        dash: PlaybackDashSource? = null,
    ) = PlaybackSource(
        videoUrl = videoUrl,
        audioUrl = audioUrl,
        headers = mapOf("Referer" to "https://www.bilibili.com/"),
        userAgent = "bdFunPreloadTest/1.0",
        autoPlay = false,
        mediaKey = key,
        dash = dash,
    )

    @Test
    fun enforcesMaxTwoPreloadedSourcesAndEvictsOldest() {
        val context = RuntimeEnvironment.getApplication()
        HyperMediaPreloadManager.init(context)

        val s1 = sampleSource("BV1:101")
        val s2 = sampleSource("BV2:102")
        val s3 = sampleSource("BV3:103")

        HyperMediaPreloadManager.preload("BV1:101", s1)
        assertEquals(1, HyperMediaPreloadManager.activePreloadCount)
        assertEquals(1, HyperMediaPreloadManager.underlyingSourceCount)

        HyperMediaPreloadManager.preload("BV2:102", s2)
        assertEquals(HyperMediaPreloadManager.MAX_PRELOAD_SOURCES, HyperMediaPreloadManager.activePreloadCount)
        assertEquals(HyperMediaPreloadManager.MAX_PRELOAD_SOURCES, HyperMediaPreloadManager.underlyingSourceCount)

        // 插入第 3 条时严格驱逐最旧的 BV1:101，底层 DefaultPreloadManager sourceCount 保持 <= 2。
        HyperMediaPreloadManager.preload("BV3:103", s3)
        assertEquals(HyperMediaPreloadManager.MAX_PRELOAD_SOURCES, HyperMediaPreloadManager.activePreloadCount)
        assertEquals(HyperMediaPreloadManager.MAX_PRELOAD_SOURCES, HyperMediaPreloadManager.underlyingSourceCount)

        assertNull(HyperMediaPreloadManager.takeMediaSource("BV1:101", s1))
        assertNotNull(HyperMediaPreloadManager.takeMediaSource("BV2:102", s2))
        assertNotNull(HyperMediaPreloadManager.takeMediaSource("BV3:103", s3))
        assertEquals(0, HyperMediaPreloadManager.activePreloadCount)
    }

    @Test
    fun takeMediaSourceConsumesOnceAndChecksSourceCompatibility() {
        val context = RuntimeEnvironment.getApplication()
        val s1 = sampleSource("BV10:200")
        HyperMediaPreloadManager.preload(context, "BV10:200", s1)

        // URL 不一致时不误消费缓存项。
        val mismatched = s1.copy(videoUrl = "https://example.test/other/video.m4s")
        assertNull(HyperMediaPreloadManager.takeMediaSource("BV10:200", mismatched))
        assertEquals(1, HyperMediaPreloadManager.activePreloadCount)

        // 匹配时一次性消费返回 MediaSource，二次 take 返回 null。
        val taken = HyperMediaPreloadManager.takeMediaSource("BV10:200", s1)
        assertNotNull(taken)
        assertEquals("BV10:200", taken?.mediaItem?.mediaId)
        assertEquals(0, HyperMediaPreloadManager.activePreloadCount)
        assertNull(HyperMediaPreloadManager.takeMediaSource("BV10:200", s1))
    }

    @Test
    fun meteredNetworkSkipsNewMediaAndStopsQueuedPreloads() {
        val context = RuntimeEnvironment.getApplication()
        val source = sampleSource("BVmetered:1")
        HyperMediaPreloadManager.preload(context, "BVmetered:1", source)
        assertEquals(1, HyperMediaPreloadManager.activePreloadCount)

        setUnmetered(false)
        assertEquals(0, HyperMediaPreloadManager.activePreloadCount)
        assertEquals(0, HyperMediaPreloadManager.underlyingSourceCount)
        HyperMediaPreloadManager.preload(context, "BVmetered:1", source)
        assertEquals(0, HyperMediaPreloadManager.activePreloadCount)
    }

    @Test
    fun foregroundFullDashStopsItsSingleTrackPreloadAndKeepsOtherEntries() {
        val context = RuntimeEnvironment.getApplication()
        val track = PlaybackDashTrack(64, 1280, 720, 1_000_000)
        val single = sampleSource("BVsingle:1", dash = PlaybackDashSource("<single/>", 64, listOf(track)))
        val other = sampleSource("BVother:1")
        HyperMediaPreloadManager.preload(context, "BVsingle:1", single)
        HyperMediaPreloadManager.preload(context, "BVother:1", other)
        val foreground = single.copy(dash = PlaybackDashSource("<full/>", 64, listOf(track, track.copy(id = 80))))
        val media = HyperMediaPreloadManager.consumeOrBuildMediaSource(
            "BVsingle:1",
            foreground,
            { ByteArrayDataSource(byteArrayOf(1)) },
            requireNotNull(HyperMediaPreloadManager.currentPreloadLooper),
        )

        assertTrue(media is DashMediaSource)
        assertEquals(1, HyperMediaPreloadManager.activePreloadCount)
        assertEquals(1, HyperMediaPreloadManager.underlyingSourceCount)
        assertNull(HyperMediaPreloadManager.takeMediaSource("BVsingle:1", single))
        assertNotNull(HyperMediaPreloadManager.takeMediaSource("BVother:1", other))
    }

    @Test
    @Suppress("DEPRECATION")
    fun trimMemoryInvalidatesAndClearsOnUiHiddenAndRunningCritical() {
        val context = RuntimeEnvironment.getApplication()
        val s1 = sampleSource("BVtrim:1")
        val s2 = sampleSource("BVtrim:2")
        HyperMediaPreloadManager.preload(context, "BVtrim:1", s1)
        HyperMediaPreloadManager.preload(context, "BVtrim:2", s2)
        assertEquals(2, HyperMediaPreloadManager.activePreloadCount)

        assertFalse(HyperMediaPreloadManager.shouldTrimMemory(ComponentCallbacks2.TRIM_MEMORY_RUNNING_MODERATE))
        HyperMediaPreloadManager.trimMemory(ComponentCallbacks2.TRIM_MEMORY_RUNNING_MODERATE)
        assertEquals(2, HyperMediaPreloadManager.activePreloadCount)

        assertTrue(HyperMediaPreloadManager.shouldTrimMemory(ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN))
        HyperMediaPreloadManager.trimMemory(ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN)
        assertEquals(0, HyperMediaPreloadManager.activePreloadCount)
        assertEquals(0, HyperMediaPreloadManager.underlyingSourceCount)
        assertNull(HyperMediaPreloadManager.takeMediaSource("BVtrim:1", s1))

        // 回到前台重新预加载后，再触发 RUNNING_CRITICAL 同样释放。
        val s3 = sampleSource("BVtrim:3")
        HyperMediaPreloadManager.preload(context, "BVtrim:3", s3)
        assertEquals(1, HyperMediaPreloadManager.activePreloadCount)

        assertTrue(HyperMediaPreloadManager.shouldTrimMemory(ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL))
        HyperMediaPreloadManager.trimMemory(ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL)
        assertEquals(0, HyperMediaPreloadManager.activePreloadCount)
        assertEquals(0, HyperMediaPreloadManager.underlyingSourceCount)
        assertNull(HyperMediaPreloadManager.takeMediaSource("BVtrim:3", s3))
    }

    @Test
    fun playbackControllerConsumesPreloadedDashAndProgressiveSourcesSafely() {
        val context = RuntimeEnvironment.getApplication()
        val progressive = sampleSource("BVctrl:1", audioUrl = null)
        val dashManifest = """
            <?xml version="1.0" encoding="UTF-8"?>
            <MPD xmlns="urn:mpeg:dash:schema:mpd:2011" type="static" mediaPresentationDuration="PT10S" minBufferTime="PT1S">
              <Period duration="PT10S">
                <AdaptationSet contentType="video" mimeType="video/mp4">
                  <Representation id="80" codecs="avc1.640028" width="1080" height="1920" bandwidth="2000000">
                    <BaseURL>https://example.test/BVctrl2/v80.m4s</BaseURL>
                    <SegmentBase indexRange="900-1100"><Initialization range="0-899"/></SegmentBase>
                  </Representation>
                </AdaptationSet>
              </Period>
            </MPD>
        """.trimIndent()
        val dashSource = sampleSource(
            key = "BVctrl:2",
            dash = PlaybackDashSource(
                manifest = dashManifest,
                videoQualityId = 80,
                videoTracks = listOf(PlaybackDashTrack(id = 80, width = 1080, height = 1920, bandwidth = 2_000_000L)),
            ),
        )

        HyperMediaPreloadManager.preload(context, "BVctrl:1", progressive)
        HyperMediaPreloadManager.preload(context, "BVctrl:2", dashSource)
        assertEquals(2, HyperMediaPreloadManager.activePreloadCount)

        val controller = Media3PlaybackController(
            context = context,
            decoderMode = 0,
            buffering = BufferSession(EmptyBufferHistoryStore),
            bufferOptions = { "" to false },
            loudnessEq = false,
        )
        try {
            assertEquals(HyperMediaPreloadManager.currentPreloadLooper, controller.player.playbackLooper)
            controller.prepare(progressive.copy(autoPlay = true, speed = 1.25f))
            assertEquals(1, HyperMediaPreloadManager.activePreloadCount)

            controller.setScrubbingMode(true)
            assertEquals(SeekParameters.CLOSEST_SYNC, controller.player.seekParameters)
            controller.setScrubbingMode(false)
            assertEquals(SeekParameters.EXACT, controller.player.seekParameters)

            controller.prepare(dashSource.copy(autoPlay = true))
            assertEquals(0, HyperMediaPreloadManager.activePreloadCount)
            assertTrue(controller.selectVideoQuality(80))
            assertTrue(controller.selectAudioPreference(PlaybackAudioPreference.Auto))
        } finally {
            controller.release()
        }
    }
}

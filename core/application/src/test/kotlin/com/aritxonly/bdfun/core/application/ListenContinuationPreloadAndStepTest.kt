package com.aritxonly.bdfun.core.application

import com.aritxonly.bdfun.core.domain.ListenTrackKey
import com.aritxonly.bdfun.core.domain.listenCurrentMediaFromDetail
import com.aritxonly.bdfun.core.model.video.VideoEpisode
import com.aritxonly.bdfun.core.model.video.VideoItemExtras
import com.aritxonly.bdfun.core.model.video.VideoPage
import com.aritxonly.bdfun.core.model.video.VideoStartPosition
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ListenContinuationPreloadAndStepTest {

    @Test
    fun preloadRespects15sWindowCellularVsWifiQualityAndFullDedupeKey() = runBlocking {
        val env = ContinuationTestHarness()
        try {
            val d1 = env.registerDetail("BV1", cid = 101L)
            env.registerDetail("BV2", cid = 202L)
            env.queue.set(listOf(env.videoItem("BV1", 101L), env.videoItem("BV2", 202L)), "BV1")

            // 1) 剩余 > 15s 不触发预加载
            env.coordinator.syncForegroundMode(
                ListenSessionModeState(bvid = "BV1", cid = 101L, audioOnly = true, loopMode = 0, autoPlayNext = true),
            )
            assertFalse(env.coordinator.preloadNextAudioIfReady("BV1", 101L, d1, playing = true, positionMs = 40_000L, durationMs = 60_000L))
            assertTrue(env.preloads.isEmpty())

            // 2) 单曲播放开启时不预加载，但去重键包含 singleTrackPlay，关闭后立即放行预加载
            env.coordinator.syncForegroundMode(
                ListenSessionModeState(
                    bvid = "BV1", cid = 101L, audioOnly = true, loopMode = 0,
                    autoPlayNext = true, audioSingleTrackPlay = true,
                ),
            )
            assertFalse(env.coordinator.preloadNextAudioIfReady("BV1", 101L, d1, playing = true, positionMs = 48_000L, durationMs = 60_000L))
            assertTrue(env.streamRequests.isEmpty())

            // 切回正常连播（Wi-Fi 默认画质 80）：立即预加载一次，随后秒级 tick 命中去重不再重发
            env.prefs = env.prefs.copy(isCellular = false, wifiQuality = 80, cellularQuality = 32)
            env.coordinator.syncForegroundMode(
                ListenSessionModeState(bvid = "BV1", cid = 101L, audioOnly = true, loopMode = 0, autoPlayNext = true),
            )
            assertTrue(env.coordinator.preloadNextAudioIfReady("BV1", 101L, d1, playing = true, positionMs = 48_000L, durationMs = 60_000L))
            assertFalse(env.coordinator.preloadNextAudioIfReady("BV1", 101L, d1, playing = true, positionMs = 50_000L, durationMs = 60_000L))
            assertEquals(1, env.streamRequests.size)
            assertEquals(80, env.streamRequests.single().quality)
            assertEquals("BV2:202", env.preloads.single().first)
            assertTrue(env.preloads.single().second.audioOnly)

            // 3) Background Hand-Off 后同一状态不重复请求；切换到移动网络（cellularQuality = 32）后按蜂窝档位重新预加载
            val player = FakePlaybackController()
            env.coordinator.updateActiveMedia("BV1", d1, 101L, qualityId = 0)
            env.session.adopt(player)
            env.coordinator.enterDetached(player, "BV1")
            val tick = PlaybackSnapshot(playing = true, positionMs = 52_000L, durationMs = 60_000L, phase = PlaybackPhase.Ready, ready = true)
            assertFalse(env.coordinator.preloadDetachedNextAudioIfReady(tick))
            assertEquals(1, env.streamRequests.size)

            env.prefs = env.prefs.copy(isCellular = true)
            assertTrue(env.coordinator.preloadDetachedNextAudioIfReady(tick))
            assertEquals(2, env.streamRequests.size)
            assertEquals(32, env.streamRequests.last().quality)
        } finally {
            env.close()
        }
    }

    @Test
    fun preloadDedupeKeyIncludesAutoPlayNextToggleInDetachedMode() = runBlocking {
        val env = ContinuationTestHarness()
        try {
            val d1 = env.registerDetail("BV1", cid = 101L)
            env.registerDetail("BV2", cid = 202L)
            env.queue.set(listOf(env.videoItem("BV1", 101L), env.videoItem("BV2", 202L)), "BV1")
            val player = FakePlaybackController()
            env.prefs = env.prefs.copy(autoPlayNext = false)
            env.coordinator.syncForegroundMode(
                ListenSessionModeState(bvid = "BV1", cid = 101L, audioOnly = false, loopMode = 0, autoPlayNext = false),
            )
            env.coordinator.updateActiveMedia("BV1", d1, 101L, qualityId = 0)
            env.session.adopt(player)
            env.coordinator.enterDetached(player, "BV1")

            val tick = PlaybackSnapshot(playing = true, positionMs = 50_000L, durationMs = 60_000L, phase = PlaybackPhase.Ready, ready = true)
            assertFalse(env.coordinator.preloadDetachedNextAudioIfReady(tick))
            assertTrue(env.preloads.isEmpty())

            // 后台唱片播放期间在设置中开启 autoPlayNext 后去重键变化，正常触发 15s 预加载
            env.prefs = env.prefs.copy(autoPlayNext = true)
            assertTrue(env.coordinator.preloadDetachedNextAudioIfReady(tick))
            assertEquals("BV2:202", env.preloads.single().first)
        } finally {
            env.close()
        }
    }

    @Test
    fun unifiedManualSkipAndQueueSelectionWorkIdenticallyAcrossForegroundAndDetached() = runBlocking {
        val env = ContinuationTestHarness()
        try {
            val p1 = VideoPage(10L, 1, "P1", 60)
            val p2 = VideoPage(11L, 2, "P2", 60)
            val d1 = env.registerDetail("BV1", cid = 10L, pages = listOf(p1, p2))
            val d2 = env.registerDetail("BV2", cid = 20L)
            val d3 = env.registerDetail("BV3", cid = 30L)
            val qItems = listOf(
                env.videoItem("BV1", 10L),
                env.videoItem("BV2", 20L).copy(extras = VideoItemExtras(cid = 20L, startPosition = VideoStartPosition(9_000L))),
                env.videoItem("BV3", 30L),
            )
            env.queue.set(qItems, "BV1")

            // 前台：P1 手动下一曲先走 P2；P2 手动下一曲跨稿件切到 BV2（纯听模式抹除 startPosition 并标记下一入口纯听）
            env.coordinator.syncForegroundMode(
                ListenSessionModeState(bvid = "BV1", cid = 10L, audioOnly = true, loopMode = 2, autoPlayNext = true),
            )
            val pagesSelected = mutableListOf<Long>()
            val openedItems = mutableListOf<com.aritxonly.bdfun.core.model.video.VideoItem>()
            val nav = env.navigator(onPage = { pagesSelected += it.cid }, onOpen = { openedItems += it; true })

            assertTrue(env.coordinator.stepForeground(1, listenCurrentMediaFromDetail(d1, "BV1", 10L), nav))
            assertEquals(listOf(11L), pagesSelected)

            env.coordinator.syncForegroundMode(env.coordinator.modeState.value.copy(cid = 11L))
            assertTrue(env.coordinator.stepForeground(1, listenCurrentMediaFromDetail(d1, "BV1", 11L), nav))
            assertEquals("BV2", openedItems.single().bvid)
            assertEquals(VideoStartPosition(), openedItems.single().extras.startPosition)
            assertEquals(1, env.queue.state.value.index)
            assertTrue(env.session.consumeNextEntryAudioOnly())

            // 前台：系统媒体队列点选第 3 首直达 BV3
            val media2 = listenCurrentMediaFromDetail(d2, "BV2", 20L)
            val projected = env.coordinator.projectMediaQueue(media2, d2.pages)
            assertTrue(env.coordinator.selectForegroundQueueIndex(2, media2, d2.pages, nav, projected))
            assertEquals("BV3", openedItems.last().bvid)
            assertEquals(2, env.queue.state.value.index)

            // 后台 Floating Disc：在队尾 BV3 按下一曲（ListLoop 回绕至队首 BV1），再按队列下标点选第 2 首（BV2）
            val player = FakePlaybackController()
            env.coordinator.syncForegroundMode(
                ListenSessionModeState(bvid = "BV3", cid = 30L, audioOnly = true, loopMode = 2, autoPlayNext = true),
            )
            env.coordinator.updateActiveMedia("BV3", d3, 30L, qualityId = 64)
            env.session.adopt(player)
            env.coordinator.enterDetached(player, "BV3")

            val wrapped = env.coordinator.skipDetached(player, delta = 1)
            assertNotNull(wrapped)
            assertEquals("BV1", wrapped!!.detail.bvid)
            assertEquals(0, env.queue.state.value.index)

            val jumped = env.coordinator.selectDetachedQueueItem(player, index = 1)
            assertNotNull(jumped)
            assertEquals("BV2", jumped!!.detail.bvid)
            assertEquals(1, env.queue.state.value.index)

            // 稳定键校验：陈旧曲目标识在队列已被替换后拒绝误跳
            val staleDecision = resolveQueueIndexDecision(
                index = 0,
                projected = projected,
                media = media2,
                pages = d2.pages,
                queueState = env.queue.state.value,
                expectedTrackKey = ListenTrackKey("BV_DELETED", 999L),
            )
            assertFalse(staleDecision == com.aritxonly.bdfun.core.domain.ListenTrackDecision.PlayEpisode(
                VideoEpisode("", 0, 0, "", "", 0),
            ))
            assertNull(env.loader.loadDecision(d2, 20L, staleDecision, BackgroundLoadContext(64, "auto", "")))
            assertEquals(1, env.queue.state.value.index)
        } finally {
            env.close()
        }
    }

    @Test
    fun nonOwningOrDetachedForegroundSyncCannotClobberActiveModeOrEndTracking() = runBlocking {
        val env = ContinuationTestHarness()
        try {
            val d1 = env.registerDetail("BV_A", cid = 10L)
            val d2 = env.registerDetail("BV_B", cid = 20L)
            env.registerDetail("BV_C", cid = 30L)
            env.queue.set(
                listOf(env.videoItem("BV_A", 10L), env.videoItem("BV_B", 20L), env.videoItem("BV_C", 30L)),
                "BV_B",
            )
            val playerA = FakePlaybackController()
            val playerB = FakePlaybackController()
            env.session.attach("ownerB", playerB)
            env.coordinator.syncForegroundMode(
                ListenSessionModeState(bvid = "BV_B", cid = 20L, audioOnly = true, loopMode = 2, autoPlayNext = true),
                playerB,
            )

            // 栈底已暂停的页面 A 因全局流变化被唤醒时，不能覆盖 B 的 modeState 或触发播完续播
            assertFalse(
                env.coordinator.syncForegroundMode(
                    ListenSessionModeState(bvid = "BV_A", cid = 10L, audioOnly = false, loopMode = 0, autoPlayNext = false),
                    playerA,
                ),
            )
            assertEquals("BV_B", env.coordinator.modeState.value.bvid)
            assertEquals(2, env.coordinator.modeState.value.loopMode)

            playerA.publish(PlaybackSnapshot(phase = PlaybackPhase.Ended, ended = true, playWhenReady = true))
            var openedFromStale = false
            val staleEnd = env.coordinator.handleForegroundTrackEnd(
                playerA,
                listenCurrentMediaFromDetail(d1, "BV_A", 10L),
                env.navigator(onOpen = { openedFromStale = true; true }),
            )
            assertEquals(ListenEndOutcome.NotEnded, staleEnd)
            assertFalse(openedFromStale)

            // 交棒进入后台 Floating Disc 后，未完全销毁的前台实例同样不能覆写 modeState 或重置 end-tracking
            env.coordinator.updateActiveMedia("BV_B", d2, 20L, qualityId = 64)
            env.session.adopt(playerB)
            env.coordinator.enterDetached(playerB, "BV_B")
            assertFalse(
                env.coordinator.syncForegroundMode(
                    ListenSessionModeState(bvid = "BV_A", cid = 10L, audioOnly = false, loopMode = 0, autoPlayNext = false),
                    playerB,
                ),
            )
            assertEquals("BV_B", env.coordinator.modeState.value.bvid)
            assertTrue(env.coordinator.modeState.value.audioOnly)
        } finally {
            env.close()
        }
    }

    @Test
    fun foregroundCrossTrackDetachPreservesAudioAutoPlayOverrideAcrossBothLifecycleOrders() = runBlocking {
        val env = ContinuationTestHarness()
        try {
            env.prefs = env.prefs.copy(autoPlayNext = false, loopMode = 2, defaultSpeed = 1.25f)
            val playerA = FakePlaybackController()
            val playerB = FakePlaybackController()

            // 顺序 1：A 先触发切歌并完成 detach，随后 B 执行 openForegroundSession
            env.coordinator.openForegroundSession("BV1", 101L, fallbackInitialAudioOnly = { true })
            env.coordinator.syncForegroundMode(
                ListenSessionModeState(
                    bvid = "BV1", cid = 101L, audioOnly = true, loopMode = 2,
                    autoPlayNext = false, audioAutoPlayOverride = true, speed = 1.25f,
                ),
                playerA,
            )
            env.session.attach("ownerA", playerA)
            val genA1 = env.coordinator.currentSessionGeneration()
            env.session.setListenListSelection(com.aritxonly.bdfun.core.domain.ListenListSelection.SourceQueue(1L))
            env.session.requestNextEntryAudioOnly()
            env.session.detach("ownerA")
            env.coordinator.onForegroundDetached(genA1)

            val openedB1 = env.coordinator.openForegroundSession(
                "BV2", 202L,
                defaults = ListenForegroundDefaults(speed = 1.25f, autoPlayNext = false, loopMode = 2),
            )
            assertTrue(openedB1.audioOnly)
            assertTrue(openedB1.audioAutoPlayOverride)
            assertFalse(openedB1.autoPlayNext)
            assertEquals(
                com.aritxonly.bdfun.core.domain.ListenListSelection.SourceQueue(1L),
                env.session.state.value.listenListSelection,
            )

            // 顺序 2：B 先在 onCreate 执行 openForegroundSession，随后 A 的 onDispose 才触发滞后 detach
            env.session.attach("ownerB1", playerB)
            val genB1 = env.coordinator.currentSessionGeneration()
            env.session.requestNextEntryAudioOnly()
            val openedC = env.coordinator.openForegroundSession(
                "BV3", 303L,
                defaults = ListenForegroundDefaults(speed = 1.5f, autoPlayNext = false, loopMode = 2),
            )
            assertEquals("BV3", openedC.bvid)
            assertTrue(openedC.audioAutoPlayOverride)

            env.session.detachControllerOnly("ownerB1")
            env.coordinator.onForegroundDetached(genB1)
            assertEquals("BV3", env.coordinator.modeState.value.bvid)
            assertTrue(env.coordinator.modeState.value.audioAutoPlayOverride)
            assertEquals(1.5f, env.coordinator.modeState.value.speed)
        } finally {
            env.close()
        }
    }
}

package com.aritxonly.bdfun.infra.playback

import android.app.PendingIntent
import com.aritxonly.bdfun.core.application.BackgroundPlaybackPort
import com.aritxonly.bdfun.core.application.PlaybackController
import com.aritxonly.bdfun.core.application.PlaybackPhase
import com.aritxonly.bdfun.core.application.PlaybackSnapshot
import com.aritxonly.bdfun.core.application.PlaybackSource
import com.aritxonly.bdfun.core.domain.AUDIO_QUICK_SEEK_STEP_MS
import com.aritxonly.bdfun.core.testing.ManualExecutor
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaybackMediaNotificationCoordinatorTest {

    @Test
    fun serviceLifecycleDefersStopWhileStartingAndStopsCleanlyAfterAttach() {
        val harness = CoordinatorHarness()
        var startCalls = 0
        harness.coordinator.startKeepAliveWith {
            startCalls++
            true
        }
        assertEquals(1, startCalls)
        assertEquals(
            PlaybackMediaNotificationCoordinator.ServiceLifecycle.Starting,
            harness.coordinator.currentServiceLifecycle,
        )

        // Android 12+ 契约：onStartCommand 到达前收到停止请求只转入 Stopping，绝不直接停服务。
        harness.coordinator.stopKeepAlive()
        assertEquals(
            PlaybackMediaNotificationCoordinator.ServiceLifecycle.Stopping,
            harness.coordinator.currentServiceLifecycle,
        )
        assertTrue(harness.platform.events.isEmpty())

        val service = FakeServiceHost()
        val stopRequested = harness.coordinator.attachService(service)
        assertTrue(stopRequested)
        assertEquals(
            PlaybackMediaNotificationCoordinator.ServiceLifecycle.Running,
            harness.coordinator.currentServiceLifecycle,
        )

        // 模拟 onStartCommand 完成 startForeground() 后执行 stopPlaybackForeground -> detachService。
        harness.coordinator.detachService(service)
        assertEquals(
            PlaybackMediaNotificationCoordinator.ServiceLifecycle.Idle,
            harness.coordinator.currentServiceLifecycle,
        )
        harness.executor.drain()
        assertEquals(listOf("releaseSession", "cancel"), harness.platform.events)
    }

    @Test
    fun restartWhilePendingStopReusesInFlightStartOrTriggersFreshStartWhenAttached() {
        val harness = CoordinatorHarness()
        var startCalls = 0
        harness.coordinator.startKeepAliveWith { startCalls++; true }
        harness.coordinator.stopKeepAlive()
        assertEquals(
            PlaybackMediaNotificationCoordinator.ServiceLifecycle.Stopping,
            harness.coordinator.currentServiceLifecycle,
        )

        // Case 1: onStartCommand 仍在排队（service == null），再次请求保活直接复用在途启动。
        harness.coordinator.startKeepAliveWith { startCalls++; true }
        assertEquals(1, startCalls)
        assertEquals(
            PlaybackMediaNotificationCoordinator.ServiceLifecycle.Starting,
            harness.coordinator.currentServiceLifecycle,
        )
        val firstService = FakeServiceHost()
        assertFalse(harness.coordinator.attachService(firstService))
        assertEquals(
            PlaybackMediaNotificationCoordinator.ServiceLifecycle.Running,
            harness.coordinator.currentServiceLifecycle,
        )

        // Case 2: 服务已挂载并在 stopPlaybackForeground 完成 detach 前再次收到启动请求，需发起新启动并保留会话。
        val reentrantService = object : NotificationServiceHost {
            var stopCalls = 0
            override fun onPageAttached() = Unit
            override fun onPageReleased() = Unit
            override fun stopPlaybackForeground() {
                stopCalls++
                harness.coordinator.startKeepAliveWith { startCalls++; true }
                harness.coordinator.detachService(this)
            }
        }
        harness.coordinator.attachService(reentrantService)
        harness.coordinator.stopKeepAlive()
        assertEquals(1, reentrantService.stopCalls)
        assertEquals(2, startCalls)
        assertEquals(
            PlaybackMediaNotificationCoordinator.ServiceLifecycle.Starting,
            harness.coordinator.currentServiceLifecycle,
        )
        harness.executor.drain()
        assertTrue(harness.platform.events.isEmpty())
    }

    @Test
    fun failedStartRollsBackLifecycleToIdleAndReleasesSession() {
        val harness = CoordinatorHarness()
        harness.coordinator.startKeepAliveWith { error("ForegroundServiceStartNotAllowed") }
        assertEquals(
            PlaybackMediaNotificationCoordinator.ServiceLifecycle.Idle,
            harness.coordinator.currentServiceLifecycle,
        )
        harness.executor.drain()
        assertEquals(listOf("releaseSession", "cancel"), harness.platform.events)
    }

    @Test
    fun pageStackLifoHandoffRestoresPreviousOwnerAndIgnoresNonOwnerRelease() {
        val harness = CoordinatorHarness()
        val service = FakeServiceHost()
        harness.coordinator.startKeepAliveWith { true }
        harness.coordinator.attachService(service)

        val pageA = FakePageHost("A")
        val pageB = FakePageHost("B")
        val pageC = FakePageHost("C")

        harness.coordinator.attachPage(pageA)
        assertEquals(1, pageA.acquireCount)
        assertEquals(1, service.pageAttachedCount)
        assertSame(pageA, harness.coordinator.activePage())

        harness.coordinator.attachPage(pageB)
        harness.coordinator.attachPage(pageC)
        assertEquals(1, pageB.acquireCount)
        assertEquals(1, pageC.acquireCount)
        assertEquals(3, service.pageAttachedCount)
        assertSame(pageC, harness.coordinator.activePage())

        val genBeforeMiddleRelease = harness.coordinator.currentNotificationGeneration()
        // 非栈顶旧页销毁不得抢夺控制权、不得推进代次、不得误唤醒后台服务。
        harness.coordinator.releasePage(pageB)
        assertEquals(genBeforeMiddleRelease, harness.coordinator.currentNotificationGeneration())
        assertSame(pageC, harness.coordinator.activePage())
        assertEquals(0, service.pageReleasedCount)

        // 栈顶页退出后按 LIFO 恢复给栈内前一个播放页（Returning To Player）。
        harness.coordinator.releasePage(pageC)
        assertSame(pageA, harness.coordinator.activePage())
        assertEquals(2, pageA.acquireCount)
        assertEquals(0, service.pageReleasedCount)

        // 最后一个播放页退出后交棒给已挂载的后台保活服务（Background Hand-Off）。
        harness.coordinator.releasePage(pageA)
        assertNull(harness.coordinator.activePage())
        assertEquals(1, service.pageReleasedCount)
    }

    @Test
    fun backgroundHandoffSerializesNotificationsAndDropsStalePagePublish() {
        val harness = CoordinatorHarness()
        val page = FakePageHost("VideoPage")
        val service = object : NotificationServiceHost {
            override fun onPageAttached() = Unit
            override fun onPageReleased() {
                val bgGen = harness.coordinator.currentNotificationGeneration()
                harness.coordinator.enqueueNotification(bgGen, { false }, "bg-notification")
            }
            override fun stopPlaybackForeground() = Unit
        }
        harness.coordinator.startKeepAliveWith { true }
        harness.coordinator.attachService(service)
        harness.coordinator.attachPage(page)

        val pageGen = harness.coordinator.currentNotificationGeneration()
        // 模拟页面释放前已入队但尚未被 Binder 线程执行的旧通知。
        harness.coordinator.enqueueNotification(pageGen, { false }, "page-queued-before-release")

        // 页面退出触发 Background Hand-Off：代次递增，后台通知进入同一串行队列。
        harness.coordinator.releasePage(page)
        harness.coordinator.enqueueNotification(pageGen, { false }, "page-late-after-release")

        assertEquals(3, harness.executor.pendingCount)
        harness.executor.drain()
        assertEquals(listOf("notify:bg-notification"), harness.platform.events)
    }

    @Test
    fun serializedQueueOrdersInFlightPageNotificationBeforeBackgroundHandoff() {
        val harness = CoordinatorHarness()
        val page = FakePageHost("VideoPage")
        val service = object : NotificationServiceHost {
            override fun onPageAttached() = Unit
            override fun onPageReleased() {
                val bgGen = harness.coordinator.currentNotificationGeneration()
                harness.coordinator.enqueueNotification(bgGen, { false }, "bg-handoff")
            }
            override fun stopPlaybackForeground() = Unit
        }
        harness.coordinator.startKeepAliveWith { true }
        harness.coordinator.attachService(service)
        harness.coordinator.attachPage(page)

        val pageGen = harness.coordinator.currentNotificationGeneration()
        harness.coordinator.enqueueNotification(pageGen, { false }, "page-playing")
        // 页面通知先在串行执行器落地，随后交棒给后台通知，顺序严格保序且后台通知最终覆盖。
        assertTrue(harness.executor.runNext())
        harness.coordinator.releasePage(page)
        harness.executor.drain()

        assertEquals(listOf("notify:page-playing", "notify:bg-handoff"), harness.platform.events)
    }

    @Test
    fun rapidSessionRestartSkipsStaleCancelWithoutNotificationFlicker() {
        val harness = CoordinatorHarness()
        val pageA = FakePageHost("A")
        harness.coordinator.attachPage(pageA)
        harness.coordinator.enqueueNotification(
            harness.coordinator.currentNotificationGeneration(),
            { false },
            "page-A",
        )
        harness.executor.drain()
        assertEquals(listOf("notify:page-A"), harness.platform.events)

        // pageA 释放将 cancel 排入串行队列，但在执行器消费前 pageB 立即接管。
        harness.coordinator.releasePage(pageA)
        val pageB = FakePageHost("B")
        harness.coordinator.attachPage(pageB)
        harness.coordinator.enqueueNotification(
            harness.coordinator.currentNotificationGeneration(),
            { false },
            "page-B",
        )
        harness.executor.drain()

        assertEquals(
            listOf("notify:page-A", "clearTransport", "releaseSession", "notify:page-B"),
            harness.platform.events,
        )
    }

    @Test
    fun contentIntentOwnerIsolationPreventsStaleServiceDestroyFromClearingActiveProvider() {
        val harness = CoordinatorHarness()
        val owner1 = Any()
        val owner2 = Any()
        var activeTag = "none"
        harness.coordinator.setContentIntentProvider(owner1) { activeTag = "owner1"; null }
        harness.coordinator.setContentIntentProvider(owner2) { activeTag = "owner2"; null }

        harness.coordinator.clearContentIntentProvider(owner1)
        harness.coordinator.refreshSessionActivity()
        assertEquals("owner2", activeTag)

        harness.coordinator.clearContentIntentProvider(owner2)
        activeTag = "cleared"
        harness.coordinator.refreshSessionActivity()
        assertEquals("cleared", activeTag)
    }

    @Test
    fun artworkCacheDeduplicatesLoadsEvictsLruAndClearsWhenIdle() = runBlocking {
        var loadCalls = 0
        val harness = CoordinatorHarness(
            artworkLoader = NotificationArtworkLoader { url ->
                loadCalls++
                CachedArtwork(bitmap = null, data = url.encodeToByteArray())
            },
        )
        val page = FakePageHost("A")
        harness.coordinator.attachPage(page)

        val first = harness.coordinator.resolveArtwork("https://img/cover-1.jpg")
        val second = harness.coordinator.resolveArtwork("https://img/cover-1.jpg")
        assertNotNull(first)
        assertSame(first, second)
        assertSame(first, harness.coordinator.artworkFor("https://img/cover-1.jpg"))
        assertEquals(1, loadCalls)

        for (index in 2..4) {
            harness.coordinator.resolveArtwork("https://img/cover-$index.jpg")
        }
        assertEquals(4, loadCalls)
        // 重新访问 cover-1 将其刷新为最近使用，再插入第 5 张时应淘汰最久未访问的 cover-2。
        assertSame(first, harness.coordinator.resolveArtwork("https://img/cover-1.jpg"))
        assertEquals(4, loadCalls)
        harness.coordinator.resolveArtwork("https://img/cover-5.jpg")
        assertEquals(5, loadCalls)
        assertSame(first, harness.coordinator.artworkFor("https://img/cover-1.jpg"))
        assertNull(harness.coordinator.artworkFor("https://img/cover-2.jpg"))
        assertNotNull(harness.coordinator.artworkFor("https://img/cover-5.jpg"))

        harness.coordinator.releasePage(page)
        assertNull(harness.coordinator.artworkFor("https://img/cover-5.jpg"))
    }

    @Test
    fun unifiedTransportHandlerReplaysAfterEndedIgnoresPauseWhenEndedAndSeeksWithSingleRefresh() {
        val controller = CountingPlaybackController(
            PlaybackSnapshot(
                phase = PlaybackPhase.Ended,
                ready = true,
                playing = false,
                playWhenReady = true,
                ended = true,
                positionMs = 30_000L,
                durationMs = 30_000L,
            ),
        )
        val fgTransport = createForegroundTransportHandler(
            playback = controller,
            skipNext = {},
            skipPrevious = {},
            selectQueue = {},
        )

        // 播完后 playWhenReady 仍为 true：onPause 不得动作，onPlay 与 onToggle 均触发重播。
        fgTransport.onPause()
        assertEquals(0, controller.pauseCalls)
        assertEquals(0, controller.playCalls)

        fgTransport.onPlay()
        assertEquals(1, controller.playCalls)

        fgTransport.onToggle()
        assertEquals(2, controller.playCalls)

        // 验证 seekBy 只调用一次 refresh()，不会双重刷新播放器状态。
        controller.state.value = PlaybackSnapshot(
            phase = PlaybackPhase.Ready,
            ready = true,
            playing = true,
            playWhenReady = true,
            positionMs = 20_000L,
            durationMs = 30_000L,
        )
        controller.refreshCalls = 0
        fgTransport.onSeekBy(AUDIO_QUICK_SEEK_STEP_MS)
        assertEquals(1, controller.refreshCalls)
        assertEquals(30_000L, controller.lastSeekMs)

        // 未知总时长（durationMs == 0L）时快进不应被错误钳回 0L。
        controller.state.value = controller.state.value.copy(positionMs = 5_000L, durationMs = 0L)
        controller.refreshCalls = 0
        fgTransport.onSeekBy(AUDIO_QUICK_SEEK_STEP_MS)
        assertEquals(1, controller.refreshCalls)
        assertEquals(20_000L, controller.lastSeekMs)

        // 后台适配器：Ended 状态下 onPause 不误触 togglePlayPause 重播，onPlay 正常重播。
        var bgToggles = 0
        var bgLastSeek = -1L
        val endedSnap = PlaybackSnapshot(
            phase = PlaybackPhase.Ended,
            ended = true,
            playWhenReady = true,
            positionMs = 10_000L,
            durationMs = 60_000L,
        )
        val bgTransport = createBackgroundTransportHandler(
            object : BackgroundPlaybackPort {
                override val playbackSnapshot get() = endedSnap
                override val title get() = "T"
                override val author get() = "A"
                override val cover get() = ""
                override val playing get() = false
                override val positionMs get() = endedSnap.positionMs
                override val durationMs get() = endedSnap.durationMs
                override fun next() = Unit
                override fun previous() = Unit
                override fun togglePlayPause() { bgToggles++ }
                override fun seekTo(ms: Long) { bgLastSeek = ms }
                override fun exit() = Unit
            },
        )
        bgTransport.onPause()
        assertEquals(0, bgToggles)
        bgTransport.onPlay()
        assertEquals(1, bgToggles)
        bgTransport.onSeekBy(AUDIO_QUICK_SEEK_STEP_MS)
        assertEquals(25_000L, bgLastSeek)
    }

    private class CoordinatorHarness(
        artworkLoader: NotificationArtworkLoader = NotificationArtworkLoader { null },
    ) {
        val executor = ManualExecutor()
        val platform = FakeNotificationPlatformPort()
        val coordinator = PlaybackMediaNotificationCoordinator(
            platform = platform,
            artworkLoader = artworkLoader,
            notificationExecutor = executor,
        )
    }

    private class FakeNotificationPlatformPort : NotificationPlatformPort {
        val events = mutableListOf<String>()

        override fun notify(payload: Any) {
            events += "notify:$payload"
        }

        override fun cancelNotification() {
            events += "cancel"
        }

        override fun clearTransportHandler() {
            events += "clearTransport"
        }

        override fun releaseSessionAndPlayer() {
            events += "releaseSession"
        }

        override fun refreshSessionActivity(contentIntentProvider: (() -> PendingIntent?)?) {
            contentIntentProvider?.invoke()
        }
    }

    private class FakePageHost(private val name: String) : NotificationPageHost {
        var acquireCount = 0
        override fun onAcquireControl() {
            acquireCount++
        }
        override fun toString(): String = "Page($name)"
    }

    private class FakeServiceHost : NotificationServiceHost {
        var pageAttachedCount = 0
        var pageReleasedCount = 0
        var stopForegroundCount = 0
        override fun onPageAttached() { pageAttachedCount++ }
        override fun onPageReleased() { pageReleasedCount++ }
        override fun stopPlaybackForeground() { stopForegroundCount++ }
    }

    private class CountingPlaybackController(initial: PlaybackSnapshot) : PlaybackController {
        override val state = MutableStateFlow(initial)
        var refreshCalls = 0
        var playCalls = 0
        var pauseCalls = 0
        var lastSeekMs: Long? = null

        override fun refresh(): PlaybackSnapshot {
            refreshCalls++
            return state.value
        }

        override fun prepare(source: PlaybackSource) = Unit
        override fun play() { playCalls++ }
        override fun pause() { pauseCalls++ }
        override fun seekTo(positionMs: Long) { lastSeekMs = positionMs }
        override fun setSpeed(speed: Float) = Unit
        override fun acknowledgeEnd() = Unit
        override fun release() = Unit
        override fun addListener(listener: PlaybackController.Listener) = Unit
        override fun removeListener(listener: PlaybackController.Listener) = Unit
    }
}

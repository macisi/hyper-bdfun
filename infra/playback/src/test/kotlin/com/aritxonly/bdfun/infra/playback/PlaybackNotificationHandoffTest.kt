package com.aritxonly.bdfun.infra.playback

import android.app.Notification
import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.session.MediaSession
import android.os.Looper
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import com.aritxonly.bdfun.core.application.BackgroundDiscPlayback
import com.aritxonly.bdfun.core.application.MediaControlsRegistry
import com.aritxonly.bdfun.core.application.MediaQueueEntry
import com.aritxonly.bdfun.core.application.PlaybackController
import com.aritxonly.bdfun.core.application.PlaybackPhase
import com.aritxonly.bdfun.core.application.PlaybackSessionState
import com.aritxonly.bdfun.core.application.PlaybackSnapshot
import com.aritxonly.bdfun.core.application.PlaybackSource
import com.aritxonly.bdfun.core.testing.ManualExecutor
import java.util.concurrent.Executor
import kotlinx.coroutines.flow.MutableStateFlow
import org.json.JSONObject
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ServiceController
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowBuild

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], manifest = Config.NONE)
class PlaybackNotificationHandoffTest {
    @Test fun leavingVideoPageKeepsNotificationAndShareLinkWhenServiceAlreadyRuns() {
        verifyHandoff(startBeforePageRelease = true)
    }

    @Test fun leavingVideoPageKeepsNotificationWhileServiceStartIsPending() {
        verifyHandoff(startBeforePageRelease = false)
    }

    @Test fun mediaSessionServiceExposesSharedSessionAndRoutesTransportCommands() {
        val context = RuntimeEnvironment.getApplication()
        val coordinator = PlaybackMediaNotificationCoordinator(context, Executor(Runnable::run))
        val service = createTestService(coordinator)
        val events = mutableListOf<String>()
        val handler = object : SessionTransportHandler {
            override fun onPlay() { events += "play" }
            override fun onPause() { events += "pause" }
            override fun onSeekTo(positionMs: Long) { events += "seek:$positionMs" }
            override fun onSeekBy(deltaMs: Long) { events += "seekBy:$deltaMs" }
            override fun onSkipToNext() { events += "next" }
            override fun onSkipToPrevious() { events += "prev" }
            override fun onSelectQueueItem(index: Int) { events += "queue:$index" }
            override fun onStop() { events += "stop" }
        }
        try {
            val shared = coordinator.session(context)
            assertTrue(shared in service.get().sessions)
            val player = coordinator.player(context)
            player.setTransportHandler(handler)
            player.play()
            player.pause()
            player.seekTo(12_000L)
            player.seekForward()
            player.seekToNextMediaItem()
            player.seekToPreviousMediaItem()
            player.stop()
            assertEquals(
                listOf("play", "pause", "seek:12000", "seekBy:15000", "next", "prev", "stop"),
                events,
            )
        } finally {
            service.destroy()
            coordinator.close()
        }
    }

    @Test fun reusedServiceAfterStopReRegistersSessionAndRebindsControls() {
        val context = RuntimeEnvironment.getApplication()
        val artworkLoads = mutableListOf<String>()
        val coverBytes = byteArrayOf(7, 8, 9)
        val coordinator = PlaybackMediaNotificationCoordinator(
            platform = AndroidNotificationPlatformAdapter(context),
            artworkLoader = NotificationArtworkLoader { url ->
                artworkLoads += url
                CachedArtwork(bitmap = null, data = coverBytes)
            },
            notificationExecutor = Executor(Runnable::run),
        )
        val service = createTestService(coordinator)
        service.get().coverUrl = "https://example.com/cover.jpg"
        service.get().playbackState.value = PlaybackSessionState(active = true, detached = true)
        try {
            service.get().onStartCommand(Intent(PlaybackForegroundService.ACTION_START), 0, 1)
            shadowOf(Looper.getMainLooper()).idle()
            val firstSession = coordinator.session(context)
            val firstPlayer = coordinator.player(context)
            assertTrue(firstSession in service.get().sessions)
            assertEquals(listOf("https://example.com/cover.jpg"), artworkLoads)
            assertArrayEquals(coverBytes, firstPlayer.currentMediaItem?.mediaMetadata?.artworkData)

            // 模拟后台播放停止但 Service 实例被系统 MediaController 保留未销毁。
            service.get().stopPlaybackForeground()

            // 下次再次启动同一封面后台播放：必须幂等注册新 MediaSession、重绑控制并重新拉取已清空的封面。
            service.get().onStartCommand(Intent(PlaybackForegroundService.ACTION_START), 0, 2)
            shadowOf(Looper.getMainLooper()).idle()
            val secondSession = coordinator.session(context)
            val secondPlayer = coordinator.player(context)
            assertTrue(secondSession in service.get().sessions)
            assertEquals(2, artworkLoads.size)
            assertArrayEquals(coverBytes, secondPlayer.currentMediaItem?.mediaMetadata?.artworkData)

            val before = service.get().toggleCount
            secondPlayer.pause()
            assertEquals(before + 1, service.get().toggleCount)
        } finally {
            service.destroy()
            coordinator.close()
        }
    }

    @Test fun staleNotificationAfterReleaseDoesNotLeaveZombieNotification() {
        ShadowBuild.setManufacturer("Xiaomi")
        val context = RuntimeEnvironment.getApplication()
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.cancelAll()
        val notifications = shadowOf(manager)
        val executor = ManualExecutor()
        val coordinator = PlaybackMediaNotificationCoordinator(context, executor)
        val page = MediaPlaybackSession(
            context = context,
            notifications = coordinator,
            registry = MediaControlsRegistry(),
            actionReceiver = TestReceiver::class.java,
            playback = TestController(),
            title = TestTitle,
            artist = TestAuthor,
            shareUrl = TestShareUrl,
        )
        try {
            executor.drain()
            assertNotNull(notifications.getNotification(PlaybackMediaNotificationCoordinator.NOTIFICATION_ID))
            val staleGen = coordinator.currentNotificationGeneration()
            val staleNotification = page.currentNotification()
            page.release()
            coordinator.publishNotification(context, staleGen, { false }, staleNotification)
            executor.drain()
            assertNull(notifications.getNotification(PlaybackMediaNotificationCoordinator.NOTIFICATION_ID))
        } finally {
            page.release()
            coordinator.close()
            executor.drain()
        }
    }

    private fun verifyHandoff(startBeforePageRelease: Boolean) {
        ShadowBuild.setManufacturer("Xiaomi")
        val context = RuntimeEnvironment.getApplication()
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.cancelAll()
        val notifications = shadowOf(manager)
        val executor = ManualExecutor()
        val coordinator = PlaybackMediaNotificationCoordinator(context, executor)
        val page = MediaPlaybackSession(
            context = context,
            notifications = coordinator,
            registry = MediaControlsRegistry(),
            actionReceiver = TestReceiver::class.java,
            playback = TestController(),
            title = TestTitle,
            artist = TestAuthor,
            shareUrl = TestShareUrl,
        )
        val service = createTestService(coordinator)
        fun startService() = service.get().onStartCommand(Intent(PlaybackForegroundService.ACTION_START), 0, 1)
        try {
            executor.drain()
            val before = notifications.getNotification(PlaybackMediaNotificationCoordinator.NOTIFICATION_ID)
            assertNotNull(before)
            assertShareUrl(before!!)
            assertTrue(coordinator.reserveServiceStart())
            if (startBeforePageRelease) {
                startService()
                executor.drain()
            }

            service.get().playbackState.value = PlaybackSessionState(active = true, detached = true)
            page.release()
            executor.drain()
            if (!startBeforePageRelease) {
                assertNotNull(notifications.getNotification(PlaybackMediaNotificationCoordinator.NOTIFICATION_ID))
                startService()
                executor.drain()
            }

            val published = notifications.getNotification(PlaybackMediaNotificationCoordinator.NOTIFICATION_ID)
                ?: shadowOf(service.get()).lastForegroundNotification
            assertNotNull(published)
            assertEquals(5, published.actions.size)
            assertEquals(before.channelId, published.channelId)
            val token = before.extras.getParcelable(Notification.EXTRA_MEDIA_SESSION, MediaSession.Token::class.java)
            assertNotNull(token)
            assertEquals(
                token,
                published.extras.getParcelable(Notification.EXTRA_MEDIA_SESSION, MediaSession.Token::class.java),
            )
            assertShareUrl(published)
            assertNull(notifications.getNotification(4401))
        } finally {
            page.release()
            service.destroy()
            coordinator.close()
            executor.drain()
        }
    }

    private fun assertShareUrl(notification: Notification) {
        val payload = JSONObject(notification.extras.getString("miui.focus.param.media").orEmpty())
        val share = payload.getJSONObject("param_v2").getJSONObject("param_island").getJSONObject("shareData")
        assertEquals(TestTitle, share.getString("title"))
        assertEquals(TestShareUrl, share.getString("shareContent"))
    }

    class TestReceiver : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) = Unit
    }

    @Test fun backgroundNotificationRewindAndForwardSeekBy15Seconds() {
        val context = RuntimeEnvironment.getApplication()
        val coordinator = PlaybackMediaNotificationCoordinator(context, Executor(Runnable::run))
        val service = createTestService(coordinator)
        try {
            service.get().playbackState.value = PlaybackSessionState(active = true, detached = true)
            service.get().onStartCommand(Intent(PlaybackForegroundService.ACTION_START), 0, 1)
            service.get().onStartCommand(Intent(PlaybackForegroundService.ACTION_REWIND), 0, 2)
            assertEquals(0L, service.get().lastSeekTargetMs)
            service.get().onStartCommand(Intent(PlaybackForegroundService.ACTION_FORWARD), 0, 3)
            assertEquals(15_000L, service.get().lastSeekTargetMs)
        } finally {
            service.destroy()
            coordinator.close()
        }
    }

    @Test fun sessionPlayerAdapterRoutesSkipToNextPreviousAndPlayAfterEnded() {
        val adapter = SessionPlayerAdapter(Looper.getMainLooper())
        val events = mutableListOf<String>()
        adapter.setTransportHandler(object : SessionTransportHandler {
            override fun onPlay() { events += "play" }
            override fun onPause() = Unit
            override fun onSeekTo(positionMs: Long) { events += "seek:$positionMs" }
            override fun onSeekBy(deltaMs: Long) = Unit
            override fun onSkipToNext() { events += "next" }
            override fun onSkipToPrevious() { events += "prev" }
            override fun onSelectQueueItem(index: Int) = Unit
            override fun onStop() = Unit
        })
        val entries = listOf(MediaQueueEntry("b1:1", "Track 1"), MediaQueueEntry("b2:2", "Track 2"))
        adapter.updateQueue(entries, currentIndex = 0)
        adapter.seekToPrevious()
        adapter.seekToPreviousMediaItem()
        adapter.updateQueue(entries, currentIndex = 1)
        adapter.seekToNext()
        adapter.seekToNextMediaItem()

        adapter.updatePlayback(
            PlaybackSnapshot(phase = PlaybackPhase.Ended, ended = true, playWhenReady = true, durationMs = 30_000L),
        )
        shadowOf(Looper.getMainLooper()).idle()
        adapter.seekToDefaultPosition()
        assertEquals(listOf("prev", "prev", "next", "next", "play"), events)
    }

    @Test fun sessionPlayerAdapterPublishesArtworkDataToMediaMetadata() {
        val adapter = SessionPlayerAdapter(Looper.getMainLooper())
        adapter.updateMediaMetadata(SessionMediaMetadata(title = "T", artist = "A"))
        shadowOf(Looper.getMainLooper()).idle()
        assertNull(adapter.currentMediaItem?.mediaMetadata?.artworkData)

        val bytes = byteArrayOf(1, 2, 3, 4)
        adapter.updateMediaMetadata(SessionMediaMetadata(title = "T", artist = "A", artworkData = bytes))
        shadowOf(Looper.getMainLooper()).idle()
        val metadata = adapter.currentMediaItem?.mediaMetadata
        assertNotNull(metadata)
        assertArrayEquals(bytes, metadata?.artworkData)
        assertEquals(MediaMetadata.PICTURE_TYPE_FRONT_COVER, metadata?.artworkDataType)
    }

    @Test fun mediaPlaybackSessionUsesCustomNextAndPreviousCallbacksAtBoundaries() {
        val context = RuntimeEnvironment.getApplication()
        val coordinator = PlaybackMediaNotificationCoordinator(context, Executor(Runnable::run))
        val events = mutableListOf<String>()
        val page = MediaPlaybackSession(
            context = context,
            notifications = coordinator,
            registry = MediaControlsRegistry(),
            actionReceiver = TestReceiver::class.java,
            playback = TestController(),
            title = TestTitle,
            artist = TestAuthor,
            callbacks = MediaSessionQueueCallbacks(
                onNext = { events += "custom-next" },
                onPrevious = { events += "custom-prev" },
            ),
        )
        try {
            page.updateQueue(listOf(MediaQueueEntry("b1:1", "Track 1")), currentIndex = 0)
            page.previous()
            page.next()
            assertEquals(listOf("custom-prev", "custom-next"), events)
        } finally {
            page.release()
            coordinator.close()
        }
    }

    @Test fun sessionConnectAcceptsDefaultPlayerCommandsAndQuickSeekActions() {
        val context = RuntimeEnvironment.getApplication()
        val coordinator = PlaybackMediaNotificationCoordinator(context, Executor(Runnable::run))
        val service = createTestService(coordinator)
        try {
            val shared = coordinator.session(context)
            val result = AndroidNotificationPlatformAdapter.acceptControllerConnection(shared)
            assertTrue(result.isAccepted)
            assertTrue(result.availablePlayerCommands.contains(Player.COMMAND_PLAY_PAUSE))
            assertTrue(result.availablePlayerCommands.contains(Player.COMMAND_SEEK_TO_NEXT))
            assertTrue(result.availablePlayerCommands.contains(Player.COMMAND_SEEK_TO_PREVIOUS))
            assertTrue(result.availablePlayerCommands.contains(Player.COMMAND_GET_TIMELINE))
            val actions = result.availableSessionCommands.commands.map { it.customAction }
            assertTrue(COMMAND_REWIND_15S in actions)
            assertTrue(COMMAND_FORWARD_15S in actions)
        } finally {
            service.destroy()
            coordinator.close()
        }
    }

    @Test fun stopWhileStartPendingDefersStopAndStillCallsStartForeground() {
        val context = RuntimeEnvironment.getApplication()
        val coordinator = PlaybackMediaNotificationCoordinator(context, Executor(Runnable::run))
        val service = createTestService(coordinator)
        try {
            assertTrue(coordinator.reserveServiceStart())
            coordinator.stopKeepAlive()
            service.get().playbackState.value = PlaybackSessionState(active = false, detached = false)
            service.get().onStartCommand(Intent(PlaybackForegroundService.ACTION_START), 0, 1)
            assertTrue(shadowOf(service.get()).isForegroundStopped)
            assertTrue(shadowOf(service.get()).isStoppedBySelf)
        } finally {
            service.destroy()
            coordinator.close()
        }
    }

    @Test fun actionStopBeforeForegroundStillCallsStartForegroundBeforeStopping() {
        val context = RuntimeEnvironment.getApplication()
        val coordinator = PlaybackMediaNotificationCoordinator(context, Executor(Runnable::run))
        val service = createTestService(coordinator)
        try {
            service.get().playbackState.value = PlaybackSessionState(active = false, detached = false)
            assertTrue(coordinator.reserveServiceStart())
            service.get().onStartCommand(Intent(PlaybackForegroundService.ACTION_STOP), 0, 1)
            assertTrue(shadowOf(service.get()).isForegroundStopped)
            assertTrue(shadowOf(service.get()).isStoppedBySelf)
        } finally {
            service.destroy()
            coordinator.close()
        }
    }

    @Test fun restartWhilePendingStopReusesInFlightServiceStart() {
        val context = RuntimeEnvironment.getApplication()
        val coordinator = PlaybackMediaNotificationCoordinator(context, Executor(Runnable::run))
        val service = createTestService(coordinator)
        try {
            assertTrue(coordinator.reserveServiceStart())
            coordinator.stopKeepAlive()
            assertFalse(coordinator.reserveServiceStart())
            assertFalse(coordinator.attachService(service.get()))
        } finally {
            service.destroy()
            coordinator.close()
        }
    }

    private fun createTestService(
        coordinator: PlaybackMediaNotificationCoordinator,
    ): ServiceController<TestService> =
        Robolectric.buildService(TestService::class.java)
            .also { it.get().notifications = coordinator }
            .create()

    class TestService : PlaybackForegroundService() {
        public override lateinit var notifications: PlaybackMediaNotificationCoordinator
        val playbackState = MutableStateFlow(PlaybackSessionState(active = true))
        var coverUrl: String = ""
        var lastSeekTargetMs: Long? = null
        var toggleCount = 0
        override val playback: BackgroundDiscPlayback = object : BackgroundDiscPlayback {
            override val state = playbackState
            override val video = null
            override val playbackSnapshot get() = Playing
            override val title get() = TestTitle
            override val author get() = TestAuthor
            override val cover get() = coverUrl
            override val shareUrl get() = TestShareUrl
            override val playing get() = Playing.playing
            override val positionMs get() = Playing.positionMs
            override val durationMs get() = Playing.durationMs
            override fun next() = Unit
            override fun previous() = Unit
            override fun togglePlayPause() { toggleCount++ }
            override fun seekTo(ms: Long) { lastSeekTargetMs = ms }
            override fun exit() = Unit
            override fun boostStart() = Unit
            override fun boostEnd() = Unit
        }
    }

    private class TestController : PlaybackController {
        override val state = MutableStateFlow(Playing)
        override fun refresh() = state.value
        override fun prepare(source: PlaybackSource) = Unit
        override fun play() = Unit
        override fun pause() = Unit
        override fun seekTo(positionMs: Long) = Unit
        override fun setSpeed(speed: Float) = Unit
        override fun acknowledgeEnd() = Unit
        override fun release() = Unit
        override fun addListener(listener: PlaybackController.Listener) = Unit
        override fun removeListener(listener: PlaybackController.Listener) = Unit
    }

    companion object {
        private const val TestTitle = "测试视频"
        private const val TestAuthor = "测试作者"
        private const val TestShareUrl = "https://www.bilibili.com/video/BV1test"
        private val Playing = PlaybackSnapshot(
            phase = PlaybackPhase.Ready,
            ready = true,
            playing = true,
            playWhenReady = true,
            durationMs = 30_000,
        )
    }
}

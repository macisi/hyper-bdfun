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
import org.junit.Assert.assertArrayEquals
import com.aritxonly.bdfun.core.application.BackgroundDiscPlayback
import com.aritxonly.bdfun.core.application.MediaControlsRegistry
import com.aritxonly.bdfun.core.application.MediaQueueEntry
import com.aritxonly.bdfun.core.application.PlaybackController
import com.aritxonly.bdfun.core.application.PlaybackPhase
import com.aritxonly.bdfun.core.application.PlaybackSessionState
import com.aritxonly.bdfun.core.application.PlaybackSnapshot
import com.aritxonly.bdfun.core.application.PlaybackSource
import kotlinx.coroutines.flow.MutableStateFlow
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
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
        val service = Robolectric.buildService(TestService::class.java).create()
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
            val shared = PlaybackNotificationArbiter.session(context)
            assertTrue(shared in service.get().sessions)
            val player = PlaybackNotificationArbiter.player(context)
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
            PlaybackNotificationArbiter.player(context).setTransportHandler(null)
            PlaybackNotificationArbiter.resetServiceStateForTest(context)
            service.destroy()
        }
    }

    @Test fun reusedServiceAfterStopReRegistersSessionAndRebindsControls() {
        val context = RuntimeEnvironment.getApplication()
        val service = Robolectric.buildService(TestService::class.java).create()
        service.get().playbackState.value = PlaybackSessionState(active = true, detached = true)
        try {
            service.get().onStartCommand(Intent(PlaybackForegroundService.ACTION_START), 0, 1)
            val firstSession = PlaybackNotificationArbiter.session(context)
            assertTrue(firstSession in service.get().sessions)

            // 模拟后台播放停止但 Service 实例被系统 MediaController 保留未销毁。
            service.get().stopPlaybackForeground()

            // 下次再次启动后台播放：必须幂等注册新 MediaSession 并重新绑定 transportHandler。
            service.get().onStartCommand(Intent(PlaybackForegroundService.ACTION_START), 0, 2)
            val secondSession = PlaybackNotificationArbiter.session(context)
            val secondPlayer = PlaybackNotificationArbiter.player(context)
            assertTrue(secondSession in service.get().sessions)

            val before = service.get().toggleCount
            secondPlayer.pause()
            assertEquals(before + 1, service.get().toggleCount)
        } finally {
            PlaybackNotificationArbiter.resetServiceStateForTest(context)
            service.destroy()
        }
    }

    @Test fun staleNotificationAfterReleaseDoesNotLeaveZombieNotification() {
        ShadowBuild.setManufacturer("Xiaomi")
        val context = RuntimeEnvironment.getApplication()
        val notifications = shadowOf(context.getSystemService(NotificationManager::class.java))
        val page = MediaPlaybackSession(
            context, MediaControlsRegistry(), TestReceiver::class.java,
            TestController(), TestTitle, TestAuthor, shareUrl = TestShareUrl,
        )
        try {
            val staleGen = PlaybackNotificationArbiter.currentNotificationGeneration()
            val staleNotification = page.currentNotification()
            page.release()
            PlaybackNotificationArbiter.postNotification(context, staleGen, { false }, staleNotification)
            PlaybackNotificationArbiter.resetServiceStateForTest(context)
            assertNull(notifications.getNotification(PlaybackNotificationArbiter.NOTIFICATION_ID))
        } finally {
            page.release()
            PlaybackNotificationArbiter.resetServiceStateForTest(context)
        }
    }

    private fun verifyHandoff(startBeforePageRelease: Boolean) {
        ShadowBuild.setManufacturer("Xiaomi")
        val context = RuntimeEnvironment.getApplication()
        val notifications = shadowOf(context.getSystemService(NotificationManager::class.java))
        val page = MediaPlaybackSession(context, MediaControlsRegistry(), TestReceiver::class.java,
            TestController(), TestTitle, TestAuthor, shareUrl = TestShareUrl)
        val service = Robolectric.buildService(TestService::class.java).create()
        fun startService() = service.get().onStartCommand(Intent(PlaybackForegroundService.ACTION_START), 0, 1)
        fun awaitNotification(): Notification {
            val deadline = System.currentTimeMillis() + 2_000
            while (System.currentTimeMillis() < deadline) {
                notifications.getNotification(PlaybackNotificationArbiter.NOTIFICATION_ID)?.let { return it }
                Thread.sleep(10)
            }
            return notifications.getNotification(PlaybackNotificationArbiter.NOTIFICATION_ID)
                ?: error("通知未发布")
        }
        try {
            val before = awaitNotification()
            assertNotNull(before)
            assertShareUrl(before)
            assertTrue(PlaybackNotificationArbiter.reserveServiceStart())
            if (startBeforePageRelease) startService()

            service.get().playbackState.value = PlaybackSessionState(active = true, detached = true)
            page.release()
            if (!startBeforePageRelease) {
                assertNotNull(awaitNotification())
                startService()
            }

            val foreground = shadowOf(service.get()).lastForegroundNotification
            val published = if (startBeforePageRelease) {
                notifications.getNotification(PlaybackNotificationArbiter.NOTIFICATION_ID)
            } else {
                foreground
            }
            assertEquals(5, published.actions.size)
            assertEquals(before.channelId, published.channelId)
            val token = before.extras.getParcelable(Notification.EXTRA_MEDIA_SESSION, MediaSession.Token::class.java)
            assertNotNull(token)
            assertEquals(token,
                published.extras.getParcelable(Notification.EXTRA_MEDIA_SESSION, MediaSession.Token::class.java))
            assertShareUrl(published)
            assertNull(notifications.getNotification(4401))
        } finally {
            page.release()
            PlaybackNotificationArbiter.resetServiceStateForTest(context)
            service.destroy()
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
        val service = Robolectric.buildService(TestService::class.java).create()
        try {
            service.get().playbackState.value = PlaybackSessionState(active = true, detached = true)
            service.get().onStartCommand(Intent(PlaybackForegroundService.ACTION_START), 0, 1)
            service.get().onStartCommand(Intent(PlaybackForegroundService.ACTION_REWIND), 0, 2)
            assertEquals(0L, service.get().lastSeekTargetMs)
            service.get().onStartCommand(Intent(PlaybackForegroundService.ACTION_FORWARD), 0, 3)
            assertEquals(15_000L, service.get().lastSeekTargetMs)
        } finally {
            PlaybackNotificationArbiter.resetServiceStateForTest(context)
            service.destroy()
        }
    }

    @Test fun sessionPlayerAdapterRoutesSkipToNextAndPreviousAtQueueBoundaries() {
        val adapter = SessionPlayerAdapter(Looper.getMainLooper())
        val events = mutableListOf<String>()
        adapter.setTransportHandler(object : SessionTransportHandler {
            override fun onPlay() = Unit
            override fun onPause() = Unit
            override fun onSeekTo(positionMs: Long) = Unit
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
        assertEquals(listOf("prev", "prev", "next", "next"), events)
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
        val events = mutableListOf<String>()
        val page = MediaPlaybackSession(
            context = context,
            registry = MediaControlsRegistry(),
            actionReceiver = TestReceiver::class.java,
            playback = TestController(),
            title = TestTitle,
            artist = TestAuthor,
            onNext = { events += "custom-next" },
            onPrevious = { events += "custom-prev" },
        )
        try {
            page.updateQueue(listOf(MediaQueueEntry("b1:1", "Track 1")), currentIndex = 0)
            page.previous()
            page.next()
            assertEquals(listOf("custom-prev", "custom-next"), events)
        } finally {
            page.release()
        }
    }

    @Test fun sessionConnectAcceptsDefaultPlayerCommandsAndQuickSeekActions() {
        val context = RuntimeEnvironment.getApplication()
        val service = Robolectric.buildService(TestService::class.java).create()
        try {
            val shared = PlaybackNotificationArbiter.session(context)
            val result = PlaybackNotificationArbiter.acceptControllerConnection(shared)
            assertTrue(result.isAccepted)
            assertTrue(result.availablePlayerCommands.contains(Player.COMMAND_PLAY_PAUSE))
            assertTrue(result.availablePlayerCommands.contains(Player.COMMAND_SEEK_TO_NEXT))
            assertTrue(result.availablePlayerCommands.contains(Player.COMMAND_SEEK_TO_PREVIOUS))
            assertTrue(result.availablePlayerCommands.contains(Player.COMMAND_GET_TIMELINE))
            val actions = result.availableSessionCommands.commands.map { it.customAction }
            assertTrue("com.aritxonly.bdfun.MEDIA_COMMAND_REWIND_15S" in actions)
            assertTrue("com.aritxonly.bdfun.MEDIA_COMMAND_FORWARD_15S" in actions)
        } finally {
            PlaybackNotificationArbiter.resetServiceStateForTest(context)
            service.destroy()
        }
    }

    @Test fun stopWhileStartPendingDefersStopAndStillCallsStartForeground() {
        val context = RuntimeEnvironment.getApplication()
        val service = Robolectric.buildService(TestService::class.java).create()
        try {
            assertTrue(PlaybackNotificationArbiter.reserveServiceStart())
            // 不得在 onStartCommand 到达前返回 true 触发 ctx.stopService()
            assertEquals(false, PlaybackNotificationArbiter.stopService(context))
            service.get().playbackState.value = PlaybackSessionState(active = false, detached = false)
            service.get().onStartCommand(Intent(PlaybackForegroundService.ACTION_START), 0, 1)
            assertTrue(shadowOf(service.get()).isForegroundStopped)
            assertTrue(shadowOf(service.get()).isStoppedBySelf)
        } finally {
            PlaybackNotificationArbiter.resetServiceStateForTest(context)
            service.destroy()
        }
    }

    @Test fun actionStopBeforeForegroundStillCallsStartForegroundBeforeStopping() {
        val context = RuntimeEnvironment.getApplication()
        val service = Robolectric.buildService(TestService::class.java).create()
        try {
            service.get().playbackState.value = PlaybackSessionState(active = false, detached = false)
            assertTrue(PlaybackNotificationArbiter.reserveServiceStart())
            service.get().onStartCommand(Intent(PlaybackForegroundService.ACTION_STOP), 0, 1)
            assertTrue(shadowOf(service.get()).isForegroundStopped)
            assertTrue(shadowOf(service.get()).isStoppedBySelf)
        } finally {
            PlaybackNotificationArbiter.resetServiceStateForTest(context)
            service.destroy()
        }
    }

    @Test fun restartWhilePendingStopReusesInFlightServiceStart() {
        val context = RuntimeEnvironment.getApplication()
        val service = Robolectric.buildService(TestService::class.java).create()
        try {
            assertTrue(PlaybackNotificationArbiter.reserveServiceStart())
            assertEquals(false, PlaybackNotificationArbiter.stopService(context))
            assertEquals(false, PlaybackNotificationArbiter.reserveServiceStart())
            assertEquals(false, PlaybackNotificationArbiter.attachService(service.get()))
        } finally {
            PlaybackNotificationArbiter.resetServiceStateForTest(context)
            service.destroy()
        }
    }

    class TestService : PlaybackForegroundService() {
        val playbackState = MutableStateFlow(PlaybackSessionState(active = true))
        var lastSeekTargetMs: Long? = null
        var toggleCount = 0
        override val playback: BackgroundDiscPlayback = object : BackgroundDiscPlayback {
            override val state = playbackState
            override val video = null
            override val playbackSnapshot get() = Playing
            override val title get() = TestTitle
            override val author get() = TestAuthor
            override val cover get() = ""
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
        private val Playing = PlaybackSnapshot(phase = PlaybackPhase.Ready, ready = true,
            playing = true, playWhenReady = true, durationMs = 30_000)
    }
}

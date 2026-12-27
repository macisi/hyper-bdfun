package com.aritxonly.bdfun.playback

import android.Manifest
import android.app.Notification
import android.app.NotificationManager
import com.aritxonly.bdfun.core.application.LiveSessionInfo
import com.aritxonly.bdfun.core.application.PlaybackSessionState
import com.aritxonly.bdfun.core.application.PlaybackSnapshot
import com.aritxonly.bdfun.core.model.video.VideoItem
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], manifest = Config.NONE)
class HyperLiveUpdateNotifierTest {
    @Test
    fun backgroundLivePlaybackDoesNotPostDuplicateListenVideoCapsule() {
        val app = RuntimeEnvironment.getApplication()
        Shadows.shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        val manager = app.getSystemService(NotificationManager::class.java)
        val notifier = HyperLiveUpdateNotifier(app)

        notifier.onAudioOnlyChanged(true)
        notifier.onPlaybackSessionChanged(
            PlaybackSessionState(
                active = true,
                detached = true,
                live = LiveSessionInfo(roomId = 12345L),
                title = "测试直播间",
                author = "测试主播",
                playback = PlaybackSnapshot(playing = true, playWhenReady = true),
            ),
        )

        val shadowManager = Shadows.shadowOf(manager)
        assertNull(shadowManager.getNotification(HyperLiveUpdateNotifier.PLAYBACK_CAPSULE_NOTIFICATION_ID))
    }

    @Test
    fun backgroundVideoAudioOnlyDoesNotPostDuplicateCapsuleAndCancelsStaleOne() {
        val app = RuntimeEnvironment.getApplication()
        Shadows.shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        val manager = app.getSystemService(NotificationManager::class.java)
        @Suppress("DEPRECATION")
        val stale = Notification.Builder(app).setContentTitle("听视频播放中").build()
        manager.notify(HyperLiveUpdateNotifier.PLAYBACK_CAPSULE_NOTIFICATION_ID, stale)

        val notifier = HyperLiveUpdateNotifier(app)
        notifier.onAudioOnlyChanged(true)
        notifier.onPlaybackSessionChanged(
            PlaybackSessionState(
                active = true,
                detached = true,
                video = VideoItem(
                    bvid = "BV1xx411c7mD",
                    aid = 1001L,
                    title = "测试视频",
                    cover = "",
                    ownerName = "测试作者",
                    ownerFace = "",
                    ownerMid = 2002L,
                    play = 0L,
                    danmaku = 0L,
                    duration = 60,
                    pubdate = 0L,
                ),
                title = "测试视频",
                playback = PlaybackSnapshot(playing = true, playWhenReady = true, durationMs = 60_000L),
            ),
        )

        val shadowManager = Shadows.shadowOf(manager)
        assertNull(shadowManager.getNotification(HyperLiveUpdateNotifier.PLAYBACK_CAPSULE_NOTIFICATION_ID))
    }

    @Test
    fun followedUpLiveAlertsRemainActive() {
        val app = RuntimeEnvironment.getApplication()
        Shadows.shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        val manager = app.getSystemService(NotificationManager::class.java)
        val notifier = HyperLiveUpdateNotifier(app)

        notifier.onLiveFollowedUps(
            listOf(LiveFollowAlert(roomId = 7788L, name = "主播甲", title = "夜间杂谈")),
        )

        val shadowManager = Shadows.shadowOf(manager)
        assertNotNull(shadowManager.getNotification(HyperLiveUpdateNotifier.LIVE_ALERT_NOTIFICATION_ID))
    }
}

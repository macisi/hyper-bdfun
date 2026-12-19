package com.aritxonly.bdfun.infra.playback

import android.app.Notification
import android.content.Context
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowBuild

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], manifest = Config.NONE)
class HyperLiveUpdatesTest {
    @Test fun cacheLiveUpdateSpecComputesSegmentsAndCriticalText() {
        val spec = HyperLiveUpdates.buildCacheLiveUpdateSpec(
            channelId = "video_cache",
            notificationId = 4301,
            summaryText = "2 个视频 · 45%",
            percent = 45,
            activeCount = 2,
            totalTasks = 3,
            smallIconRes = android.R.drawable.stat_sys_download,
        )
        assertEquals(HyperLiveUpdateKind.VIDEO_CACHE_PROGRESS, spec.kind)
        assertEquals("45%", spec.shortCriticalText)
        assertEquals(45, spec.progressPercent)
        assertEquals(3, spec.styleSpec.segments.size)
        assertEquals(100, spec.styleSpec.segments.sumOf { it.length })
        assertEquals(1, spec.styleSpec.points.size)
        assertEquals(45, spec.styleSpec.points.first().position)
    }

    @Test fun followedUpLiveSpecFormatsSingleAndMultiLive() {
        val single = HyperLiveUpdates.buildFollowedUpLiveSpec(
            channelId = "live_follow_reminder",
            notificationId = 4302,
            streamerName = "某UP主",
            roomTitle = "晚上好一起玩",
            liveCount = 1,
            smallIconRes = android.R.drawable.stat_notify_more,
        )
        assertEquals("某UP主 开播了", single.title)
        assertEquals("晚上好一起玩", single.content)
        assertFalse(single.ongoing)

        val multi = HyperLiveUpdates.buildFollowedUpLiveSpec(
            channelId = "live_follow_reminder",
            notificationId = 4302,
            streamerName = "某UP主",
            roomTitle = "",
            liveCount = 3,
            smallIconRes = android.R.drawable.stat_notify_more,
        )
        assertEquals("某UP主 等 3 位主播开播了", multi.title)
        assertEquals("点击进入直播间观看", multi.content)
    }

    @Test fun episodeAudioLiveSpecTracksMultiPAndAudioOnly() {
        val spec = HyperLiveUpdates.buildEpisodeAudioLiveSpec(
            channelId = "playback_live_capsule",
            notificationId = 4303,
            videoTitle = "深度解析 HyperOS",
            episodeIndex = 1,
            episodeCount = 4,
            audioOnly = true,
            playing = true,
            progressPercent = 62,
            smallIconRes = android.R.drawable.ic_media_play,
        )
        assertEquals("听视频 · P2/4", spec.title)
        assertEquals("P2/4 听", spec.shortCriticalText)
        assertEquals(4, spec.styleSpec.segments.size)
        assertEquals(100, spec.styleSpec.segments.sumOf { it.length })
        assertTrue(spec.ongoing)
    }

    @Test fun buildNotificationOnSdk33UsesCompatFallbackWithoutError() {
        ShadowBuild.setManufacturer("Xiaomi")
        val context = RuntimeEnvironment.getApplication()
        val spec = HyperLiveUpdates.buildCacheLiveUpdateSpec(
            channelId = "video_cache",
            notificationId = 4301,
            summaryText = "测试视频 · 70%",
            percent = 70,
            activeCount = 1,
            totalTasks = 1,
            smallIconRes = android.R.drawable.stat_sys_download,
        )
        val notification = HyperLiveUpdates.buildNotification(context, spec, sdkInt = 33)
        assertEquals("正在缓存视频", notification.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString())
        assertEquals("测试视频 · 70%", notification.extras.getCharSequence(Notification.EXTRA_TEXT)?.toString())
        assertEquals(70, notification.extras.getInt(Notification.EXTRA_PROGRESS))
        val focusRaw = notification.extras.getString("miui.focus.param")
        assertNotNull(focusRaw)
        val islandInfo = JSONObject(focusRaw!!).getJSONObject("param_v2")
            .getJSONObject("param_island")
            .getJSONObject("islandInfo")
        assertEquals("70%", islandInfo.getString("highlight"))
        assertEquals(70, islandInfo.getInt("progress"))
    }

    @Test fun buildNotificationOnSdk36DispatchesToPromotedAdapter() {
        val context = RuntimeEnvironment.getApplication()
        val spec = HyperLiveUpdates.buildEpisodeAudioLiveSpec(
            channelId = "playback_live_capsule",
            notificationId = 4303,
            videoTitle = "视频标题",
            episodeIndex = 0,
            episodeCount = 2,
            audioOnly = false,
            playing = true,
            progressPercent = 50,
            smallIconRes = android.R.drawable.ic_media_play,
        )
        var captured: HyperLiveUpdateSpec? = null
        val adapter = object : LiveUpdatePlatformAdapter {
            override fun buildPromotedNotification(context: Context, spec: HyperLiveUpdateSpec): Notification {
                captured = spec
                return Notification.Builder(context, spec.channelId)
                    .setSmallIcon(spec.smallIconRes)
                    .setContentTitle(spec.title)
                    .build()
            }
        }
        val built = HyperLiveUpdates.buildNotification(context, spec, sdkInt = 36, adapter = adapter)
        assertEquals(spec, captured)
        assertEquals("分P连播 · P1/2", built.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString())
    }

    @Test fun canPostPromotedNotificationsReturnsFalseBelowApi36() {
        val context = RuntimeEnvironment.getApplication()
        assertFalse(HyperLiveUpdates.canPostPromotedNotifications(context, sdkInt = 33))
        assertFalse(HyperLiveUpdates.canPostPromotedNotifications(context, sdkInt = 35))
    }
}

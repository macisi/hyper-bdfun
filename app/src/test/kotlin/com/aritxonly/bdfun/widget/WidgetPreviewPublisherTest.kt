package com.aritxonly.bdfun.widget

import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], manifest = Config.NONE)
class WidgetPreviewPublisherTest {
    @Test
    fun publishIsSafeNoOpBelowApi35() {
        val context = RuntimeEnvironment.getApplication()
        publishAllWidgetPreviews(context)
        publishWidgetPreviewsAsync(context)
    }

    @Test
    fun buildsAllSixPreviewRemoteViewsWithEmptyAndPopulatedCaches() {
        val context = RuntimeEnvironment.getApplication()
        val live = listOf(LiveFollowerWidgetEntry(roomId = 1001L, mid = 2001L, name = "测试主播", title = "开播啦"))
        val resume = listOf(
            ResumeWidgetEntry(
                bvid = "BV1xx411c7mD",
                aid = 10L,
                title = "测试视频",
                author = "测试作者",
                progressSec = 95,
                durationSec = 300,
                isWatchLater = true,
            ),
        )
        val special = SpecialUpSnapshot(
            mid = 2001L,
            name = "测试UP主",
            latestBvid = "BV1xx411c7mD",
            latestTitle = "最新投稿标题",
            updatedAtMs = 1_700_000_000_000L,
        )

        assertNotNull(buildLiveFollowersPreview(context, emptyList(), 0L, compact = false))
        assertNotNull(buildLiveFollowersPreview(context, live, 1_700_000_000_000L, compact = true))
        assertNotNull(buildWatchLaterPreview(context, emptyList(), 0L, compact = false))
        assertNotNull(buildWatchLaterPreview(context, resume, 1_700_000_000_000L, compact = true))
        assertNotNull(buildSpecialUpPreview(context, null, compact = false))
        assertNotNull(buildSpecialUpPreview(context, special, compact = true))
    }
}

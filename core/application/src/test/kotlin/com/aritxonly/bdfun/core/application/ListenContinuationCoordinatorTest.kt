package com.aritxonly.bdfun.core.application

import com.aritxonly.bdfun.core.common.AppError
import com.aritxonly.bdfun.core.common.Outcome
import com.aritxonly.bdfun.core.domain.ListenCollectionLoadStatus
import com.aritxonly.bdfun.core.domain.ListenListSelection
import com.aritxonly.bdfun.core.domain.ListenPlayMode
import com.aritxonly.bdfun.core.domain.ListenTrackDecision
import com.aritxonly.bdfun.core.domain.PlaybackQueueLaunchMode
import com.aritxonly.bdfun.core.domain.PlaybackQueueOrigin
import com.aritxonly.bdfun.core.domain.SleepTimerMode
import com.aritxonly.bdfun.core.domain.VideoPlaybackRepository
import com.aritxonly.bdfun.core.domain.VideoRepository
import com.aritxonly.bdfun.core.domain.VideoStreamRequest
import com.aritxonly.bdfun.core.domain.listenCurrentMediaFromDetail
import com.aritxonly.bdfun.core.model.video.DanmakuItem
import com.aritxonly.bdfun.core.model.video.PlayInfo
import com.aritxonly.bdfun.core.model.video.VideoDetail
import com.aritxonly.bdfun.core.model.video.VideoDetailCounts
import com.aritxonly.bdfun.core.model.video.VideoDetailInfo
import com.aritxonly.bdfun.core.model.video.VideoDetailOwner
import com.aritxonly.bdfun.core.model.video.VideoEpisode
import com.aritxonly.bdfun.core.model.video.VideoItem
import com.aritxonly.bdfun.core.model.video.VideoPage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ListenContinuationCoordinatorTest {

    @Test
    fun foregroundToBackgroundHandOffDetachedTrackEndAndReclaimRoundTrip() = runBlocking {
        val env = ContinuationTestHarness()
        try {
            val d1 = env.registerDetail("BV1", cid = 101L)
            env.registerDetail("BV2", cid = 202L)
            env.queue.set(
                list = listOf(env.videoItem("BV1", 101L), env.videoItem("BV2", 202L)),
                bvid = "BV1",
                collectionTitle = "歌单",
                autoContinue = true,
                sourceLabel = "收藏夹",
                origin = PlaybackQueueOrigin.Playlist,
                launchMode = PlaybackQueueLaunchMode.ExplicitList,
            )
            env.prefs = env.prefs.copy(autoPlayNext = false, loopMode = 0, defaultSpeed = 1.5f)
            val player = FakePlaybackController()
            env.session.attach(Any(), player)

            val opened = env.coordinator.openForegroundSession("BV1", 101L, fallbackInitialAudioOnly = { true })
            assertEquals(1.5f, opened.speed)
            assertEquals(ListenPlayMode.SinglePlay, env.coordinator.currentListenPlayMode())
            assertEquals(ListenPlayMode.SingleLoop, env.coordinator.cycleListenPlayMode())
            assertEquals(ListenPlayMode.ListLoop, env.coordinator.cycleListenPlayMode())
            env.session.setListenListSelection(ListenListSelection.SourceQueue(env.queue.generation()))
            env.coordinator.updateActiveMedia("BV1", d1, 101L, qualityId = 80)

            // Background Hand-Off：无需经由 HandedOffPlaybackState 拷贝听视频模式
            env.session.adopt(player)
            env.coordinator.enterDetached(player, "BV1", scope = env.scope)
            assertTrue(env.coordinator.matchesDetachedVideo("BV1"))

            // 后台 Floating Disc 曲目自然结束 -> 自动推进到 BV2 并保持 1.5x 与 ListLoop
            player.publish(player.state.value.copy(phase = PlaybackPhase.Ended, ended = true, playing = false))
            assertEquals("BV2", env.session.state.value.video?.bvid)
            assertEquals(1, env.queue.state.value.index)
            assertEquals("BV2:202", player.preparedSources.last().mediaKey)
            assertEquals(1.5f, player.preparedSources.last().speed)
            assertTrue(env.coordinator.matchesDetachedVideo("BV2"))

            // 点按唱片无损回收至前台 Player Page：模式、倍速与列表选择原地保留
            val reclaimed = env.coordinator.reclaimToForeground("BV2", player)
            assertNotNull(reclaimed)
            val resumed = env.coordinator.openForegroundSession("BV2", 202L, reclaimed = true)
            assertTrue(resumed.audioOnly)
            assertEquals(2, resumed.loopMode)
            assertTrue(resumed.audioAutoPlayOverride)
            assertEquals(1.5f, resumed.speed)
            assertEquals(ListenPlayMode.ListLoop, env.coordinator.currentListenPlayMode())
            assertEquals(listOf(Triple(true, false, false)), player.audioModeCalls)
        } finally {
            env.close()
        }
    }

    @Test
    fun sleepTimerAndSingleLoopFollowUnifiedPriorityInForegroundAndDetached() = runBlocking {
        val env = ContinuationTestHarness()
        try {
            val parts = listOf(VideoPage(10L, 1, "P1", 60), VideoPage(11L, 2, "P2", 60))
            val multi = env.registerDetail("BV_MULTI", cid = 10L, pages = parts)
            val player = FakePlaybackController()
            env.session.attach(Any(), player)
            env.session.setSleepTimerListener { env.toasts += it }

            // 前台：播完当前这首（AfterCurrentTrack）在 P1 不停播，切 P2；在 P2 触发停播且优先于单集循环
            env.coordinator.syncForegroundMode(
                ListenSessionModeState(bvid = "BV_MULTI", cid = 10L, audioOnly = true, loopMode = 1, autoPlayNext = true),
            )
            env.session.setSleepTimerMode(SleepTimerMode.AfterCurrentTrack)
            player.publish(PlaybackSnapshot(phase = PlaybackPhase.Ended, ended = true, playWhenReady = true))
            val selectedPages = mutableListOf<Long>()
            val nav = env.navigator(onPage = { selectedPages += it.cid })

            // P1 有下一分 P，AfterCurrentTrack 不拦截，按 loopMode == 1 单曲循环重播
            val p1End = env.coordinator.handleForegroundTrackEnd(
                player, listenCurrentMediaFromDetail(multi, "BV_MULTI", 10L), nav,
            )
            assertEquals(ListenEndOutcome.RepeatedSingle, p1End)
            assertFalse(player.state.value.ended)

            // 切到最后一分 P（P2）播完：AfterCurrentTrack 优先于 loopMode == 1 停播且仅 pause 一次
            player.commands.clear()
            env.coordinator.syncForegroundMode(env.coordinator.modeState.value.copy(cid = 11L))
            player.publish(PlaybackSnapshot(phase = PlaybackPhase.Ended, ended = true, playWhenReady = true))
            val p2End = env.coordinator.handleForegroundTrackEnd(
                player, listenCurrentMediaFromDetail(multi, "BV_MULTI", 11L), nav,
            )
            assertEquals(ListenEndOutcome.StoppedBySleepTimer, p2End)
            assertEquals(listOf("pause"), player.commands)
            assertFalse(env.coordinator.willContinueOnEnd(ended = true, listenCurrentMediaFromDetail(multi, "BV_MULTI", 11L)))
            assertTrue(env.toasts.any { it.contains("定时关闭生效") })

            // 后台 Floating Disc：单曲循环（loopMode == 1）连续多次播完均能正常重播，开启睡眠定时后由睡眠定时优先停播
            env.coordinator.updateActiveMedia("BV_MULTI", multi, 10L, qualityId = 64)
            env.session.adopt(player)
            env.coordinator.enterDetached(player, "BV_MULTI")
            repeat(2) {
                player.commands.clear()
                player.publish(PlaybackSnapshot(phase = PlaybackPhase.Ended, ended = true, playWhenReady = true))
                assertEquals(ListenEndOutcome.RepeatedSingle, env.coordinator.handleDetachedTrackEnd(player))
                assertEquals(listOf("seek", "play"), player.commands)
                assertFalse(player.state.value.ended)
            }

            env.session.setSleepTimerMode(SleepTimerMode.AfterCurrentPart)
            player.commands.clear()
            player.publish(PlaybackSnapshot(phase = PlaybackPhase.Ended, ended = true, playWhenReady = true))
            val detachedEnd = env.coordinator.handleDetachedTrackEnd(player)
            assertEquals(ListenEndOutcome.StoppedBySleepTimer, detachedEnd)
            assertEquals(listOf("pause"), player.commands)
            assertTrue(player.preparedSources.isEmpty())
        } finally {
            env.close()
        }
    }

    @Test
    fun detachedCollectionReloadRetryToastAndReactiveWaitRecoveryMatchForeground() = runBlocking {
        val env = ContinuationTestHarness()
        try {
            val ep1 = VideoEpisode(bvid = "BV_C1", aid = 1L, cid = 101L, title = "Ep1", cover = "", duration = 60)
            val ep2 = VideoEpisode(bvid = "BV_C2", aid = 2L, cid = 202L, title = "Ep2", cover = "", duration = 60)
            val staleDetail = env.buildDetail("BV_C1", 101L, episodes = listOf(
                VideoEpisode(bvid = "BV_OTHER", aid = 9L, cid = 909L, title = "Old", cover = "", duration = 60),
                ep2,
            ), seasonId = 77L)
            val freshDetail = env.buildDetail("BV_C1", 101L, episodes = listOf(ep1, ep2), seasonId = 77L)
            env.registerDetail("BV_C2", cid = 202L)

            val player = FakePlaybackController()
            env.session.attach(Any(), player)
            env.session.setListenListSelection(ListenListSelection.NativeCollection("ugc:77", "合集"))
            env.coordinator.syncForegroundMode(
                ListenSessionModeState(bvid = "BV_C1", cid = 101L, audioOnly = true, loopMode = 2, autoPlayNext = true),
            )

            // 1) 合集信息加载失败 -> StopWithCollectionRetry：暂停 playWhenReady 且仅弹一次提示（不静默丢弃）
            env.failDetails += "BV_C1"
            env.coordinator.updateActiveMedia("BV_C1", detail = null, cid = 101L, qualityId = 64)
            env.session.adopt(player)
            env.coordinator.enterDetached(player, "BV_C1", scope = env.scope)
            player.publish(PlaybackSnapshot(phase = PlaybackPhase.Ended, ended = true, playWhenReady = true))
            assertFalse(player.state.value.playWhenReady)
            assertEquals(listOf(COLLECTION_LOAD_FAILED_TOAST), env.toasts)

            // 2) 重试恢复合集详情后（仍处于 ended=true），后台自动唤醒并走 ReloadCollection -> 切到 Ep2
            env.failDetails.clear()
            env.details["BV_C1"] = freshDetail
            env.coordinator.updateActiveMedia("BV_C1", staleDetail, cid = 101L, qualityId = 64)
            assertEquals("BV_C2:202", player.preparedSources.last().mediaKey)
            assertEquals("BV_C2", env.session.state.value.video?.bvid)
        } finally {
            env.close()
        }
    }

    @Test
    fun detachedWaitForQueueWakesUpWhenPaginationAppendsNextTrack() = runBlocking {
        val env = ContinuationTestHarness()
        try {
            val d1 = env.registerDetail("BV_Q1", cid = 11L)
            env.registerDetail("BV_Q2", cid = 22L)
            env.queue.set(listOf(env.videoItem("BV_Q1", 11L)), "BV_Q1")
            val gen = env.queue.generation()
            env.queue.setLoadingMore(gen, true)

            val player = FakePlaybackController()
            env.coordinator.syncForegroundMode(
                ListenSessionModeState(bvid = "BV_Q1", cid = 11L, audioOnly = true, loopMode = 0, autoPlayNext = true),
            )
            env.coordinator.updateActiveMedia("BV_Q1", d1, 11L, qualityId = 64)
            env.session.adopt(player)
            env.coordinator.enterDetached(player, "BV_Q1", scope = env.scope)

            player.publish(PlaybackSnapshot(phase = PlaybackPhase.Ended, ended = true, playWhenReady = true))
            assertTrue(player.preparedSources.isEmpty())

            // 分页追加完成后自动继续播放 BV_Q2
            env.queue.replaceItems(gen, listOf(env.videoItem("BV_Q1", 11L), env.videoItem("BV_Q2", 22L)))
            env.queue.setLoadingMore(gen, false)
            assertEquals("BV_Q2:22", player.preparedSources.single().mediaKey)
            assertEquals(1, env.queue.state.value.index)
        } finally {
            env.close()
        }
    }
}

internal class ContinuationTestHarness {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
    val session = PlaybackSessionStateHolder(scope)
    val queue = PlaybackQueueStateHolder()
    val details = mutableMapOf<String, VideoDetail>()
    val failDetails = mutableSetOf<String>()
    val streamRequests = mutableListOf<VideoStreamRequest>()
    val preloads = mutableListOf<Pair<String, PlaybackSource>>()
    val toasts = mutableListOf<String>()
    var prefs = ListenStreamPreferences(wifiQuality = 80, cellularQuality = 32, userAgent = "test-ua")

    private val videos = object : VideoRepository {
        override suspend fun videoDetail(bvid: String): Outcome<VideoDetail> {
            if (bvid in failDetails) return Outcome.Failure(AppError.Network("detail failed"))
            val detail = details[bvid] ?: return Outcome.Failure(AppError.Network("missing $bvid"))
            return Outcome.Success(detail)
        }
        override suspend fun related(bvid: String): Outcome<List<VideoItem>> = Outcome.Success(emptyList())
    }

    private val playback = object : VideoPlaybackRepository {
        override suspend fun playInfo(request: VideoStreamRequest): Outcome<PlayInfo> {
            streamRequests += request
            val url = "https://cdn.example/${request.detail.bvid}/${request.cid}/q${request.quality}.m4s"
            return Outcome.Success(PlayInfo(emptyList(), url, url, request.durationSec * 1000L, emptyList()))
        }
        override suspend fun danmaku(cid: Long, durationSec: Int): Outcome<List<DanmakuItem>> = Outcome.Success(emptyList())
        override suspend fun resumePosition(detail: VideoDetail): Outcome<Long> = Outcome.Success(0L)
    }

    val loader = BackgroundQueueLoader(videos, playback, queue) { prefs.defaultQuality() }
    val coordinator = ListenContinuationCoordinator(
        session = session,
        queue = queue,
        loader = loader,
        preferences = { prefs },
        preloadSink = { key, src -> preloads += key to src },
        onToast = { toasts += it },
    )

    fun videoItem(bvid: String, cid: Long = 10L) =
        VideoItem(bvid, 1L, "title-$bvid", "", "UP", "", 7L, 0, 0, 60, 0)

    fun buildDetail(
        bvid: String,
        cid: Long,
        pages: List<VideoPage> = listOf(VideoPage(cid, 1, "P1", 60)),
        episodes: List<VideoEpisode> = emptyList(),
        seasonId: Long = 0L,
    ) = VideoDetail(
        bvid = bvid, aid = 1L, title = "title-$bvid", cover = "cover-$bvid", desc = "",
        owner = VideoDetailOwner("UP", "", 7L, ""),
        counts = VideoDetailCounts(0, 0, 0, 0, 0, 0, 0),
        info = VideoDetailInfo(
            pubdate = 0, duration = 60, cid = cid, tname = "",
            pages = pages, episodes = episodes, ugcSeasonId = seasonId,
            seasonTitle = if (seasonId > 0L) "测试合集" else "",
        ),
    )

    fun registerDetail(
        bvid: String,
        cid: Long,
        pages: List<VideoPage> = listOf(VideoPage(cid, 1, "P1", 60)),
        episodes: List<VideoEpisode> = emptyList(),
        seasonId: Long = 0L,
    ): VideoDetail = buildDetail(bvid, cid, pages, episodes, seasonId).also { details[bvid] = it }

    fun navigator(
        onPage: (VideoPage) -> Unit = {},
        onOpen: (VideoItem) -> Boolean = { true },
        onReload: () -> Unit = {},
    ) = object : ForegroundTrackNavigator {
        override fun selectPage(page: VideoPage) = onPage(page)
        override fun openVideo(item: VideoItem): Boolean = onOpen(item)
        override fun reloadDetail() = onReload()
    }

    fun close() {
        coordinator.clearAll()
        scope.cancel()
    }
}

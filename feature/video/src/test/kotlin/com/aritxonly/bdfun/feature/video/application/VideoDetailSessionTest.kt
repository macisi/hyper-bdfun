package com.aritxonly.bdfun.feature.video.application

import com.aritxonly.bdfun.core.common.AppError
import com.aritxonly.bdfun.core.common.Outcome
import com.aritxonly.bdfun.core.model.video.DanmakuItem
import com.aritxonly.bdfun.core.model.video.PlayInfo
import com.aritxonly.bdfun.core.model.video.SubtitleTrack
import com.aritxonly.bdfun.core.model.video.VideoEpisode
import com.aritxonly.bdfun.core.model.video.VideoPage
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VideoDetailSessionTest {
    private suspend fun awaitUntil(timeoutMs: Long = 2_000L, check: () -> Boolean) {
        withTimeout(timeoutMs) {
            while (!check()) kotlinx.coroutines.yield()
        }
    }

    @Test fun offlineAndMemoryCacheSkipNetworkWhileNetworkPopulatesCache() = runBlocking {
        // 1a. Offline skips network
        val offlineEnv = SessionTestEnv().apply {
            downloads.items["BV1off" to 10L] = testCachedVideo("BV1off", 10L)
        }
        val offlineSession = offlineEnv.createSession(VideoDetailLaunchRequest(testVideoItem("BV1off", 1L, 10L)), this)
        offlineSession.start()
        awaitUntil { offlineSession.state.value.read.playInfo != null }
        assertEquals(0, offlineEnv.videos.detailCalls)
        assertEquals(0, offlineEnv.playback.playInfoCalls)
        offlineSession.close()

        // 1b. Memory cache skips network, restores danmakuCid and offers cloud resume
        val memEnv = SessionTestEnv()
        val cachedDetail = testDetail("BV1mem", 2L, 20L, pages = listOf(VideoPage(20L, 1, "P1", 120), VideoPage(21L, 2, "P2", 90)))
        val cachedPlay = PlayInfo(listOf(testQuality(80)), "audio", null, 120_000L, listOf(80))
        val cachedDanmaku = listOf(DanmakuItem(1000L, 1, 0xFFFFFF, 1f, "缓存弹幕", id = 1L))
        memEnv.playback.resumeHandler = { Outcome.Success(42_000L) }
        memEnv.cache.scope().putVideo("BV1mem", VideoCacheEntry(cachedDetail, cachedPlay, cachedDanmaku, emptyList(), playbackCid = 21L))
        val memSession = memEnv.createSession(VideoDetailLaunchRequest(testVideoItem("BV1mem", 2L, 21L)), this)
        memSession.start()
        awaitUntil { memSession.state.value.selection.resumePositionMs == 42_000L }
        assertEquals(0, memEnv.videos.detailCalls)
        assertEquals(0, memEnv.playback.playInfoCalls)
        assertEquals(21L, memSession.state.value.read.danmakuCid)
        memSession.close()

        // 1c. Network load populates memory cache & related cache
        val netEnv = SessionTestEnv().apply {
            val netDetail = testDetail("BV1net", 3L, 30L)
            videos.detailsByBvid = { Outcome.Success(netDetail) }
            videos.relatedByBvid = { Outcome.Success(listOf(testVideoItem("BV1rel", 4L, 40L))) }
            playback.playInfoHandler = { Outcome.Success(PlayInfo(listOf(testQuality(80)), "a", null, 120_000L, listOf(80))) }
        }
        val netSession = netEnv.createSession(VideoDetailLaunchRequest(testVideoItem("BV1net", 3L, 30L)), this)
        netSession.start()
        awaitUntil { memEntry(netEnv, "BV1net") != null && netEnv.cache.scope().related("BV1net")?.isNotEmpty() == true }
        assertEquals(1, netEnv.videos.detailCalls)
        assertEquals(1, netEnv.playback.playInfoCalls)
        netSession.close()
    }

    private fun memEntry(env: SessionTestEnv, bvid: String) = env.cache.scope().video(bvid)

    @Test fun liveInteractionWritesThroughToReadCache() = runBlocking {
        val env = SessionTestEnv().apply {
            val detail = testDetail("BV1like", 10L, 100L)
            videos.detailsByBvid = { Outcome.Success(detail) }
            playback.playInfoHandler = { Outcome.Success(PlayInfo(listOf(testQuality(80)), "a", null, 60_000L, listOf(80))) }
        }
        val session = env.createSession(VideoDetailLaunchRequest(testVideoItem("BV1like", 10L, 100L)), this)
        session.start()
        awaitUntil { memEntry(env, "BV1like") != null }
        session.toggleLike()
        awaitUntil { memEntry(env, "BV1like")?.detail?.interaction?.liked == true }
        assertEquals(21L, memEntry(env, "BV1like")?.detail?.counts?.like)
        session.close()
    }

    @Test fun portraitPreloadAdoptAutoSelectsSubtitlesAndSkipsDuplicateMetadata() = runBlocking {
        val env = SessionTestEnv().apply {
            val detail = testDetail("BV1port", 11L, 111L)
            settings = VideoDetailSessionSettings(subtitlesEnabled = true)
            videos.detailsByBvid = { Outcome.Success(detail) }
            playback.playInfoHandler = { Outcome.Success(PlayInfo(listOf(testQuality(64)), "a", null, 60_000L, listOf(64))) }
            metadata.subtitlesHandler = { _, _ -> Outcome.Success(listOf(SubtitleTrack("zh-CN", "中文", "https://sub/zh"))) }
        }
        val portrait = env.factory.portraitSession(testVideoItem("BV1port", 11L, 111L), this)
        portrait.preloadPortrait(64, "avc", "base", loggedIn = true) {}
        assertEquals(1, env.metadata.tagsCalls)
        assertEquals(1, env.metadata.relationCalls)
        assertEquals(1, env.metadata.onlineCalls)
        assertEquals(1, env.metadata.subtitlesCalls)

        assertTrue(portrait.matchesPortraitPreload(testVideoItem("BV1port", 11L, 111L), 64))
        portrait.adoptIntoHost(VideoDetailLaunchRequest(testVideoItem("BV1port", 11L, 111L), 64), env.dependencies(), this)
        portrait.start()
        awaitUntil { portrait.state.value.metadata.selectedSubtitle?.id == "zh-CN" && memEntry(env, "BV1port") != null }
        assertEquals(1, env.metadata.tagsCalls)
        assertEquals(1, env.metadata.relationCalls)
        assertEquals(1, env.metadata.onlineCalls)
        assertEquals(1, env.metadata.subtitlesCalls)
        portrait.close()
    }

    @Test fun portraitPreloadSkipsTagsForSyntheticNonBvId() = runBlocking {
        val env = SessionTestEnv().apply {
            val detail = testDetail("PGC123", 12L, 121L)
            videos.detailsByBvid = { Outcome.Success(detail) }
            playback.playInfoHandler = { Outcome.Success(PlayInfo(listOf(testQuality(64)), "a", null, 60_000L, listOf(64))) }
        }
        val portrait = env.factory.portraitSession(testVideoItem("PGC123", 12L, 121L), this)
        portrait.preloadPortrait(64, "avc", "base", loggedIn = false) {}
        assertEquals(0, env.metadata.tagsCalls)
        portrait.close()
    }

    @Test fun lateAuthorRelationCannotOverwriteLiveFollowToggle() = runBlocking {
        val relationGate = CompletableDeferred<Unit>()
        val relationStarted = CompletableDeferred<Unit>()
        val env = SessionTestEnv().apply {
            videos.detailsByBvid = { Outcome.Success(testDetail("BV1rel", 12L, 120L)) }
            playback.playInfoHandler = { Outcome.Success(PlayInfo(listOf(testQuality(80)), "a", null, 60_000L, listOf(80))) }
            metadata.relationHandler = {
                relationStarted.complete(Unit)
                relationGate.await()
                Outcome.Success(0)
            }
        }
        val session = env.createSession(VideoDetailLaunchRequest(testVideoItem("BV1rel", 12L, 120L)), this)
        session.start()
        relationStarted.await()
        session.toggleFollow()
        awaitUntil { session.state.value.interaction.followed }
        relationGate.complete(Unit)
        awaitUntil { session.state.value.metaReady }
        assertTrue(session.state.value.interaction.followed)
        session.close()
    }

    @Test fun metaReadyFallsBackAt175msWhenAuthorHangs() = runBlocking {
        val capturedDelay = CompletableDeferred<Long>()
        val env = SessionTestEnv().apply {
            videos.detailsByBvid = { Outcome.Success(testDetail("BV1slow", 13L, 130L)) }
            playback.playInfoHandler = { Outcome.Success(PlayInfo(listOf(testQuality(80)), "a", null, 60_000L, listOf(80))) }
            metadata.relationHandler = { kotlinx.coroutines.awaitCancellation() }
            metaDelay = { ms -> capturedDelay.complete(ms) }
        }
        val session = env.createSession(VideoDetailLaunchRequest(testVideoItem("BV1slow", 13L, 130L)), this)
        session.start()
        awaitUntil { session.state.value.metaReady }
        assertEquals(175L, capturedDelay.await())
        session.close()
    }

    @Test fun mismatchedPlayInfoCidIsMaskedAndAutoQualityLocksPerPart() = runBlocking {
        val env = SessionTestEnv().apply {
            kbps = 5_000
            val detail = testDetail(
                bvid = "BV1qual",
                aid = 14L,
                cid = 140L,
                pages = listOf(VideoPage(140L, 1, "P1", 60), VideoPage(141L, 2, "P2", 60)),
            )
            videos.detailsByBvid = { Outcome.Success(detail) }
            playback.playInfoHandler = { req ->
                val list = listOf(testQuality(16), testQuality(32), testQuality(64), testQuality(80))
                Outcome.Success(PlayInfo(list, "a", null, 60_000L, listOf(80, 64, 32, 16)))
            }
        }
        val session = env.createSession(VideoDetailLaunchRequest(testVideoItem("BV1qual", 14L, 140L), defaultQuality = 0), this)
        session.start()
        awaitUntil { session.state.value.quality != null }
        val firstAuto = session.state.value.quality?.id
        assertEquals(64, firstAuto)

        // Mismatched playInfoCid hides stale stream
        session.detailHolder.restore(
            testDetail("BV1qual", 14L, 140L, pages = listOf(VideoPage(140L, 1, "P1", 60), VideoPage(141L, 2, "P2", 60))),
            PlayInfo(listOf(testQuality(80)), "a", null, 60_000L, listOf(80)),
            emptyList(),
            emptyList(),
            playInfoCid = 999L,
        )
        awaitUntil { session.state.value.read.playInfo == null }

        // Restore cid 140L and confirm lock holds under bandwidth spike, then re-evaluates on P2 (cid=141L)
        session.detailHolder.restore(
            testDetail("BV1qual", 14L, 140L, pages = listOf(VideoPage(140L, 1, "P1", 60), VideoPage(141L, 2, "P2", 60))),
            PlayInfo(listOf(testQuality(16), testQuality(32), testQuality(64), testQuality(80)), "a", null, 60_000L, listOf(80)),
            emptyList(),
            emptyList(),
            playInfoCid = 140L,
        )
        awaitUntil { session.state.value.read.playInfo != null }
        env.kbps = 500
        session.detailHolder.restore(
            testDetail("BV1qual", 14L, 140L, pages = listOf(VideoPage(140L, 1, "P1", 60), VideoPage(141L, 2, "P2", 60))),
            PlayInfo(listOf(testQuality(16), testQuality(32), testQuality(64), testQuality(80)), "b", null, 60_000L, listOf(80)),
            emptyList(),
            emptyList(),
            playInfoCid = 140L,
        )
        awaitUntil { session.state.value.read.playInfo?.audioUrl == "b" }
        assertEquals(64, session.state.value.quality?.id)

        session.switchPage(VideoPage(141L, 2, "P2", 60))
        awaitUntil { session.currentCid == 141L && session.state.value.quality?.id == 16 }
        session.close()
    }

    @Test fun switchPageCoversUgcSuccessAndPgcFailureRollback() = runBlocking {
        val env = SessionTestEnv().apply {
            val ep1 = VideoEpisode(bvid = "BV1ep1", aid = 20L, cid = 201L, title = "EP1", cover = "", duration = 60, epId = 501L)
            val ep2 = VideoEpisode(bvid = "BV1ep2", aid = 21L, cid = 202L, title = "EP2", cover = "", duration = 60, epId = 502L)
            val d1 = testDetail("BV1ep1", 20L, 201L, episodes = listOf(ep1, ep2))
            val d2 = testDetail("BV1ep2", 21L, 202L, episodes = listOf(ep1, ep2))
            videos.detailsByBvid = { bvid ->
                if (bvid == "BV1ep1") Outcome.Success(d1) else Outcome.Success(d2)
            }
            videos.relatedByBvid = { bvid -> Outcome.Success(listOf(testVideoItem("rel-$bvid", 99L, 999L))) }
            playback.playInfoHandler = { Outcome.Success(PlayInfo(listOf(testQuality(80)), "a", null, 60_000L, listOf(80))) }
        }
        val effects = mutableListOf<VideoDetailSessionEffect>()
        val session = env.createSession(VideoDetailLaunchRequest(testVideoItem("BV1ep1", 20L, 201L)), this)
        val collectJob = launch { session.effects.collect { effects += it } }
        session.start()
        awaitUntil { session.currentCid == 201L && session.state.value.read.playInfo != null }

        session.switchPage(VideoPage(202L, 2, "EP2", 60))
        awaitUntil { session.currentBvid == "BV1ep2" && VideoDetailSessionEffect.ResetPlaybackProgress in effects }
        assertNotNull(env.cache.scope().related("BV1ep2"))

        // PGC failure rollback sets failedSwitchPage + ShowToast
        val pgcEnv = SessionTestEnv().apply {
            val p1 = VideoEpisode(bvid = "BV1p1", aid = 30L, cid = 301L, title = "第1话", cover = "", duration = 60, epId = 601L)
            val p2 = VideoEpisode(bvid = "BV1p2", aid = 31L, cid = 302L, title = "第2话", cover = "", duration = 60, epId = 602L)
            val pd1 = testDetail("BV1p1", 30L, 301L, episodes = listOf(p1, p2), epId = 601L, seasonId = 700L)
            videos.pgcByEp = { ep, _ -> if (ep == 601L) Outcome.Success(pd1) else Outcome.Failure(AppError.Network("pgc fail")) }
            playback.playInfoHandler = { Outcome.Success(PlayInfo(listOf(testQuality(80)), "a", null, 60_000L, listOf(80))) }
        }
        val pgcEffects = mutableListOf<VideoDetailSessionEffect>()
        val pgcSession = pgcEnv.createSession(
            VideoDetailLaunchRequest(testVideoItem("BV1p1", 30L, 301L), epId = 601L, seasonId = 700L),
            this,
        )
        val pgcCollect = launch { pgcSession.effects.collect { pgcEffects += it } }
        pgcSession.start()
        awaitUntil { pgcSession.state.value.read.playInfo != null }
        val target = VideoPage(302L, 2, "第2话", 60)
        pgcSession.switchPage(target)
        awaitUntil { pgcSession.state.value.failedSwitchPage == target }
        assertTrue(pgcEffects.any { it is VideoDetailSessionEffect.ShowToast && it.message == "加载下一集失败，请重试" })

        collectJob.cancel()
        pgcCollect.cancel()
        session.close()
        pgcSession.close()
    }

    @Test fun createAndFavoriteEmitsCombinedToastAndApplyFoldersRespectsAllSuccess() = runBlocking {
        val env = SessionTestEnv().apply {
            videos.detailsByBvid = { Outcome.Success(testDetail("BV1fav", 40L, 400L)) }
            playback.playInfoHandler = { Outcome.Success(PlayInfo(listOf(testQuality(80)), "a", null, 60_000L, listOf(80))) }
        }
        val effects = mutableListOf<VideoDetailSessionEffect>()
        val session = env.createSession(VideoDetailLaunchRequest(testVideoItem("BV1fav", 40L, 400L)), this)
        val collectJob = launch { session.effects.collect { effects += it } }
        session.start()
        awaitUntil { session.state.value.interaction.favoritesLoaded }

        session.createAndFavorite("新夹", isPublic = true)
        awaitUntil { effects.any { it == VideoDetailSessionEffect.ShowToast("已创建「新夹」并收藏") } }

        // Rejected folder keeps sheet open
        env.actions.setFavoriteHandler = { _, _, _ -> Outcome.Success(false) }
        session.applyFolders(emptySet())
        awaitUntil { effects.any { it == VideoDetailSessionEffect.ShowToast("部分收藏夹保存失败") } }
        assertFalse(VideoDetailSessionEffect.CloseFavSheet in effects)

        // Accepted folder closes sheet
        env.actions.setFavoriteHandler = { _, _, _ -> Outcome.Success(true) }
        session.applyFolders(setOf(1L))
        awaitUntil { VideoDetailSessionEffect.CloseFavSheet in effects }

        collectJob.cancel()
        session.close()
    }

    @Test fun sendDanmakuSkipsSentHistoryAndAppendIfCidSwitchedMidFlight() = runBlocking {
        val gate = CompletableDeferred<Unit>()
        val sendStarted = CompletableDeferred<Unit>()
        val env = SessionTestEnv().apply {
            val d = testDetail("BV1dm", 50L, 500L, pages = listOf(VideoPage(500L, 1, "P1", 60), VideoPage(501L, 2, "P2", 60)))
            videos.detailsByBvid = { Outcome.Success(d) }
            playback.playInfoHandler = { Outcome.Success(PlayInfo(listOf(testQuality(80)), "a", null, 60_000L, listOf(80))) }
            metadata.sendHandler = {
                sendStarted.complete(Unit)
                gate.await()
                Outcome.Success(888L)
            }
        }
        val session = env.createSession(VideoDetailLaunchRequest(testVideoItem("BV1dm", 50L, 500L)), this)
        session.start()
        awaitUntil { session.state.value.read.playInfo != null }

        val sendJob = async {
            session.sendDanmaku(
                VideoDanmakuSendRequest(500L, "hello", 1, 25, 0xFFFFFF, com.aritxonly.bdfun.core.domain.DanmakuSendAppearance(), 5_000L),
            )
        }
        sendStarted.await()
        session.switchPage(VideoPage(501L, 2, "P2", 60))
        awaitUntil { session.currentCid == 501L }
        gate.complete(Unit)
        assertTrue(sendJob.await())
        assertTrue(env.sentHistory.recorded.isEmpty())
        assertTrue(session.state.value.read.danmaku.none { it.id == 888L })
        session.close()
    }

    @Test fun cacheAllSkipsCachedPartsAndEnqueuesUncachedParts() = runBlocking {
        val env = SessionTestEnv().apply {
            downloads.items["BV1all" to 601L] = testCachedVideo("BV1all", 601L)
            val detail = testDetail(
                bvid = "BV1all",
                aid = 60L,
                cid = 601L,
                pages = listOf(VideoPage(601L, 1, "P1", 60), VideoPage(602L, 2, "P2", 90)),
            )
            videos.detailsByBvid = { Outcome.Success(detail) }
            playback.playInfoHandler = {
                Outcome.Success(PlayInfo(listOf(testQuality(80)), "https://audio/a.m4a", null, 90_000L, listOf(80)))
            }
        }
        val effects = mutableListOf<VideoDetailSessionEffect>()
        val session = env.createSession(VideoDetailLaunchRequest(testVideoItem("BV1all", 60L, 602L)), this)
        val collectJob = launch { session.effects.collect { effects += it } }
        session.start()
        awaitUntil { session.state.value.read.detail != null }

        session.cacheAll(testQuality(80))
        awaitUntil { effects.any { it == VideoDetailSessionEffect.ShowToast("已加入 1 集，跳过 1 集") } }
        assertEquals(listOf("BV1all" to 602L), env.downloads.queuedCids)

        collectJob.cancel()
        session.close()
    }

    @Test fun unadoptedPortraitSessionCloseCancelsProjectionAndScope() = runBlocking {
        val env = SessionTestEnv().apply {
            videos.detailsByBvid = { Outcome.Success(testDetail("BV1port", 70L, 701L)) }
            playback.playInfoHandler = {
                Outcome.Success(PlayInfo(listOf(testQuality(80)), "https://audio/a.m4a", null, 60_000L, listOf(80)))
            }
        }
        val preloadScope = CoroutineScope(SupervisorJob())
        val session = env.factory.portraitSession(testVideoItem("BV1port", 70L, 701L), preloadScope)
        session.preloadPortrait(80, "", "", loggedIn = false) {}
        awaitUntil { session.playable }
        val scopeJob = preloadScope.coroutineContext[Job]!!
        assertTrue(scopeJob.children.any { it.isActive })

        session.close()
        yield()
        assertFalse(scopeJob.children.any { it.isActive })
        val snapshot = session.state.value
        session.setLocalCollection(listOf(testVideoItem("BV1next", 71L, 711L)), "queue")
        yield()
        assertEquals(snapshot.read.localTitle, session.state.value.read.localTitle)
        assertEquals(snapshot.read.localItems, session.state.value.read.localItems)
        preloadScope.cancel()
    }
}

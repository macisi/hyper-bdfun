package com.aritxonly.bdfun.core.domain

import com.aritxonly.bdfun.core.model.video.VideoDetail
import com.aritxonly.bdfun.core.model.video.VideoDetailCounts
import com.aritxonly.bdfun.core.model.video.VideoDetailInfo
import com.aritxonly.bdfun.core.model.video.VideoDetailOwner
import com.aritxonly.bdfun.core.model.video.VideoEpisode
import com.aritxonly.bdfun.core.model.video.VideoItem
import com.aritxonly.bdfun.core.model.video.VideoPage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ListenListLoopPolicyTest {

    private fun item(bvid: String, cid: Long = 10L) = VideoItem(bvid, 1L, "t-$bvid", "", "up", "", 1L, 0, 0, 120, 0)
    private fun ep(bvid: String, cid: Long, title: String) =
        VideoEpisode(bvid = bvid, aid = 1L, cid = cid, title = title, cover = "", duration = 120)
    private fun page(cid: Long, p: Int, title: String = "P$p") = VideoPage(cid, p, title, 120)
    private fun collectionDetail(
        bvid: String,
        cid: Long,
        episodes: List<VideoEpisode>,
        parts: List<VideoPage> = listOf(page(cid, 1)),
        ugcSeasonId: Long = 88L,
        seasonTitle: String = "经典合集",
    ) = VideoDetail(
        bvid = bvid, aid = 1L, title = "主视频", cover = "", desc = "",
        owner = VideoDetailOwner("UP", "", 7L, ""),
        counts = VideoDetailCounts(0, 0, 0, 0, 0, 0, 0),
        info = VideoDetailInfo(
            pubdate = 0, duration = 120, cid = cid, tname = "",
            pages = parts, episodes = episodes, ugcSeasonId = ugcSeasonId, seasonTitle = seasonTitle,
        ),
    )

    @Test
    fun historySingleItemWithCollectionLoopsCollectionRegardlessOfHistoryAutoContinue() {
        val episodes = listOf(ep("BV1", 101L, "Ep1"), ep("BV2", 202L, "Ep2"), ep("BV3", 303L, "Ep3"))
        val mediaEnd = listenCurrentMediaFromDetail(collectionDetail("BV3", 303L, episodes), "BV3", 303L)
        val mediaFirst = listenCurrentMediaFromDetail(collectionDetail("BV1", 101L, episodes), "BV1", 101L)
        val listenListLoop = ListenModeInput(audioOnly = true, loopMode = 2, autoPlayNext = true)

        for (autoContinue in listOf(false, true)) {
            val historyQueue = ListenQueueInput(
                items = listOf(item("BV1"), item("BV_HIST_NEXT")),
                index = 0,
                origin = PlaybackQueueOrigin.History,
                launchMode = PlaybackQueueLaunchMode.HistorySingleItem,
                autoContinue = autoContinue,
                sourceLabel = "历史记录",
            )
            val historyAtEnd = historyQueue.copy(items = listOf(item("BV3"), item("BV_HIST_NEXT")), index = 0)
            assertEquals(ListenEffectiveScope.NativeCollection, resolveListenEffectiveScope(listenListLoop, mediaEnd, historyAtEnd))
            assertEquals(ListenTrackDecision.PlayEpisode(episodes[0], restart = true), resolveListenNaturalEnd(listenListLoop, mediaEnd, historyAtEnd))
            assertEquals(ListenTrackDecision.PlayEpisode(episodes[2], restart = true), resolveListenManualStep(-1, listenListLoop, mediaFirst, historyQueue))
            assertEquals("经典合集", resolveListenLoopScopeLabel(listenListLoop, mediaEnd, historyAtEnd))
        }
    }

    @Test
    fun historySearchSingleItemWithoutCollectionFollowsHistoryAutoContinue() {
        val mediaNoCol = ListenCurrentMedia(bvid = "BV1", cid = 10L, parts = listOf(page(10L, 1)))
        val listenListLoop = ListenModeInput(audioOnly = true, loopMode = 2, autoPlayNext = true)

        val disabledHistory = ListenQueueInput(
            items = listOf(item("BV1"), item("BV2")), index = 0,
            origin = PlaybackQueueOrigin.History, launchMode = PlaybackQueueLaunchMode.HistorySingleItem,
            autoContinue = false, sourceLabel = "历史记录",
        )
        assertEquals(ListenTrackDecision.Stop, resolveListenNaturalEnd(listenListLoop, mediaNoCol, disabledHistory))

        val enabledHistory = disabledHistory.copy(autoContinue = true)
        assertEquals(ListenEffectiveScope.SourceQueue, resolveListenEffectiveScope(listenListLoop, mediaNoCol, enabledHistory))
        assertEquals(ListenTrackDecision.PlayQueueItem(item("BV2"), 1), resolveListenNaturalEnd(listenListLoop, mediaNoCol, enabledHistory))
    }

    @Test
    fun explicitPlaylistOrPlayAllStaysOnSourceQueueEvenWhenTrackHasCollection() {
        val episodes = listOf(ep("BV1", 101L, "Ep1"), ep("BV2", 202L, "Ep2"))
        val media = listenCurrentMediaFromDetail(collectionDetail("BV1", 101L, episodes), "BV1", 101L)
        val playlistQueue = ListenQueueInput(
            items = listOf(item("BV1"), item("BV_PLAYLIST_2")), index = 0,
            origin = PlaybackQueueOrigin.Playlist, launchMode = PlaybackQueueLaunchMode.ExplicitList,
            autoContinue = true, sourceLabel = "收藏夹",
        )
        val mode = ListenModeInput(audioOnly = true, loopMode = 2, autoPlayNext = true)
        assertEquals(ListenEffectiveScope.SourceQueue, resolveListenEffectiveScope(mode, media, playlistQueue))
        assertEquals(ListenTrackDecision.PlayQueueItem(item("BV_PLAYLIST_2"), 1), resolveListenNaturalEnd(mode, media, playlistQueue))
        assertEquals("收藏夹", resolveListenLoopScopeLabel(mode, media, playlistQueue))
    }

    @Test
    fun explicitSelectionPersistsAcrossModeChangesAndClearsOnUnrelatedVideo() {
        val episodes = listOf(ep("BV1", 101L, "Ep1"), ep("BV2", 202L, "Ep2"))
        val media = listenCurrentMediaFromDetail(collectionDetail("BV1", 101L, episodes), "BV1", 101L)
        val queue = ListenQueueInput(
            items = listOf(item("BV1"), item("BV_Q2")), index = 0,
            origin = PlaybackQueueOrigin.History, launchMode = PlaybackQueueLaunchMode.HistorySingleItem,
            autoContinue = true, sourceLabel = "历史记录", generation = 5L,
        )
        val explicitQueue = ListenListSelection.SourceQueue(queueGeneration = 5L)
        val listLoop = ListenModeInput(audioOnly = true, loopMode = 2, autoPlayNext = true)
        val sequential = ListenModeInput(audioOnly = true, loopMode = 0, autoPlayNext = true)

        assertEquals(ListenEffectiveScope.SourceQueue, resolveListenEffectiveScope(listLoop, media, queue, explicitQueue))
        assertEquals(ListenTrackDecision.PlayQueueItem(item("BV_Q2"), 1), resolveListenNaturalEnd(sequential, media, queue, explicitQueue))
        assertFalse(shouldClearExplicitSelection(explicitQueue, "BV1", "ugc:88", ListenCollectionLoadStatus.ConfirmedCollection, queue))
        assertTrue(shouldClearExplicitSelection(explicitQueue, "BV_UNRELATED", null, ListenCollectionLoadStatus.ConfirmedNone, queue))
        assertTrue(shouldClearExplicitSelection(ListenListSelection.NativeCollection("ugc:88"), "BV_OTHER", "ugc:99", ListenCollectionLoadStatus.ConfirmedCollection, queue))
    }

    @Test
    fun multiPartInsideCollectionFinishesOwnPartsThenAdvancesEpisodeAndIgnoresQueueShuffle() {
        val episodes = listOf(ep("BV1", 101L, "Ep1"), ep("BV2", 202L, "Ep2"))
        val parts = listOf(page(101L, 1, "P1"), page(102L, 2, "P2"))
        val onP1 = listenCurrentMediaFromDetail(collectionDetail("BV1", 101L, episodes, parts), "BV1", 101L)
        val onP2 = listenCurrentMediaFromDetail(collectionDetail("BV1", 102L, episodes, parts), "BV1", 102L)
        val shuffledHistory = ListenQueueInput(
            items = listOf(item("BV1"), item("BV_Q2"), item("BV_Q3")), index = 0,
            origin = PlaybackQueueOrigin.History, launchMode = PlaybackQueueLaunchMode.HistorySingleItem,
            autoContinue = true, shuffleEnabled = true, shuffledOrder = listOf(0, 2, 1), sourceLabel = "历史记录",
        )
        val mode = ListenModeInput(audioOnly = true, loopMode = 2, autoPlayNext = true)

        assertEquals(ListenTrackDecision.PlayPart(parts[1]), resolveListenNaturalEnd(mode, onP1, shuffledHistory))
        assertEquals(ListenTrackDecision.PlayEpisode(episodes[1], restart = false), resolveListenNaturalEnd(mode, onP2, shuffledHistory))
    }

    @Test
    fun collectionLoadingFailedAndUnlocatedStatesNeverMisjumpToHistory() {
        val history = ListenQueueInput(
            items = listOf(item("BV1"), item("BV_H2")), index = 0,
            origin = PlaybackQueueOrigin.History, launchMode = PlaybackQueueLaunchMode.HistorySingleItem,
            autoContinue = true, sourceLabel = "历史记录",
        )
        val mode = ListenModeInput(audioOnly = true, loopMode = 2, autoPlayNext = true)
        val loadingMedia = listenCurrentMediaFromDetail(null, "BV1", 101L, loading = true)
        val failedMedia = listenCurrentMediaFromDetail(null, "BV1", 101L, failed = true)
        val unlocatedMedia = ListenCurrentMedia(
            bvid = "BV1", cid = 101L, parts = listOf(page(101L, 1)),
            episodes = listOf(ep("BV_A", 1L, "A"), ep("BV_B", 2L, "B")),
            collectionId = "ugc:88", collectionTitle = "合集",
            collectionStatus = ListenCollectionLoadStatus.ConfirmedCollection,
        )

        assertEquals(ListenTrackDecision.WaitForCollection, resolveListenNaturalEnd(mode, loadingMedia, history))
        assertEquals("合集加载中", resolveListenLoopScopeLabel(mode, loadingMedia, history))

        assertEquals(ListenTrackDecision.StopWithCollectionRetry, resolveListenNaturalEnd(mode, failedMedia, history))
        assertEquals("合集加载失败", resolveListenLoopScopeLabel(mode, failedMedia, history))

        assertEquals(ListenTrackDecision.ReloadCollection, resolveListenNaturalEnd(mode, unlocatedMedia, history))
        assertNull(resolveListenLoopScopeLabel(mode.copy(audioOnly = false), loadingMedia, history))
    }
}

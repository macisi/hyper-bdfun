package com.aritxonly.bdfun.core.domain

import com.aritxonly.bdfun.core.model.video.VideoEpisode
import com.aritxonly.bdfun.core.model.video.VideoItem
import com.aritxonly.bdfun.core.model.video.VideoPage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 「循环播放」决定播完往哪走：合集不能越过用户选的循环模式插队。 */
class PlaybackContinuationPolicyTest {

    @Test fun pendingQueueWaitsOnlyWhenItCanChangeContinuation() {
        assertEquals(PlaybackContinuation.WaitForQueue,
            playbackContinuation(0, true, true, false, false, true, queueLoading = true))
        assertEquals(PlaybackContinuation.NextInQueue,
            playbackContinuation(0, true, true, false, true, true, queueLoading = true))
        assertEquals(PlaybackContinuation.NextPage,
            playbackContinuation(0, true, true, false, false, true, queueLoading = false))
        assertEquals(PlaybackContinuation.Stop,
            playbackContinuation(0, false, true, false, false, true, queueLoading = true))
        assertEquals(PlaybackContinuation.RepeatSingle,
            playbackContinuation(1, true, true, false, false, true, queueLoading = true))
    }

    @Test
    fun singleLoopAlwaysRepeats() {
        // 单集循环不看有没有下一集，也不看队列。
        assertEquals(
            PlaybackContinuation.RepeatSingle,
            playbackContinuation(1, autoPlayNext = true, hasNextPage = true, hasNextPart = true, hasNextInQueue = true, hasCollection = true),
        )
        assertEquals(
            PlaybackContinuation.RepeatSingle,
            playbackContinuation(1, autoPlayNext = false, hasNextPage = false, hasNextPart = false, hasNextInQueue = false, hasCollection = false),
        )
    }

    @Test
    fun listLoopPrefersQueueOverCollection() {
        // 当前稿件已播完，来源列表优先于合集。
        assertEquals(
            PlaybackContinuation.NextInQueue,
            playbackContinuation(2, autoPlayNext = true, hasNextPage = true, hasNextPart = false, hasNextInQueue = true, hasCollection = true),
        )
        assertEquals(
            PlaybackContinuation.NextInQueue,
            playbackContinuation(2, autoPlayNext = true, hasNextPage = false, hasNextPart = false, hasNextInQueue = true, hasCollection = false),
        )
        assertEquals(
            PlaybackContinuation.Stop,
            playbackContinuation(2, autoPlayNext = true, hasNextPage = false, hasNextPart = false, hasNextInQueue = false, hasCollection = false),
        )
    }

    @Test
    fun listLoopUsesQueueAtCollectionEnd() {
        // 合集已播完时，来源列表仍优先于重播合集。
        assertEquals(
            PlaybackContinuation.NextInQueue,
            playbackContinuation(2, autoPlayNext = true, hasNextPage = false, hasNextPart = false, hasNextInQueue = true, hasCollection = true),
        )
        // 没有合集（单集视频）时列表循环仍然走来源列表。
        assertEquals(
            PlaybackContinuation.NextInQueue,
            playbackContinuation(2, autoPlayNext = true, hasNextPage = false, hasNextPart = false, hasNextInQueue = true, hasCollection = false),
        )
    }

    @Test
    fun noLoopGoesToQueueInsteadOfCollection() {
        // 不循环：视频属于合集（下一项是合集里的别的稿件）时不能插队，走来源列表。
        assertEquals(
            PlaybackContinuation.NextInQueue,
            playbackContinuation(0, autoPlayNext = true, hasNextPage = true, hasNextPart = false, hasNextInQueue = true, hasCollection = true),
        )
        // 合集且来源列表也没了 → 停，不回合集开头（回合集开头只属于列表循环）。
        assertEquals(
            PlaybackContinuation.Stop,
            playbackContinuation(0, autoPlayNext = true, hasNextPage = false, hasNextPart = false, hasNextInQueue = false, hasCollection = true),
        )
    }

    @Test
    fun noLoopStillContinuesOwnParts() {
        // 同一稿件的分 P 不算“下一个视频”，不循环也接着播。
        assertEquals(
            PlaybackContinuation.NextPage,
            playbackContinuation(0, autoPlayNext = true, hasNextPage = true, hasNextPart = true, hasNextInQueue = true, hasCollection = false),
        )
        assertEquals(
            PlaybackContinuation.NextPage,
            playbackContinuation(0, autoPlayNext = true, hasNextPage = true, hasNextPart = true, hasNextInQueue = false, hasCollection = false),
        )
    }

    @Test
    fun listLoopContinuesOwnPartsBeforeQueueOnlyWithAutoPlay() {
        assertEquals(
            PlaybackContinuation.NextPage,
            playbackContinuation(2, autoPlayNext = true, hasNextPage = true, hasNextPart = true, hasNextInQueue = true, hasCollection = true),
        )
        assertEquals(
            PlaybackContinuation.Stop,
            playbackContinuation(2, autoPlayNext = false, hasNextPage = true, hasNextPart = true, hasNextInQueue = true, hasCollection = true),
        )
    }

    @Test
    fun queueLoadingWaitsOnlyAfterLastPart() {
        for (mode in listOf(0, 2)) {
            assertEquals(
                PlaybackContinuation.NextPage,
                playbackContinuation(mode, true, true, true, false, false, queueLoading = true),
            )
            assertEquals(
                PlaybackContinuation.WaitForQueue,
                playbackContinuation(mode, true, false, false, false, false, queueLoading = true),
            )
            assertEquals(
                PlaybackContinuation.NextInQueue,
                playbackContinuation(mode, true, false, false, true, false),
            )
        }
    }

    @Test
    fun noLoopRespectsAutoPlayNextSwitch() {
        // 自动连播关掉：不循环时什么都不自动走。
        assertEquals(
            PlaybackContinuation.Stop,
            playbackContinuation(0, autoPlayNext = false, hasNextPage = true, hasNextPart = true, hasNextInQueue = true, hasCollection = true),
        )
    }

    @Test fun queueFallsBackToOriginalCollectionAndGlobalSwitchStopsListLoop() {
        assertEquals(PlaybackContinuation.NextPage,
            playbackContinuation(0, true, true, false, false, true))
        assertEquals(PlaybackContinuation.Stop,
            playbackContinuation(2, false, true, false, true, true))
        assertEquals(PlaybackContinuation.RestartCollection,
            playbackContinuation(2, true, false, false, false, true))
    }

    @Test
    fun singleTrackPlayAlwaysStopsRegardlessOfLoopAutoPlayOrQueue() {
        for (loopMode in 0..2) {
            for (autoPlayNext in listOf(true, false)) {
                for (queueLoading in listOf(true, false)) {
                    assertEquals(
                        PlaybackContinuation.Stop,
                        playbackContinuation(
                            loopMode = loopMode,
                            autoPlayNext = autoPlayNext,
                            hasNextPage = true,
                            hasNextPart = true,
                            hasNextInQueue = true,
                            hasCollection = true,
                            queueLoading = queueLoading,
                            singleTrackPlay = true,
                        ),
                    )
                }
            }
        }
    }

    @Test
    fun resolveAndCycleListenPlayModeCoversAllStates() {
        assertEquals(
            ListenPlayMode.Sequential,
            resolveListenPlayMode(loopMode = 0, autoPlayNext = true, singleTrackPlay = false),
        )
        assertEquals(
            ListenPlayMode.ListLoop,
            resolveListenPlayMode(loopMode = 2, autoPlayNext = true, singleTrackPlay = false),
        )
        assertEquals(
            ListenPlayMode.SingleLoop,
            resolveListenPlayMode(loopMode = 1, autoPlayNext = false, singleTrackPlay = false),
        )
        assertEquals(
            ListenPlayMode.SinglePlay,
            resolveListenPlayMode(loopMode = 2, autoPlayNext = true, singleTrackPlay = true),
        )
        assertEquals(
            ListenPlayMode.SinglePlay,
            resolveListenPlayMode(loopMode = 0, autoPlayNext = false, singleTrackPlay = false),
        )

        val first = ListenPlayMode.Sequential
        val second = nextListenPlayMode(first)
        val third = nextListenPlayMode(second)
        val fourth = nextListenPlayMode(third)
        val wrapped = nextListenPlayMode(fourth)
        assertEquals(ListenPlayMode.SinglePlay, second)
        assertEquals(ListenPlayMode.SingleLoop, third)
        assertEquals(ListenPlayMode.ListLoop, fourth)
        assertEquals(ListenPlayMode.Sequential, wrapped)
    }

    @Test
    fun shuffledOrderKeepsCurrentFirstAndPermutesAllIndices() {
        val order = buildShuffledOrder(size = 5, currentIndex = 2, random = kotlin.random.Random(42))
        assertEquals(5, order.size)
        assertEquals(2, order.first())
        assertEquals(setOf(0, 1, 2, 3, 4), order.toSet())
    }

    @Test
    fun resolveNextAndPreviousQueueIndexRespectsShuffleAndLoop() {
        val shuffled = listOf(2, 0, 3, 1)
        assertEquals(0, resolveNextQueueIndex(2, 4, loopList = false, shuffleEnabled = true, shuffledOrder = shuffled))
        assertEquals(null, resolveNextQueueIndex(1, 4, loopList = false, shuffleEnabled = true, shuffledOrder = shuffled))
        assertEquals(2, resolveNextQueueIndex(1, 4, loopList = true, shuffleEnabled = true, shuffledOrder = shuffled))

        assertEquals(1, resolvePreviousQueueIndex(2, 4, loopList = true, shuffleEnabled = true, shuffledOrder = shuffled))
        assertEquals(null, resolvePreviousQueueIndex(2, 4, loopList = false, shuffleEnabled = true, shuffledOrder = shuffled))
        assertEquals(3, resolvePreviousQueueIndex(0, 4, loopList = true, shuffleEnabled = false, shuffledOrder = emptyList()))
    }

    @Test
    fun listenHistoryListLoopVsNormalVideoAndFavoritesComparison() {
        val episodes = listOf(
            VideoEpisode(bvid = "BV1", aid = 1L, cid = 101L, title = "Ep1", cover = "", duration = 60),
            VideoEpisode(bvid = "BV2", aid = 2L, cid = 202L, title = "Ep2", cover = "", duration = 60),
        )
        val media = ListenCurrentMedia(
            bvid = "BV1", cid = 101L, parts = listOf(VideoPage(101L, 1, "P1", 60)),
            episodes = episodes, collectionId = "ugc:1", collectionTitle = "专辑",
            collectionStatus = ListenCollectionLoadStatus.ConfirmedCollection,
        )
        val historyQueue = ListenQueueInput(
            items = listOf(VideoItem("BV1", 1, "一", "", "", "", 0, 0, 0, 60, 0),
                VideoItem("BV_H", 2, "历史2", "", "", "", 0, 0, 0, 60, 0)),
            index = 0, origin = PlaybackQueueOrigin.History,
            launchMode = PlaybackQueueLaunchMode.HistorySingleItem, autoContinue = true, sourceLabel = "历史记录",
        )
        val favoritesQueue = historyQueue.copy(origin = PlaybackQueueOrigin.Favorites, launchMode = PlaybackQueueLaunchMode.Default, sourceLabel = "收藏夹")

        assertEquals(
            ListenTrackDecision.PlayEpisode(episodes[1]),
            resolveListenNaturalEnd(ListenModeInput(audioOnly = true, loopMode = 2, autoPlayNext = true), media, historyQueue),
        )
        assertEquals(
            ListenTrackDecision.PlayQueueItem(historyQueue.items[1], 1),
            resolveListenNaturalEnd(ListenModeInput(audioOnly = false, loopMode = 2, autoPlayNext = true), media, historyQueue),
        )
        assertEquals(
            ListenTrackDecision.PlayQueueItem(favoritesQueue.items[1], 1),
            resolveListenNaturalEnd(ListenModeInput(audioOnly = true, loopMode = 2, autoPlayNext = true), media, favoritesQueue),
        )
    }

    @Test fun continuationStartsNewSourceIndependentlyOfEntryAutoPlay() {
        assertTrue(shouldAutoStartPlayback(entryAutoPlay = false, continuing = true))
        assertFalse(shouldAutoStartPlayback(entryAutoPlay = false, continuing = false))
        assertTrue(shouldAutoStartPlayback(entryAutoPlay = true, continuing = false))
    }
}

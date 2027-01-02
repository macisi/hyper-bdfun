package com.aritxonly.bdfun.presentation.popular

import com.aritxonly.bdfun.core.common.AppError
import com.aritxonly.bdfun.core.common.Outcome
import com.aritxonly.bdfun.core.domain.PopularRepository
import com.aritxonly.bdfun.core.model.video.PopularPage
import com.aritxonly.bdfun.core.model.video.VideoItem
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PopularPageStateHolderTest {
    private fun video(id: Long) =
        VideoItem("BV$id", id, "标题$id", "", "UP", "", 1, id, 0, 1, 0)

    private class Fake : PopularRepository {
        val pages = mutableMapOf<Int, PopularPage>()
        var rankingVideos: List<VideoItem> = emptyList()
        var failNext = false
        var pageGate: CompletableDeferred<Unit>? = null
        val requested = mutableListOf<Int>()
        var rankingRequested = 0

        override suspend fun page(page: Int): Outcome<PopularPage> {
            requested += page
            if (page >= 2) pageGate?.await()
            if (failNext) {
                failNext = false
                return Outcome.Failure(AppError.Network("offline"))
            }
            return Outcome.Success(pages[page] ?: PopularPage(emptyList(), hasMore = false))
        }

        override suspend fun ranking(rid: Int): Outcome<List<VideoItem>> {
            rankingRequested += 1
            if (failNext) {
                failNext = false
                return Outcome.Failure(AppError.Network("offline"))
            }
            return Outcome.Success(rankingVideos)
        }
    }

    @Test fun firstPageThenAppendDeduplicatesByBvid() = runBlocking {
        val source = Fake()
        source.pages[1] = PopularPage(listOf(video(1), video(2)), hasMore = true)
        source.pages[2] = PopularPage(listOf(video(2), video(3)), hasMore = true)
        val holder = PopularPageStateHolder(source)

        holder.ensureLoaded()
        assertEquals(listOf("BV1", "BV2"), holder.videos.map { it.bvid })
        assertFalse(holder.end)

        holder.loadMore()
        assertEquals(listOf("BV1", "BV2", "BV3"), holder.videos.map { it.bvid })
        assertEquals(listOf(1, 2), source.requested)
    }

    @Test fun noMoreStopsFurtherPaging() = runBlocking {
        val source = Fake()
        source.pages[1] = PopularPage(listOf(video(1)), hasMore = false)
        val holder = PopularPageStateHolder(source)
        holder.ensureLoaded()
        assertTrue(holder.end)

        holder.loadMore()
        assertEquals(listOf(1), source.requested)
    }

    @Test fun failureKeepsExistingListAndRetryRecovers() = runBlocking {
        val source = Fake()
        source.pages[1] = PopularPage(listOf(video(1)), hasMore = true)
        val holder = PopularPageStateHolder(source)
        holder.ensureLoaded()

        source.failNext = true
        holder.loadMore()
        assertEquals(1, holder.videos.size)
        assertEquals("offline", holder.error)

        holder.retry()
        assertNull(holder.error)
        assertEquals(listOf("BV1"), holder.videos.map { it.bvid })
    }

    @Test fun emptyFirstPageIsNotAnError() = runBlocking {
        val source = Fake()
        val holder = PopularPageStateHolder(source)
        holder.ensureLoaded()
        assertTrue(holder.videos.isEmpty())
        assertTrue(holder.loadedOnce)
        assertTrue(holder.end)
        assertNull(holder.error)
    }

    @Test fun refreshDuringInFlightLoadMoreClearsLoadingMoreFlag() = runBlocking {
        // 翻页未返回时若用户触发下拉刷新，token 递增后不能让 loadingMore 永久卡死。
        val gate = CompletableDeferred<Unit>()
        val source = Fake().apply {
            pages[1] = PopularPage(listOf(video(1)), hasMore = true)
            pages[2] = PopularPage(listOf(video(2)), hasMore = false)
            pageGate = gate
        }
        val holder = PopularPageStateHolder(source)
        holder.ensureLoaded()

        val pagingJob = launch { holder.loadMore() }
        yield()
        assertTrue(holder.loadingMore)

        holder.refresh()
        assertFalse(holder.loadingMore)

        gate.complete(Unit)
        pagingJob.join()
        assertFalse(holder.loadingMore)

        source.pageGate = null
        holder.loadMore()
        assertEquals(listOf("BV1", "BV2"), holder.videos.map { it.bvid })
    }

    @Test fun selectRankingTabLoadsRankingAndDisablesPaging() = runBlocking {
        val source = Fake().apply {
            pages[1] = PopularPage(listOf(video(1)), hasMore = true)
            rankingVideos = listOf(video(10), video(11))
        }
        val holder = PopularPageStateHolder(source)
        holder.ensureLoaded()

        holder.selectTab(PopularTab.Ranking)
        assertEquals(PopularTab.Ranking, holder.activeTab)
        assertEquals(1, holder.contentDirection)
        assertEquals(listOf("BV10", "BV11"), holder.videos.map { it.bvid })
        assertTrue(holder.end)
        assertEquals(1, source.rankingRequested)

        // 全站排行榜为单次全榜，不应再触发 page(2) 翻页请求。
        holder.loadMore()
        assertEquals(listOf(1), source.requested)
    }

    @Test fun dismissRemovesVideoFromCurrentList() = runBlocking {
        val source = Fake().apply {
            pages[1] = PopularPage(listOf(video(1), video(2)), hasMore = false)
        }
        val holder = PopularPageStateHolder(source)
        holder.ensureLoaded()

        holder.dismiss(holder.videos.first())
        assertEquals(listOf("BV2"), holder.videos.map { it.bvid })
    }

    @Test fun dismissInRankingPreservesOriginalRanksAndTotalCount() = runBlocking {
        val source = Fake().apply {
            pages[1] = PopularPage(listOf(video(1)), hasMore = false)
            rankingVideos = listOf(video(10), video(11), video(12))
        }
        val holder = PopularPageStateHolder(source)
        holder.ensureLoaded()
        holder.selectTab(PopularTab.Ranking)

        assertEquals(1, holder.rankOf("BV10"))
        assertEquals(2, holder.rankOf("BV11"))
        assertEquals(3, holder.rankOf("BV12"))
        assertEquals(3, holder.rankingTotalCount)

        holder.dismiss(holder.videos.first())
        assertEquals(listOf("BV11", "BV12"), holder.videos.map { it.bvid })
        assertEquals(2, holder.rankOf("BV11"))
        assertEquals(3, holder.rankOf("BV12"))
        assertEquals(3, holder.rankingTotalCount)

        holder.selectTab(PopularTab.Comprehensive)
        assertNull(holder.rankOf("BV11"))
        assertEquals(0, holder.rankingTotalCount)
    }

    @Test fun selectTabDiscardsInFlightLoadMoreFromPreviousTab() = runBlocking {
        val pageEntered = CompletableDeferred<Unit>()
        val pageGate = CompletableDeferred<Unit>()
        val source = object : PopularRepository {
            override suspend fun page(page: Int): Outcome<PopularPage> {
                if (page == 2) {
                    pageEntered.complete(Unit)
                    pageGate.await()
                    return Outcome.Success(PopularPage(listOf(video(99)), hasMore = false))
                }
                return Outcome.Success(PopularPage(listOf(video(1)), hasMore = true))
            }

            override suspend fun ranking(rid: Int) = Outcome.Success(listOf(video(10)))
        }
        val holder = PopularPageStateHolder(source)
        holder.ensureLoaded()

        val stalePaging = launch { holder.loadMore() }
        pageEntered.await()
        holder.selectTab(PopularTab.Ranking)
        assertEquals(listOf("BV10"), holder.videos.map { it.bvid })

        pageGate.complete(Unit)
        stalePaging.join()
        assertEquals(PopularTab.Ranking, holder.activeTab)
        assertEquals(listOf("BV10"), holder.videos.map { it.bvid })
        assertFalse(holder.loadingMore)
    }

    @Test fun selectTabAdvancesScrollToTopRevisionOnlyWhenTabChanges() = runBlocking {
        val source = Fake().apply {
            pages[1] = PopularPage(listOf(video(1)), hasMore = false)
            rankingVideos = listOf(video(10))
        }
        val holder = PopularPageStateHolder(source)
        holder.ensureLoaded()
        assertEquals(0, holder.scrollToTopRevision)

        holder.selectTab(PopularTab.Comprehensive)
        assertEquals(0, holder.scrollToTopRevision)

        holder.selectTab(PopularTab.Ranking)
        assertEquals(1, holder.scrollToTopRevision)

        holder.selectTab(PopularTab.Ranking)
        assertEquals(1, holder.scrollToTopRevision)

        holder.selectTab(PopularTab.Comprehensive)
        assertEquals(2, holder.scrollToTopRevision)
    }
}

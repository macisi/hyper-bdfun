package com.aritxonly.bdfun.presentation.pgc

import com.aritxonly.bdfun.core.common.Outcome
import com.aritxonly.bdfun.core.domain.PgcDiscoverRepository
import com.aritxonly.bdfun.core.model.pgc.BangumiCard
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BangumiPageStateHolderTest {
    @Test fun separatesLoadingMoreFromInitialLoadingAndMarksEnd() = runBlocking {
        val repository = object : PgcDiscoverRepository {
            override suspend fun following(page: Int) = Outcome.Success(emptyList<BangumiCard>())
            override suspend fun recommend(page: Int) = when (page) {
                1 -> Outcome.Success(listOf(BangumiCard(1L, "番1", "")))
                else -> Outcome.Success(emptyList())
            }
            override suspend fun timeline() = Outcome.Success(emptyList<BangumiCard>())
            override suspend fun seasonIntro(seasonId: Long) = Outcome.Success("")
        }
        val holder = BangumiPageStateHolder(repository)
        holder.ensureLoaded()
        assertEquals(listOf(1L), holder.cards.map { it.seasonId })
        assertFalse(holder.loading)
        assertFalse(holder.end)

        holder.loadMore()
        assertFalse(holder.loading)
        assertFalse(holder.loadingMore)
        assertTrue(holder.end)
    }

    @Test fun refreshDuringInFlightLoadMoreClearsLoadingMoreFlag() = runBlocking {
        val page2Entered = CompletableDeferred<Unit>()
        val page2Gate = CompletableDeferred<Unit>()
        val repository = object : PgcDiscoverRepository {
            override suspend fun following(page: Int) = Outcome.Success(emptyList<BangumiCard>())
            override suspend fun recommend(page: Int): Outcome<List<BangumiCard>> = when (page) {
                1 -> Outcome.Success(listOf(BangumiCard(1L, "番1", "")))
                else -> {
                    if (!page2Gate.isCompleted) {
                        page2Entered.complete(Unit)
                        page2Gate.await()
                    }
                    Outcome.Success(listOf(BangumiCard(2L, "番2", "")))
                }
            }
            override suspend fun timeline() = Outcome.Success(emptyList<BangumiCard>())
            override suspend fun seasonIntro(seasonId: Long) = Outcome.Success("")
        }
        val holder = BangumiPageStateHolder(repository)
        holder.ensureLoaded()

        val pagingJob = launch { holder.loadMore() }
        page2Entered.await()
        assertTrue(holder.loadingMore)

        holder.refresh()
        assertFalse(holder.loadingMore)

        page2Gate.complete(Unit)
        pagingJob.join()
        assertFalse(holder.loadingMore)

        holder.loadMore()
        assertEquals(listOf(1L, 2L), holder.cards.map { it.seasonId })
    }

    @Test fun resolvesResponsiveColumnBreakpointsForPrimaryAndRankBoard() {
        assertEquals(3, resolvePgcGridColumnCount(393f))
        assertEquals(4, resolvePgcGridColumnCount(668f))
        assertEquals(6, resolvePgcGridColumnCount(900f))

        assertEquals(1, resolveRankBoardColumnCount(393f))
        assertEquals(2, resolveRankBoardColumnCount(668f))
    }
}
package com.aritxonly.bdfun.feature.pgc.application

import com.aritxonly.bdfun.core.common.AppError
import com.aritxonly.bdfun.core.common.Outcome
import com.aritxonly.bdfun.core.domain.PgcFollowRepository
import com.aritxonly.bdfun.core.model.pgc.BangumiCard
import com.aritxonly.bdfun.core.model.pgc.PgcFollowPage
import com.aritxonly.bdfun.core.model.pgc.PgcFollowStatus
import com.aritxonly.bdfun.core.model.pgc.PgcFollowType
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PgcFollowStateHolderTest {
    private fun card(id: Long) = BangumiCard(seasonId = id, title = "番剧$id", cover = "", progress = "看到第1话")

    @Test fun paginatesSwitchesTypeAndFiltersByStatus() = runBlocking {
        val repo = object : PgcFollowRepository {
            override suspend fun followingPage(
                type: PgcFollowType,
                status: PgcFollowStatus,
                page: Int,
                pageSize: Int,
            ): Outcome<PgcFollowPage> = when {
                type == PgcFollowType.Bangumi && status == PgcFollowStatus.All && page == 1 ->
                    Outcome.Success(PgcFollowPage(listOf(card(1), card(2)), total = 3, page = 1, pageSize = 30, hasMore = true))
                type == PgcFollowType.Bangumi && status == PgcFollowStatus.All && page == 2 ->
                    Outcome.Success(PgcFollowPage(listOf(card(3)), total = 3, page = 2, pageSize = 30, hasMore = false))
                type == PgcFollowType.Cinema ->
                    Outcome.Success(PgcFollowPage(listOf(card(10)), total = 1, page = 1, pageSize = 30, hasMore = false))
                else ->
                    Outcome.Success(PgcFollowPage(listOf(card(2)), total = 1, page = 1, pageSize = 30, hasMore = false))
            }
        }
        val holder = PgcFollowStateHolder(repo, { true })
        holder.ensureLoaded()
        assertEquals(listOf(1L, 2L), holder.state.value.active.items.map { it.seasonId })
        assertTrue(holder.state.value.active.hasMore)

        holder.loadMore()
        assertEquals(listOf(1L, 2L, 3L), holder.state.value.active.items.map { it.seasonId })
        assertFalse(holder.state.value.active.hasMore)

        holder.selectStatus(PgcFollowStatus.Watching)
        assertEquals(listOf(2L), holder.state.value.active.items.map { it.seasonId })

        holder.selectType(PgcFollowType.Cinema)
        assertEquals(listOf(10L), holder.state.value.active.items.map { it.seasonId })
        assertEquals(1, holder.state.value.totalFor(PgcFollowType.Cinema))
    }

    @Test fun cancellingInFlightLoadResetsLoadingFlagsAndAllowsRetry() = runBlocking {
        val firstEntered = CompletableDeferred<Unit>()
        var block = true
        val repo = object : PgcFollowRepository {
            override suspend fun followingPage(
                type: PgcFollowType,
                status: PgcFollowStatus,
                page: Int,
                pageSize: Int,
            ): Outcome<PgcFollowPage> {
                if (block) {
                    firstEntered.complete(Unit)
                    awaitCancellation()
                }
                return if (page == 1) {
                    Outcome.Success(PgcFollowPage(listOf(card(1)), total = 2, page = 1, pageSize = 30, hasMore = true))
                } else {
                    Outcome.Success(PgcFollowPage(listOf(card(2)), total = 2, page = 2, pageSize = 30, hasMore = false))
                }
            }
        }
        val holder = PgcFollowStateHolder(repo, { true })
        val initialJob = launch { holder.ensureLoaded() }
        firstEntered.await()
        initialJob.cancelAndJoin()
        assertFalse(holder.state.value.active.loading)
        assertFalse(holder.state.value.active.loadingMore)

        block = false
        holder.ensureLoaded()
        assertEquals(listOf(1L), holder.state.value.active.items.map { it.seasonId })

        val page2Entered = CompletableDeferred<Unit>()
        val page2Repo = object : PgcFollowRepository {
            override suspend fun followingPage(
                type: PgcFollowType,
                status: PgcFollowStatus,
                page: Int,
                pageSize: Int,
            ): Outcome<PgcFollowPage> {
                if (page == 2 && !block) {
                    page2Entered.complete(Unit)
                    awaitCancellation()
                }
                return if (page == 1) {
                    Outcome.Success(PgcFollowPage(listOf(card(1)), total = 2, page = 1, pageSize = 30, hasMore = true))
                } else {
                    Outcome.Success(PgcFollowPage(listOf(card(2)), total = 2, page = 2, pageSize = 30, hasMore = false))
                }
            }
        }
        val holder2 = PgcFollowStateHolder(page2Repo, { true })
        holder2.ensureLoaded()
        val moreJob = launch { holder2.loadMore() }
        page2Entered.await()
        moreJob.cancelAndJoin()
        assertFalse(holder2.state.value.active.loadingMore)

        block = true
        holder2.loadMore()
        assertEquals(listOf(1L, 2L), holder2.state.value.active.items.map { it.seasonId })
    }

    @Test fun refreshFailureAndLoadMoreFailurePreserveExistingItemsForRetry() = runBlocking {
        var failNext = false
        val repo = object : PgcFollowRepository {
            override suspend fun followingPage(
                type: PgcFollowType,
                status: PgcFollowStatus,
                page: Int,
                pageSize: Int,
            ): Outcome<PgcFollowPage> = if (failNext) {
                Outcome.Failure(AppError.Network("分页失败"))
            } else {
                Outcome.Success(PgcFollowPage(listOf(card(page.toLong())), total = 2, page = page, pageSize = 30, hasMore = true))
            }
        }
        val holder = PgcFollowStateHolder(repo, { true })
        holder.ensureLoaded()
        assertEquals(listOf(1L), holder.state.value.active.items.map { it.seasonId })

        failNext = true
        holder.loadMore()
        assertEquals(listOf(1L), holder.state.value.active.items.map { it.seasonId })
        assertEquals("分页失败", holder.state.value.active.error)

        // 翻页失败后 retry() 应继续拉取下一页，而非刷新回第 1 页。
        failNext = false
        holder.retry()
        assertEquals(listOf(1L, 2L), holder.state.value.active.items.map { it.seasonId })
        assertEquals(null, holder.state.value.active.error)

        failNext = true
        holder.refresh()
        assertEquals(listOf(1L, 2L), holder.state.value.active.items.map { it.seasonId })
        assertEquals("分页失败", holder.state.value.active.error)
        assertFalse(holder.state.value.active.refreshing)

        // 刷新失败后即使 hasMore 变为 false，retry() 也应重新刷新第 1 页而不是短路。
        val singlePageRepo = object : PgcFollowRepository {
            var failRefresh = false
            val requestedPages = mutableListOf<Int>()
            override suspend fun followingPage(
                type: PgcFollowType,
                status: PgcFollowStatus,
                page: Int,
                pageSize: Int,
            ): Outcome<PgcFollowPage> {
                requestedPages += page
                return if (failRefresh) {
                    Outcome.Failure(AppError.Network("刷新失败"))
                } else {
                    Outcome.Success(PgcFollowPage(listOf(card(99L)), total = 1, page = page, pageSize = 30, hasMore = false))
                }
            }
        }
        val singleHolder = PgcFollowStateHolder(singlePageRepo, { true })
        singleHolder.ensureLoaded()
        assertFalse(singleHolder.state.value.active.hasMore)

        singlePageRepo.failRefresh = true
        singleHolder.refresh()
        assertEquals("刷新失败", singleHolder.state.value.active.error)

        singlePageRepo.failRefresh = false
        singleHolder.retry()
        assertEquals(null, singleHolder.state.value.active.error)
        assertEquals(listOf(1, 1, 1), singlePageRepo.requestedPages)
    }
}

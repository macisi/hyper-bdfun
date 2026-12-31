package com.aritxonly.bdfun.presentation.live

import com.aritxonly.bdfun.core.common.AppError
import com.aritxonly.bdfun.core.common.Outcome
import com.aritxonly.bdfun.core.domain.LiveDiscoverRepository
import com.aritxonly.bdfun.core.model.live.LiveCard
import com.aritxonly.bdfun.core.model.live.LiveFollower
import com.aritxonly.bdfun.core.model.live.LiveHome
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class LiveGridCardsTest {
    private fun card(id: Long) = LiveCard(id, "房间 $id", "", "", "")

    private class Pages(
        private val pages: Map<Int, Outcome<LiveHome>>,
    ) : LiveDiscoverRepository {
        val requests = mutableListOf<Int>()
        override suspend fun home(page: Int): Outcome<LiveHome> {
            requests += page
            return pages[page] ?: error("unexpected page $page")
        }
        override suspend fun list(page: Int, parentAreaId: Long, areaId: Long) =
            Outcome.Success(emptyList<LiveCard>())
        override suspend fun followers() = Outcome.Success(emptyList<LiveFollower>())
    }

    @Test fun duplicateRoomsKeepTheFirstCardEvenAcrossPages() {
        val a = card(1967346007L)
        val b = card(9196015L)
        val c = card(3L)
        val first = mergeLiveCards(emptyList(), listOf(a, b, a.copy(title = "重复")))
        assertEquals(listOf(a, b), first)
        assertEquals(listOf(a, b, c), mergeLiveCards(first, listOf(b.copy(title = "重复"), c, c)))
        assertSame(first, mergeLiveCards(first, listOf(a, b)))
    }

    @Test fun duplicatePageIsSkippedUntilNewRoomsArrive() = runBlocking {
        val first = card(1)
        val second = card(2)
        val pages = Pages(
            mapOf(
                1 to Outcome.Success(LiveHome(cards = listOf(first), hasMore = true)),
                2 to Outcome.Success(LiveHome(cards = listOf(first), hasMore = true)),
                3 to Outcome.Success(LiveHome(cards = listOf(second), hasMore = false)),
            ),
        )
        val state = LivePageStateHolder(pages)
        state.ensureLoaded()
        state.loadMore()
        assertEquals(listOf(first, second), state.cards)
        state.loadMore()
        assertEquals(listOf(1, 2, 3), pages.requests)
    }

    @Test fun duplicatePageHonorsHasMoreAndEmptyPageStops() = runBlocking {
        for (last in listOf(LiveHome(cards = listOf(card(1)), hasMore = false), LiveHome(hasMore = true))) {
            val pages = Pages(
                mapOf(
                    1 to Outcome.Success(LiveHome(cards = listOf(card(1)), hasMore = true)),
                    2 to Outcome.Success(last),
                ),
            )
            val state = LivePageStateHolder(pages)
            state.ensureLoaded()
            state.loadMore()
            state.loadMore()
            assertEquals(listOf(1, 2), pages.requests)
        }
    }

    @Test fun duplicatePageRetriesAreBoundedAndNextAttemptContinues() = runBlocking {
        val repeated = Outcome.Success(LiveHome(cards = listOf(card(1)), hasMore = true))
        val pages = Pages((1..4).associateWith { repeated } + (5 to Outcome.Success(LiveHome(cards = listOf(card(1)), hasMore = false))))
        val state = LivePageStateHolder(pages)
        state.ensureLoaded()
        state.loadMore()
        assertEquals(listOf(1, 2, 3, 4), pages.requests)
        state.loadMore()
        assertEquals(5, pages.requests.last())
    }

    @Test fun loadMoreFailureSetsLoadMoreErrorWithoutDisablingHasMore() = runBlocking {
        var failSecond = true
        val first = card(1)
        val second = card(2)
        val repo = object : LiveDiscoverRepository {
            override suspend fun home(page: Int): Outcome<LiveHome> = when {
                page == 1 -> Outcome.Success(LiveHome(cards = listOf(first), hasMore = true))
                failSecond -> Outcome.Failure(AppError.Network("超时"))
                else -> Outcome.Success(LiveHome(cards = listOf(second), hasMore = false))
            }
            override suspend fun list(page: Int, parentAreaId: Long, areaId: Long) =
                Outcome.Success(emptyList<LiveCard>())
            override suspend fun followers() = Outcome.Success(emptyList<LiveFollower>())
        }
        val state = LivePageStateHolder(repo)
        state.ensureLoaded()
        state.loadMore()
        assertNotNull(state.loadMoreError)
        assertFalse(state.loadingMore)
        assertFalse(state.endReached)
        assertEquals(listOf(first), state.cards)

        failSecond = false
        state.loadMore()
        assertEquals(listOf(first, second), state.cards)
        assertEquals(null, state.loadMoreError)
        assertFalse(state.loadingMore)
        assertTrue(state.endReached)
    }

    @Test fun anchorRowMinHeightAdaptsToFontScale() {
        assertEquals(20f, liveAnchorRowMinHeightDp(1f), 0.01f)
        assertEquals(22f, liveAnchorRowMinHeightDp(1.2f), 0.01f)
        assertEquals(26.5f, liveAnchorRowMinHeightDp(1.5f), 0.01f)
    }

    @Test fun refreshDuringInFlightLoadMoreClearsLoadingMoreFlag() = runBlocking {
        val gate = CompletableDeferred<Unit>()
        var call = 0
        val repo = object : LiveDiscoverRepository {
            override suspend fun home(page: Int): Outcome<LiveHome> {
                call++
                return when {
                    page == 1 -> Outcome.Success(LiveHome(cards = listOf(card(1)), hasMore = true))
                    call == 2 -> {
                        gate.await()
                        Outcome.Success(LiveHome(cards = listOf(card(2)), hasMore = true))
                    }
                    else -> Outcome.Success(LiveHome(cards = listOf(card(3)), hasMore = false))
                }
            }
            override suspend fun list(page: Int, parentAreaId: Long, areaId: Long) =
                Outcome.Success(emptyList<LiveCard>())
            override suspend fun followers() = Outcome.Success(emptyList<LiveFollower>())
        }
        val state = LivePageStateHolder(repo)
        state.ensureLoaded()
        val staleLoadMore = async(start = CoroutineStart.UNDISPATCHED) { state.loadMore() }
        assertTrue(state.loadingMore)

        // 翻页未返回时触发刷新，新请求应立即接管并复位 loadingMore。
        state.refresh()
        assertFalse(state.loadingMore)

        gate.complete(Unit)
        staleLoadMore.await()
        assertFalse(state.loadingMore)
        assertEquals(listOf(card(1)), state.cards)

        // 后续翻页不能被卡死，应能正常加载新页并推进 endReached。
        state.loadMore()
        assertEquals(listOf(card(1), card(3)), state.cards)
        assertTrue(state.endReached)
    }
}

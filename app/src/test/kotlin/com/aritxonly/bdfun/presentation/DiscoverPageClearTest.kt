package com.aritxonly.bdfun.presentation

import com.aritxonly.bdfun.core.common.Outcome
import com.aritxonly.bdfun.core.domain.LiveDiscoverRepository
import com.aritxonly.bdfun.core.domain.PgcDiscoverRepository
import com.aritxonly.bdfun.core.model.live.LiveArea
import com.aritxonly.bdfun.core.model.live.LiveCard
import com.aritxonly.bdfun.core.model.live.LiveFollower
import com.aritxonly.bdfun.core.model.live.LiveHome
import com.aritxonly.bdfun.core.model.pgc.BangumiCard
import com.aritxonly.bdfun.presentation.live.LivePageStateHolder
import com.aritxonly.bdfun.presentation.pgc.BangumiPageStateHolder
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DiscoverPageClearTest {
    @Test fun livePageClearEmptiesStateNotifiesAndDropsStaleInflightResponse() = runBlocking {
        val gate = CompletableDeferred<Outcome<LiveHome>>()
        val followerUpdates = mutableListOf<List<LiveFollower>>()
        val repo = object : LiveDiscoverRepository {
            override suspend fun home(page: Int) = gate.await()
            override suspend fun list(page: Int, parentAreaId: Long, areaId: Long) = Outcome.Success(emptyList<LiveCard>())
            override suspend fun followers() = Outcome.Success(listOf(LiveFollower(1L, 2L, "u", "", "t")))
        }
        val holder = LivePageStateHolder(repo) { followerUpdates += it }

        val job = launch(start = CoroutineStart.UNDISPATCHED) { holder.ensureLoaded() }
        assertTrue(holder.loading)

        holder.clear()
        assertFalse(holder.loading)
        assertTrue(holder.followers.isEmpty())
        assertTrue(holder.areas.isEmpty())
        assertTrue(holder.cards.isEmpty())
        assertEquals(emptyList<LiveFollower>(), followerUpdates.last())

        gate.complete(
            Outcome.Success(
                LiveHome(
                    following = listOf(LiveFollower(1L, 2L, "stale", "")),
                    areas = listOf(LiveArea(1L, "area", 0L, 1L)),
                    cards = listOf(LiveCard(10L, "stale", "u", "", "area")),
                ),
            ),
        )
        job.join()
        assertTrue(holder.cards.isEmpty())
        assertTrue(holder.areas.isEmpty())
        assertTrue(holder.followers.isEmpty())
    }

    @Test fun bangumiPageClearEmptiesStateAndDropsStaleInflightResponse() = runBlocking {
        val gate = CompletableDeferred<Outcome<List<BangumiCard>>>()
        val repo = object : PgcDiscoverRepository {
            override suspend fun following(page: Int) = Outcome.Success(listOf(BangumiCard(1L, "f", "")))
            override suspend fun recommend(page: Int) = gate.await()
            override suspend fun timeline() = Outcome.Success(listOf(BangumiCard(2L, "t", "")))
            override suspend fun seasonIntro(seasonId: Long) = Outcome.Success("")
        }
        val holder = BangumiPageStateHolder(repo)

        val job = launch(start = CoroutineStart.UNDISPATCHED) { holder.ensureLoaded() }
        assertTrue(holder.loading)

        holder.clear()
        assertFalse(holder.loading)
        assertTrue(holder.following.isEmpty())
        assertTrue(holder.cards.isEmpty())
        assertTrue(holder.timeline.isEmpty())

        gate.complete(Outcome.Success(listOf(BangumiCard(3L, "stale", ""))))
        job.join()
        assertTrue(holder.cards.isEmpty())
        assertTrue(holder.following.isEmpty())
        assertTrue(holder.timeline.isEmpty())
    }

    @Test fun livePageDeduplicatesInitialAndLoadMoreAndStopsOnEmptyPageAfterDuplicateRetry() = runBlocking {
        val pageResponses = mapOf(
            1 to LiveHome(cards = listOf(LiveCard(1L, "a", "u", "", "g"), LiveCard(1L, "dup", "u", "", "g")), hasMore = true),
            2 to LiveHome(cards = listOf(LiveCard(1L, "dup", "u", "", "g"), LiveCard(2L, "b", "u", "", "g")), hasMore = true),
            3 to LiveHome(cards = listOf(LiveCard(1L, "dup", "u", "", "g"), LiveCard(2L, "dup", "u", "", "g")), hasMore = true),
            4 to LiveHome(cards = emptyList(), hasMore = true),
        )
        val repo = object : LiveDiscoverRepository {
            override suspend fun home(page: Int) = Outcome.Success(pageResponses.getValue(page))
            override suspend fun list(page: Int, parentAreaId: Long, areaId: Long) = Outcome.Success(emptyList<LiveCard>())
            override suspend fun followers() = Outcome.Success(emptyList<LiveFollower>())
        }
        val holder = LivePageStateHolder(repo)
        holder.ensureLoaded()
        assertEquals(listOf(1L), holder.cards.map { it.roomId })
        holder.loadMore()
        assertEquals(listOf(1L, 2L), holder.cards.map { it.roomId })
        holder.loadMore()
        assertEquals(listOf(1L, 2L), holder.cards.map { it.roomId })
    }

    @Test fun bangumiPageDeduplicatesInitialAndLoadMoreAndStopsOnAllDuplicatePage() = runBlocking {
        val pageResponses = mapOf(
            1 to listOf(BangumiCard(10L, "a", ""), BangumiCard(10L, "dup", "")),
            2 to listOf(BangumiCard(10L, "dup", ""), BangumiCard(20L, "b", "")),
            3 to listOf(BangumiCard(10L, "dup", ""), BangumiCard(20L, "dup", "")),
        )
        val repo = object : PgcDiscoverRepository {
            override suspend fun following(page: Int) = Outcome.Success(emptyList<BangumiCard>())
            override suspend fun recommend(page: Int) = Outcome.Success(pageResponses.getValue(page))
            override suspend fun timeline() = Outcome.Success(emptyList<BangumiCard>())
            override suspend fun seasonIntro(seasonId: Long) = Outcome.Success("")
        }
        val holder = BangumiPageStateHolder(repo)
        holder.ensureLoaded()
        assertEquals(listOf(10L), holder.cards.map { it.seasonId })
        holder.loadMore()
        assertEquals(listOf(10L, 20L), holder.cards.map { it.seasonId })
        holder.loadMore()
        assertEquals(listOf(10L, 20L), holder.cards.map { it.seasonId })
    }

    @Test fun liveAndBangumiExposeLoadMoreErrorAndClearOnRetrySuccess() = runBlocking {
        var failLive = false
        val liveRepo = object : LiveDiscoverRepository {
            override suspend fun home(page: Int) = if (page > 1 && failLive) {
                Outcome.Failure(com.aritxonly.bdfun.core.common.AppError.Network("boom"))
            } else {
                Outcome.Success(LiveHome(cards = listOf(LiveCard(page.toLong(), "r$page", "u", "", "g")), hasMore = true))
            }
            override suspend fun list(page: Int, parentAreaId: Long, areaId: Long) = Outcome.Success(emptyList<LiveCard>())
            override suspend fun followers() = Outcome.Success(emptyList<LiveFollower>())
        }
        val live = LivePageStateHolder(liveRepo)
        live.ensureLoaded()
        failLive = true
        live.loadMore()
        assertEquals("boom", live.loadMoreError)
        failLive = false
        live.loadMore()
        assertEquals(null, live.loadMoreError)
        assertEquals(listOf(1L, 2L), live.cards.map { it.roomId })

        var failBangumi = false
        val pgcRepo = object : PgcDiscoverRepository {
            override suspend fun following(page: Int) = Outcome.Success(emptyList<BangumiCard>())
            override suspend fun recommend(page: Int) = if (page > 1 && failBangumi) {
                Outcome.Failure(com.aritxonly.bdfun.core.common.AppError.Network("pgc-boom"))
            } else {
                Outcome.Success(listOf(BangumiCard(page.toLong(), "b$page", "")))
            }
            override suspend fun timeline() = Outcome.Success(emptyList<BangumiCard>())
            override suspend fun seasonIntro(seasonId: Long) = Outcome.Success("")
        }
        val pgc = BangumiPageStateHolder(pgcRepo)
        pgc.ensureLoaded()
        failBangumi = true
        pgc.loadMore()
        assertEquals("pgc-boom", pgc.loadMoreError)
        failBangumi = false
        pgc.loadMore()
        assertEquals(null, pgc.loadMoreError)
        assertEquals(listOf(1L, 2L), pgc.cards.map { it.seasonId })
    }
}

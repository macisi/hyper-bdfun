package com.aritxonly.bdfun.feature.pgc.application

import com.aritxonly.bdfun.core.common.Outcome
import com.aritxonly.bdfun.core.domain.PgcRankRepository
import com.aritxonly.bdfun.core.model.pgc.BangumiRankBoard
import com.aritxonly.bdfun.core.model.pgc.BangumiRankEntry
import com.aritxonly.bdfun.core.model.pgc.BangumiRankTab
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BangumiRankRetryTest {
    @Test fun leavingBeforeDirectoryArrivesAllowsNextVisitToRetry() = runBlocking {
        val started = CompletableDeferred<Unit>()
        var attempts = 0
        val repository = object : PgcRankRepository {
            override suspend fun tabs(indexId: Int): Outcome<List<BangumiRankTab>> {
                if (++attempts == 1) {
                    started.complete(Unit)
                    awaitCancellation()
                }
                return Outcome.Success(emptyList())
            }
            override suspend fun board(tab: BangumiRankTab) = error("没有榜单")
            override suspend fun vipSeasons(seasonType: Int) = Outcome.Success(emptySet<Long>())
        }
        val holder = BangumiRankStateHolder(repository, channelSpec = PgcRankChannelSpec(indexIds = listOf(1)))
        val first = launch { holder.ensureLoaded() }
        started.await()
        first.cancelAndJoin()
        assertFalse(holder.state.value.loading)
        holder.ensureLoaded()
        assertEquals(2, attempts)
        assertNotNull(holder.state.value.error)
    }

    @Test fun vipSeasonsAreAppliedBeforeFirstSectionLoadsAndCloseStopsWork() = runBlocking {
        val boardGate = CompletableDeferred<Unit>()
        val repository = object : PgcRankRepository {
            override suspend fun tabs(indexId: Int) = Outcome.Success(
                listOf(BangumiRankTab(1L, "热门榜", "oid")),
            )
            override suspend fun board(tab: BangumiRankTab): Outcome<BangumiRankBoard> {
                boardGate.complete(Unit)
                return Outcome.Success(
                    BangumiRankBoard(
                        note = "",
                        entries = listOf(BangumiRankEntry(1, 101L, "番剧A", "")),
                    ),
                )
            }
            override suspend fun vipSeasons(seasonType: Int) = Outcome.Success(setOf(101L))
        }
        val holder = BangumiRankStateHolder(
            repository = repository,
            channelSpec = PgcRankChannelSpec(indexIds = listOf(1), seasonTypes = listOf(1)),
            sectionDispatcher = Dispatchers.Unconfined,
        )
        try {
            holder.ensureLoaded()
            boardGate.await()
            withTimeout(2_000L) {
                while (holder.state.value.sections.firstOrNull()?.entries.isNullOrEmpty()) delay(10L)
            }
            assertTrue(holder.state.value.sections.first().entries.single().vip)
        } finally {
            holder.close()
        }
    }

    @Test fun splitsBangumiAndGuochuangIntoIndependentTabsAndLoadsOnSelect() = runBlocking {
        val fetchedBoards = mutableListOf<Long>()
        val repository = object : PgcRankRepository {
            override suspend fun tabs(indexId: Int) = when (indexId) {
                1 -> Outcome.Success(listOf(BangumiRankTab(10L, "热门番剧", "oid1"), BangumiRankTab(11L, "搞笑榜", "oid11")))
                else -> Outcome.Success(listOf(BangumiRankTab(40L, "热门国创", "oid4"), BangumiRankTab(41L, "搞笑榜", "oid41")))
            }

            override suspend fun board(tab: BangumiRankTab): Outcome<BangumiRankBoard> {
                fetchedBoards += tab.rankId
                return Outcome.Success(
                    BangumiRankBoard(
                        note = "",
                        entries = listOf(BangumiRankEntry(1, tab.rankId * 10, "作品${tab.rankId}", "")),
                    ),
                )
            }

            override suspend fun vipSeasons(seasonType: Int) = Outcome.Success(emptySet<Long>())
        }
        val holder = BangumiRankStateHolder(
            repository = repository,
            channelSpec = PgcRankChannelSpec(indexIds = listOf(1, 4), seasonTypes = listOf(1, 4)),
            sectionDispatcher = Dispatchers.Unconfined,
        )
        try {
            holder.ensureLoaded()
            assertEquals(listOf("番剧榜", "国创榜", "搞笑榜"), holder.state.value.sections.map { it.title })
            assertEquals(0, holder.state.value.selectedIndex)
            withTimeout(2_000L) {
                while (holder.state.value.sections[0].entries.isEmpty()) delay(10L)
            }
            assertEquals(listOf(10L), fetchedBoards)

            holder.selectSection(1)
            assertEquals(1, holder.state.value.selectedIndex)
            withTimeout(2_000L) {
                while (holder.state.value.sections[1].entries.isEmpty()) delay(10L)
            }
            assertEquals(listOf(10L, 40L), fetchedBoards)
            assertEquals("国创榜", holder.state.value.activeSection?.title)
        } finally {
            holder.close()
        }
    }
}

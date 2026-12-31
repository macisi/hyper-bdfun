package com.aritxonly.bdfun.feature.pgc.application

import com.aritxonly.bdfun.core.common.AppError
import com.aritxonly.bdfun.core.common.Outcome
import com.aritxonly.bdfun.core.domain.PgcRankRepository
import com.aritxonly.bdfun.core.model.pgc.BangumiRankBoard
import com.aritxonly.bdfun.core.model.pgc.BangumiRankEntry
import com.aritxonly.bdfun.core.model.pgc.BangumiRankTab
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BangumiRankBoardStateHolderTest {
    @Test fun loadsVipAndSwitchesTabsWithCacheAndStaleRaceGuard() = runBlocking {
        val slowTabEntered = CompletableDeferred<Unit>()
        val slowTabGate = CompletableDeferred<Unit>()
        var boardCalls = 0
        val tab1 = BangumiRankTab(1L, "番剧榜", "oid1")
        val tab2 = BangumiRankTab(2L, "国创榜", "oid2")
        val repository = object : PgcRankRepository {
            override suspend fun tabs(indexId: Int) = when (indexId) {
                1 -> Outcome.Success(listOf(tab1))
                else -> Outcome.Success(listOf(tab2))
            }

            override suspend fun board(tab: BangumiRankTab): Outcome<BangumiRankBoard> {
                boardCalls++
                if (tab.rankId == 2L && !slowTabGate.isCompleted) {
                    slowTabEntered.complete(Unit)
                    slowTabGate.await()
                }
                return Outcome.Success(
                    BangumiRankBoard(
                        note = "说明${tab.rankId}",
                        entries = listOf(BangumiRankEntry(1, tab.rankId * 100, "条目${tab.rankId}", "")),
                    ),
                )
            }

            override suspend fun vipSeasons(seasonType: Int) = Outcome.Success(setOf(100L))
        }
        val holder = BangumiRankBoardStateHolder(
            repository = repository,
            initialTab = tab1,
            initialTabs = listOf(tab1, tab2),
            channelSpec = PgcRankChannelSpec(seasonTypes = listOf(1)),
        )
        holder.ensureLoaded()
        assertEquals(listOf(100L), holder.state.value.entries.map { it.seasonId })
        assertTrue(holder.state.value.entries.single().vip)

        // 先切到慢速 tab2 并等其真正发起请求，再在未返回前切回缓存命中的 tab1：不应被慢请求覆盖。
        val slowJob = launch { holder.selectTab(1) }
        slowTabEntered.await()
        holder.selectTab(0)
        assertEquals(0, holder.state.value.selectedIndex)
        assertEquals("说明1", holder.state.value.note)
        slowTabGate.complete(Unit)
        slowJob.join()
        assertEquals(0, holder.state.value.selectedIndex)
        assertEquals(listOf(100L), holder.state.value.entries.map { it.seasonId })

        // 再正式切到 tab2 并切回 tab1（tab1 命中内存缓存，不新增请求）。
        holder.selectTab(1)
        assertEquals(listOf(200L), holder.state.value.entries.map { it.seasonId })
        val callsBeforeCachedSwitch = boardCalls
        holder.selectTab(0)
        assertEquals(callsBeforeCachedSwitch, boardCalls)
    }

    @Test fun refreshFailureKeepsEntriesAndRetryRecoversFromEmptyError() = runBlocking {
        var shouldFail = true
        val tab = BangumiRankTab(1L, "电影榜", "oid")
        val repository = object : PgcRankRepository {
            override suspend fun tabs(indexId: Int) = Outcome.Success(listOf(tab))
            override suspend fun board(tab: BangumiRankTab): Outcome<BangumiRankBoard> =
                if (shouldFail) Outcome.Failure(AppError.Network("超时"))
                else Outcome.Success(BangumiRankBoard("每日更新", listOf(BangumiRankEntry(1, 50L, "电影A", ""))))
            override suspend fun vipSeasons(seasonType: Int) = Outcome.Success(emptySet<Long>())
        }
        val holder = BangumiRankBoardStateHolder(repository, tab)
        holder.ensureLoaded()
        assertTrue(holder.state.value.entries.isEmpty())
        assertEquals("超时", holder.state.value.error)

        shouldFail = false
        holder.retry()
        assertEquals(listOf(50L), holder.state.value.entries.map { it.seasonId })
        assertNull(holder.state.value.error)

        shouldFail = true
        holder.refresh()
        assertEquals(listOf(50L), holder.state.value.entries.map { it.seasonId })
        assertEquals("超时", holder.state.value.error)
        assertFalse(holder.state.value.refreshing)
    }

    @Test fun failedVipRefreshPreservesCachedVipBadges() = runBlocking {
        var failVip = false
        val tab1 = BangumiRankTab(1L, "番剧榜", "oid1")
        val tab2 = BangumiRankTab(2L, "国创榜", "oid2")
        val repository = object : PgcRankRepository {
            override suspend fun tabs(indexId: Int) = Outcome.Success(listOf(tab1, tab2))
            override suspend fun board(tab: BangumiRankTab) = Outcome.Success(
                BangumiRankBoard("说明", listOf(BangumiRankEntry(1, tab.rankId * 100, "条目${tab.rankId}", ""))),
            )
            override suspend fun vipSeasons(seasonType: Int): Outcome<Set<Long>> =
                if (failVip) Outcome.Failure(AppError.Network("vip失败"))
                else Outcome.Success(setOf(100L, 200L))
        }
        val holder = BangumiRankBoardStateHolder(
            repository = repository,
            initialTab = tab1,
            initialTabs = listOf(tab1, tab2),
            channelSpec = PgcRankChannelSpec(seasonTypes = listOf(1)),
        )
        holder.ensureLoaded()
        assertTrue(holder.state.value.entries.single().vip)
        holder.selectTab(1)
        assertTrue(holder.state.value.entries.single().vip)

        failVip = true
        holder.refresh()
        assertTrue(holder.state.value.entries.single().vip)
        holder.selectTab(0)
        assertTrue(holder.state.value.entries.single().vip)
    }
}
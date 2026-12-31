package com.aritxonly.bdfun.feature.pgc.application

import com.aritxonly.bdfun.core.common.Outcome
import com.aritxonly.bdfun.core.domain.PgcRankRepository
import com.aritxonly.bdfun.core.model.pgc.BangumiRankBoard
import com.aritxonly.bdfun.core.model.pgc.BangumiRankEntry
import com.aritxonly.bdfun.core.model.pgc.BangumiRankTab
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** 单榜全量页的状态：支持多榜胶囊切换、大会员标记、下拉刷新与错误重试。 */
internal data class BangumiRankBoardUiState(
    val tabs: List<BangumiRankTab> = emptyList(),
    val selectedIndex: Int = 0,
    val note: String = "",
    val entries: List<BangumiRankEntry> = emptyList(),
    val loading: Boolean = false,
    val refreshing: Boolean = false,
    val error: String? = null,
) {
    val activeTab: BangumiRankTab?
        get() = tabs.getOrNull(selectedIndex) ?: tabs.firstOrNull()
}

internal class BangumiRankBoardStateHolder(
    private val repository: PgcRankRepository,
    initialTab: BangumiRankTab,
    initialTabs: List<BangumiRankTab> = listOf(initialTab),
    initialVipSeasons: Set<Long> = emptySet(),
    private val channelSpec: PgcRankChannelSpec = PgcRankChannelSpec(),
) {
    private val seedTabs = if (initialTabs.isEmpty()) listOf(initialTab)
    else if (initialTabs.any { it.sameTarget(initialTab) }) initialTabs
    else listOf(initialTab) + initialTabs

    private val initialSelected = seedTabs.indexOfFirst { it.sameTarget(initialTab) }.coerceAtLeast(0)

    private val mutableState = MutableStateFlow(
        BangumiRankBoardUiState(
            tabs = seedTabs,
            selectedIndex = initialSelected,
        ),
    )
    val state: StateFlow<BangumiRankBoardUiState> = mutableState.asStateFlow()

    private val boardCache = HashMap<Long, BangumiRankBoard>()
    private var vipSeasons: Set<Long> = initialVipSeasons
    private var requested = false
    private var token = 0

    suspend fun ensureLoaded() {
        if (requested) return
        requested = true
        val targetTab = mutableState.value.activeTab ?: return
        load(targetTab, forceRefresh = false, isUserRefresh = false)
    }

    suspend fun selectTab(index: Int) {
        val currentUi = mutableState.value
        val targetTab = currentUi.tabs.getOrNull(index) ?: return
        if (index == currentUi.selectedIndex && currentUi.entries.isNotEmpty() && currentUi.error == null) return

        val cached = boardCache[targetTab.rankId]
        if (cached != null) {
            token++
            mutableState.update {
                it.copy(
                    selectedIndex = index,
                    note = cached.note,
                    entries = applyVip(cached.entries),
                    loading = false,
                    refreshing = false,
                    error = null,
                )
            }
            return
        }

        mutableState.update {
            it.copy(
                selectedIndex = index,
                note = "",
                entries = emptyList(),
                error = null,
            )
        }
        requested = true
        load(targetTab, forceRefresh = false, isUserRefresh = false)
    }

    suspend fun refresh() {
        if (mutableState.value.refreshing) return
        val targetTab = mutableState.value.activeTab ?: return
        requested = true
        load(targetTab, forceRefresh = true, isUserRefresh = true)
    }

    suspend fun retry() {
        if (mutableState.value.loading) return
        val targetTab = mutableState.value.activeTab ?: return
        requested = true
        load(targetTab, forceRefresh = true, isUserRefresh = false)
    }

    private suspend fun load(
        targetTab: BangumiRankTab,
        forceRefresh: Boolean,
        isUserRefresh: Boolean,
    ) {
        token++
        val current = token
        val hasEntries = mutableState.value.entries.isNotEmpty()
        mutableState.update {
            it.copy(
                loading = !isUserRefresh || !hasEntries,
                refreshing = isUserRefresh && hasEntries,
                error = null,
            )
        }
        try {
            val needVip = (forceRefresh || vipSeasons.isEmpty()) && channelSpec.seasonTypes.isNotEmpty()
            val needDirectory = mutableState.value.tabs.size <= 1 && channelSpec.indexIds.isNotEmpty()

            val (boardResult, fetchedVip, fetchedDirectory) = coroutineScope {
                val boardDeferred = async { repository.board(targetTab) }
                val vipDeferred = async { if (needVip) repository.fetchVipSeasons(channelSpec.seasonTypes) else null }
                val dirDeferred = async { if (needDirectory) loadDirectoryTabs(targetTab) else null }
                Triple(boardDeferred.await(), vipDeferred.await(), dirDeferred.await())
            }
            if (current != token) return

            if (fetchedVip != null) {
                vipSeasons = fetchedVip.mergeInto(vipSeasons)
            }
            if (!fetchedDirectory.isNullOrEmpty()) {
                val nextIndex = fetchedDirectory.indexOfFirst { it.sameTarget(targetTab) }.let { idx ->
                    if (idx >= 0) idx else 0
                }
                val resolvedTabs = if (fetchedDirectory.any { it.sameTarget(targetTab) }) fetchedDirectory
                else listOf(targetTab) + fetchedDirectory
                mutableState.update { it.copy(tabs = resolvedTabs, selectedIndex = nextIndex) }
            }

            when (boardResult) {
                is Outcome.Success -> {
                    boardCache[targetTab.rankId] = boardResult.value
                    mutableState.update {
                        it.copy(
                            note = boardResult.value.note,
                            entries = applyVip(boardResult.value.entries),
                            error = null,
                        )
                    }
                }
                is Outcome.Failure -> {
                    val message = boardResult.error.readable()
                    mutableState.update {
                        if (isUserRefresh && it.entries.isNotEmpty()) it.copy(error = message)
                        else it.copy(note = "", entries = emptyList(), error = message)
                    }
                }
            }
        } finally {
            if (current == token) {
                mutableState.update { it.copy(loading = false, refreshing = false) }
            }
        }
    }

    private suspend fun loadDirectoryTabs(fallback: BangumiRankTab): List<BangumiRankTab> {
        val results = coroutineScope {
            channelSpec.indexIds.map { indexId -> async { repository.tabs(indexId) } }.awaitAll()
        }
        val tabLists = results.map { result ->
            if (result is Outcome.Success) result.value else emptyList()
        }
        if (tabLists.all { it.isEmpty() }) return listOf(fallback)
        return buildPgcRankSections(tabLists, channelSpec.indexIds, channelSpec.sectionSpecs)
            .mapNotNull { it.primaryTab }
            .ifEmpty { listOf(fallback) }
    }

    private fun applyVip(entries: List<BangumiRankEntry>): List<BangumiRankEntry> {
        if (vipSeasons.isEmpty()) return entries
        return entries.map { entry ->
            val shouldVip = entry.vip || entry.seasonId in vipSeasons
            if (shouldVip == entry.vip) entry else entry.copy(vip = shouldVip)
        }
    }

    private fun BangumiRankTab.sameTarget(other: BangumiRankTab): Boolean =
        rankId == other.rankId && oid == other.oid
}

package com.aritxonly.bdfun.feature.pgc.application

import com.aritxonly.bdfun.core.common.AppError
import com.aritxonly.bdfun.core.common.Outcome
import com.aritxonly.bdfun.core.domain.PgcRankRepository
import com.aritxonly.bdfun.core.model.pgc.BangumiRankEntry
import com.aritxonly.bdfun.core.model.pgc.BangumiRankTab
import com.aritxonly.bdfun.core.model.pgc.PgcRankChannel
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll

/** 排行榜的一节：榜名 + 对应榜单 Tab。 */
internal data class BangumiRankSection(
    val title: String,
    val tabs: List<BangumiRankTab>,
    val entries: List<BangumiRankEntry> = emptyList(),
    val loading: Boolean = false,
    val loaded: Boolean = false,
    val error: String? = null,
) {
    val key: String get() = "${title}-${tabs.joinToString("-") { it.rankId.toString() }}"
    val primaryTab: BangumiRankTab? get() = tabs.firstOrNull()?.copy(title = title)
}

/** 页面一次性需要的状态；展示层只读。 */
internal data class BangumiRankUiState(
    val sections: List<BangumiRankSection> = emptyList(),
    val selectedIndex: Int = 0,
    val loading: Boolean = false,
    val error: String? = null,
) {
    val activeSection: BangumiRankSection?
        get() = sections.getOrNull(selectedIndex) ?: sections.firstOrNull()
}

/** 影视榜的一节：从某个 index 的榜单里挑一条，换成更直观的大类标题。 */
internal data class BangumiRankSectionSpec(
    val title: String,
    val indexId: Int,
    /** null 表示取该 index 的第一条榜；否则取标题包含该文案的榜。 */
    val tabTitlePart: String? = null,
)

/**
 * 番剧/影视页「热门排行榜」状态。
 *
 * 目录是若干 index（番剧 1 / 国创 4；影视 2/5/3/7），通过顶部胶囊按需切换并懒加载单个子榜，
 * 避免纵向展开多条榜单导致同名剧集重复刷屏并压低推荐流首屏露出。
 */
internal class BangumiRankStateHolder(
    private val repository: PgcRankRepository,
    private val channelSpec: PgcRankChannelSpec = PgcRankChannel.Bangumi.toSpec(),
    sectionDispatcher: CoroutineDispatcher = Dispatchers.Main.immediate,
) {

    private val mutableState = MutableStateFlow(BangumiRankUiState())
    val state: StateFlow<BangumiRankUiState> = mutableState.asStateFlow()

    private var token = 0

    /**
     * 单节加载用它自己的作用域。
     *
     * 之前是挂在每个 item 的 `LaunchedEffect` 上：item 一滑出屏幕协程就被取消，
     * `loading` 停在 true 或者反复「取消-重启」，表现就是榜单一直空白。
     */
    private val sectionScope = CoroutineScope(SupervisorJob() + sectionDispatcher)

    /** 需要大会员的 season_id；榜单接口没有，靠网页榜单对照补。 */
    private var vipSeasons: Set<Long> = emptySet()

    fun cachedVipSeasons(): Set<Long> = vipSeasons

    fun currentTabs(): List<BangumiRankTab> =
        mutableState.value.sections.mapNotNull { it.primaryTab }

    suspend fun ensureLoaded() {
        if (!mutableState.value.loading) load()
    }

    suspend fun refresh() {
        if (mutableState.value.loading) return
        load(force = true)
    }

    fun selectSection(index: Int) {
        val sections = mutableState.value.sections
        if (index !in sections.indices) return
        if (mutableState.value.selectedIndex != index) {
            mutableState.update { it.copy(selectedIndex = index) }
        }
        ensureSection(index)
    }

    fun close() {
        token++
        sectionScope.cancel()
    }

    /** 切到哪一节就取哪一节；重复调用会被 loaded/loading 挡掉。 */
    fun ensureSection(index: Int) {
        val section = mutableState.value.sections.getOrNull(index) ?: return
        if (section.loaded || section.loading) return
        updateSection(index) { it.copy(loading = true, error = null) }
        val current = token
        sectionScope.launch { loadSection(index, section.tabs, current) }
    }

    /** 用户点「重试」：清掉错误再取一次。 */
    fun retrySection(index: Int) {
        updateSection(index) { it.copy(error = null, loading = false) }
        ensureSection(index)
    }

    private suspend fun loadSection(index: Int, tabs: List<BangumiRankTab>, current: Int) {
        try {
            var failure: String? = null
            val collected = ArrayList<BangumiRankEntry>()
            for (tab in tabs) {
                when (val result = repository.board(tab)) {
                    is Outcome.Success -> collected += result.value.entries
                    is Outcome.Failure -> failure = result.error.readable()
                }
            }
            if (current != token) return

            val merged = collected
                .distinctBy { it.seasonId }
                .sortedBy { it.rank }
                .mapIndexed { position, entry ->
                    entry.copy(rank = position + 1, vip = entry.seasonId in vipSeasons)
                }
            updateSection(index) {
                it.copy(
                    entries = merged,
                    loaded = merged.isNotEmpty(),
                    error = if (merged.isEmpty()) failure ?: "榜单加载失败" else null,
                )
            }
        } finally {
            if (current == token) updateSection(index) { if (it.loading) it.copy(loading = false) else it }
        }
    }

    private suspend fun load(force: Boolean = false) {
        if (!force && mutableState.value.sections.isNotEmpty()) return
        token++
        val current = token
        mutableState.update { it.copy(loading = true, error = null) }
        var activeIndex = 0
        try {
            val (results, fetchedVip) = kotlinx.coroutines.coroutineScope {
                val tabDeferreds = channelSpec.indexIds.map { async { repository.tabs(it) } }
                val vipDeferred = async { repository.fetchVipSeasons(channelSpec.seasonTypes) }
                tabDeferreds.awaitAll() to vipDeferred.await()
            }
            if (current != token) return

            val tabLists = results.map { result ->
                if (result is Outcome.Success) result.value else emptyList()
            }
            val failure = results.firstNotNullOfOrNull { result ->
                (result as? Outcome.Failure)?.error
            }
            if (tabLists.all { it.isEmpty() }) {
                mutableState.update {
                    it.copy(sections = emptyList(), selectedIndex = 0, error = failure?.readable() ?: "暂无榜单")
                }
                return
            }
            // 先写入大会员对照表再发布 sections，确保首屏节请求也能拿到最新 VIP 标记且旧请求不回写。
            vipSeasons = fetchedVip.mergeInto(vipSeasons)
            val newSections = buildPgcRankSections(tabLists, channelSpec.indexIds, channelSpec.sectionSpecs)
            mutableState.update { currentUi ->
                val clampedIndex = if (newSections.isEmpty()) 0 else currentUi.selectedIndex.coerceIn(newSections.indices)
                activeIndex = clampedIndex
                currentUi.copy(sections = newSections, selectedIndex = clampedIndex)
            }
        } finally {
            if (current == token) mutableState.update { it.copy(loading = false) }
        }

        if (current != token) return
        ensureSection(activeIndex)
    }

    private fun updateSection(index: Int, block: (BangumiRankSection) -> BangumiRankSection) {
        mutableState.update { current ->
            val sections = current.sections
            if (index !in sections.indices) return@update current
            current.copy(
                sections = sections.toMutableList().also { it[index] = block(it[index]) },
            )
        }
    }
}

internal fun buildPgcRankSections(
    tabLists: List<List<BangumiRankTab>>,
    indexIds: List<Int>,
    sectionSpecs: List<BangumiRankSectionSpec> = emptyList(),
): List<BangumiRankSection> {
    if (sectionSpecs.isNotEmpty()) {
        return sectionSpecs.mapNotNull { spec ->
            val listIndex = indexIds.indexOf(spec.indexId)
            val tabs = tabLists.getOrNull(listIndex).orEmpty()
            val tab = spec.tabTitlePart?.let { part -> tabs.firstOrNull { it.title.contains(part) } }
                ?: tabs.firstOrNull()
            tab?.let { BangumiRankSection(spec.title, listOf(it)) }
        }
    }
    if (tabLists.size == 1) {
        val tabs = tabLists[0]
        return tabs.distinctBy { it.title }.map { tab ->
            BangumiRankSection(title = tab.title, tabs = listOf(tab))
        }
    }
    val result = ArrayList<BangumiRankSection>(tabLists.sumOf { it.size })
    val seen = HashSet<String>()
    tabLists.forEachIndexed { idx, tabs ->
        val first = tabs.firstOrNull() ?: return@forEachIndexed
        val label = when (indexIds.getOrNull(idx)) {
            1 -> "番剧榜"
            4 -> "国创榜"
            else -> first.title
        }
        if (seen.add(label)) {
            result += BangumiRankSection(title = label, tabs = listOf(first))
        }
    }
    tabLists.forEach { tabs ->
        tabs.drop(1).forEach { tab ->
            if (seen.add(tab.title)) {
                result += BangumiRankSection(title = tab.title, tabs = listOf(tab))
            }
        }
    }
    return result
}

/**
 * 错误文案与直播页同款。放在这里而不是跨 feature 引用
 * `feature.live.application.readable()`，是为了不把两个 feature 绑在一起。
 */
internal fun AppError.readable(): String = when (this) {
    is AppError.RiskControl -> "请求被风控，稍后重试"
    AppError.LoginExpired -> "登录已失效"
    is AppError.Network -> message.ifBlank { "网络错误" }
    is AppError.Parsing -> "数据解析失败"
    is AppError.Unknown -> message.ifBlank { "加载失败" }
}

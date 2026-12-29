package com.aritxonly.bdfun.feature.pgc.application

import com.aritxonly.bdfun.core.common.Outcome
import com.aritxonly.bdfun.core.common.messageOr
import com.aritxonly.bdfun.core.domain.PgcFollowRepository
import com.aritxonly.bdfun.core.model.pgc.BangumiCard
import com.aritxonly.bdfun.core.model.pgc.PgcFollowStatus
import com.aritxonly.bdfun.core.model.pgc.PgcFollowType
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class PgcFollowTabState(
    val items: List<BangumiCard> = emptyList(),
    val total: Int = 0,
    val page: Int = 0,
    val hasMore: Boolean = false,
    val loaded: Boolean = false,
    val loading: Boolean = false,
    val loadingMore: Boolean = false,
    val error: String? = null,
)

data class PgcFollowUiState(
    val activeType: PgcFollowType = PgcFollowType.Bangumi,
    val activeStatus: PgcFollowStatus = PgcFollowStatus.All,
    val tabs: Map<Pair<PgcFollowType, PgcFollowStatus>, PgcFollowTabState> = emptyMap(),
) {
    val active: PgcFollowTabState get() = tabs[activeType to activeStatus] ?: PgcFollowTabState()
    fun totalFor(type: PgcFollowType): Int = tabs[type to activeStatus]?.total ?: 0
}

class PgcFollowStateHolder(
    private val repository: PgcFollowRepository,
    private val currentOwner: () -> Boolean,
    initialType: PgcFollowType = PgcFollowType.Bangumi,
) {
    private val mutable = MutableStateFlow(PgcFollowUiState(activeType = initialType))
    val state = mutable.asStateFlow()
    private val tokens = mutableMapOf<Pair<PgcFollowType, PgcFollowStatus>, Int>()

    suspend fun ensureLoaded() {
        val current = mutable.value.active
        if (!current.loaded && !current.loading) {
            loadPage(mutable.value.activeType, mutable.value.activeStatus, page = 1, append = false)
        }
    }

    suspend fun selectType(type: PgcFollowType) {
        if (mutable.value.activeType == type && mutable.value.active.loaded) return
        mutable.update { it.copy(activeType = type) }
        ensureLoaded()
    }

    suspend fun selectStatus(status: PgcFollowStatus) {
        if (mutable.value.activeStatus == status && mutable.value.active.loaded) return
        mutable.update { it.copy(activeStatus = status) }
        ensureLoaded()
    }

    suspend fun refresh() {
        loadPage(mutable.value.activeType, mutable.value.activeStatus, page = 1, append = false)
    }

    suspend fun loadMore() {
        val key = mutable.value.activeType to mutable.value.activeStatus
        val current = mutable.value.tabs[key] ?: return
        if (!current.hasMore || current.loading || current.loadingMore) return
        loadPage(key.first, key.second, page = current.page + 1, append = true)
    }

    private suspend fun loadPage(
        type: PgcFollowType,
        status: PgcFollowStatus,
        page: Int,
        append: Boolean,
    ) {
        if (!currentOwner()) return
        val key = type to status
        val token = (tokens[key] ?: 0) + 1
        tokens[key] = token
        updateTab(key) {
            it.copy(loading = !append, loadingMore = append, error = if (append) it.error else null)
        }
        try {
            val result = repository.followingPage(type = type, status = status, page = page, pageSize = 30)
            if (!currentOwner() || tokens[key] != token) return
            when (result) {
                is Outcome.Success -> updateTab(key) { current ->
                    val merged = if (append) {
                        (current.items + result.value.items).distinctBy { it.seasonId }
                    } else {
                        result.value.items
                    }
                    current.copy(
                        items = merged,
                        total = result.value.total,
                        page = page,
                        hasMore = result.value.hasMore,
                        loaded = true,
                        loading = false,
                        loadingMore = false,
                        error = null,
                    )
                }
                is Outcome.Failure -> updateTab(key) {
                    it.copy(
                        loading = false,
                        loadingMore = false,
                        error = result.error.messageOr("追番列表加载失败"),
                    )
                }
            }
        } finally {
            // 取消或异常退出时必须复位 loading/loadingMore，避免后续 loadMore/ensureLoaded 永久早退锁死。
            if (tokens[key] == token) {
                updateTab(key) { it.copy(loading = false, loadingMore = false) }
            }
        }
    }

    private fun updateTab(
        key: Pair<PgcFollowType, PgcFollowStatus>,
        transform: (PgcFollowTabState) -> PgcFollowTabState,
    ) {
        mutable.update { ui ->
            val current = ui.tabs[key] ?: PgcFollowTabState()
            ui.copy(tabs = ui.tabs + (key to transform(current)))
        }
    }
}

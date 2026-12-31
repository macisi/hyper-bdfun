package com.aritxonly.bdfun.feature.pgc.application

import com.aritxonly.bdfun.core.application.PagedLoadGuard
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
    val refreshing: Boolean = false,
    val error: String? = null,
    val lastFailedAppend: Boolean = false,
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
    private val loadGuard = PagedLoadGuard<Pair<PgcFollowType, PgcFollowStatus>>()

    suspend fun ensureLoaded() {
        val current = mutable.value.active
        if (!current.loaded && !current.loading) {
            loadPage(mutable.value.activeType, mutable.value.activeStatus, page = 1, append = false, isRefresh = false)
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
        loadPage(mutable.value.activeType, mutable.value.activeStatus, page = 1, append = false, isRefresh = true)
    }

    suspend fun retry() {
        val active = mutable.value.active
        if (active.items.isNotEmpty() && active.lastFailedAppend && active.hasMore) {
            loadMore()
        } else {
            refresh()
        }
    }

    suspend fun loadMore() {
        val key = mutable.value.activeType to mutable.value.activeStatus
        val current = mutable.value.tabs[key] ?: return
        if (!current.hasMore || current.loading || current.loadingMore || current.refreshing) return
        loadPage(key.first, key.second, page = current.page + 1, append = true, isRefresh = false)
    }

    private suspend fun loadPage(
        type: PgcFollowType,
        status: PgcFollowStatus,
        page: Int,
        append: Boolean,
        isRefresh: Boolean,
    ) {
        val key = type to status
        loadGuard.run(
            key = key,
            isOwnerValid = currentOwner,
            onStart = {
                updateTab(key) {
                    val keepListForRefresh = isRefresh && it.items.isNotEmpty()
                    it.copy(
                        loading = !append && !keepListForRefresh,
                        loadingMore = append,
                        refreshing = keepListForRefresh,
                        error = null,
                    )
                }
            },
            fetch = { repository.followingPage(type = type, status = status, page = page, pageSize = 30) },
            onSuccess = { data ->
                updateTab(key) { current ->
                    val merged = if (append) {
                        (current.items + data.items).distinctBy { it.seasonId }
                    } else {
                        data.items
                    }
                    current.copy(
                        items = merged,
                        total = data.total,
                        page = page,
                        hasMore = data.hasMore,
                        loaded = true,
                        loading = false,
                        loadingMore = false,
                        refreshing = false,
                        error = null,
                        lastFailedAppend = false,
                    )
                }
            },
            onFailure = { error ->
                updateTab(key) {
                    it.copy(
                        loading = false,
                        loadingMore = false,
                        refreshing = false,
                        error = error.messageOr("追番列表加载失败"),
                        lastFailedAppend = append,
                    )
                }
            },
            onFinish = {
                updateTab(key) { it.copy(loading = false, loadingMore = false, refreshing = false) }
            },
        )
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

package com.aritxonly.bdfun.feature.home.application

import com.aritxonly.bdfun.core.application.*
import com.aritxonly.bdfun.core.common.*
import com.aritxonly.bdfun.core.domain.*
import com.aritxonly.bdfun.core.model.video.VideoItem
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.*

/** 这是首页状态模板：不可变 UiState + StateFlow，界面事件只调用这里的动作。 */
internal class HomeFeedStateHolder(
    private val feed: FeedRepository,
    private val videos: VideoRepository,
    private val optimizer: RecommendationOptimizer? = null,
    private val cache: HomeFeedCache? = null,
    private val requestTimeoutMs: Long = 12_000,
    private val backgroundScope: CoroutineScope? = null,
    private val now: () -> Long = System::currentTimeMillis,
    alignmentColumns: Int = 1,
) : StateHolder<HomeFeedUiState> {
    private val mutable = MutableStateFlow(HomeFeedUiState())
    override val state: StateFlow<HomeFeedUiState> = mutable.asStateFlow()
    /** 首屏缓存可用或首个当前请求已结算；模式切换只清 loading，不能代替这个状态。 */
    private val mutableFirstScreenReady = MutableStateFlow(false)
    val firstScreenReady: StateFlow<Boolean> = mutableFirstScreenReady.asStateFlow()
    private val firstLoad = Mutex()
    private val exclusions = RecommendationExclusions()
    private val exposedBvids = HashSet<String>()
    private val resolvedCategories = ConcurrentHashMap<String, String>()
    private val resolvingCategories = ConcurrentHashMap.newKeySet<String>()
    private val pendingDismisses = mutableMapOf<String, PendingDismiss>()
    private var page = 1
    private var refreshBatch = 0
    private var nextBannerId = 0L
    private var cacheShownAt = 0L
    private var started = false
    private var interactedBeforeInitialNetwork = false
    private var generation = 0L
    private var closed = false
    private var resetOnRefresh = false
    private var alignmentColumns = alignmentColumns.coerceAtLeast(1)

    private data class Batch(val items: List<VideoItem>, val rawEmpty: Boolean)
    private data class PendingDismiss(
        val video: VideoItem, val creator: Boolean, val category: String?,
        val undo: (suspend () -> Outcome<Unit>)? = null,
    )

    private fun newBanner(kind: HomeFeedBannerKind) = HomeFeedBanner(++nextBannerId, kind)
    private fun current(ticket: Long, mode: RecommendationTicket?) =
        !closed && ticket == generation && (mode == null || optimizer?.valid(mode) == true)

    fun setAlignmentColumns(columns: Int) {
        val normalized = columns.coerceAtLeast(1)
        if (closed || alignmentColumns == normalized) return
        alignmentColumns = normalized
        mutable.update { it.realignForColumns(normalized, exclusions) }
    }

    fun modeChanged() {
        if (closed) return
        generation++
        resetOnRefresh = true
        refreshBatch = 0
        cacheShownAt = 0L
        interactedBeforeInitialNetwork = false
        mutable.update {
            it.copy(loading = false, refreshing = false, loadingMore = false,
                carryOver = emptyList(), pendingFresh = emptyList(), banner = null,
                meta = it.meta.copy(endReached = false))
        }
        if (mutable.value.videos.isEmpty()) requestRefresh()
    }

    fun expose(video: VideoItem, ticket: RecommendationTicket) {
        if (closed) return
        synchronized(exposedBvids) { exposedBvids.add(video.bvid) }
        optimizer?.expose(video, ticket)
    }

    fun open(video: VideoItem) {
        if (closed) return
        if (!started) interactedBeforeInitialNetwork = true
        synchronized(exposedBvids) { exposedBvids.add(video.bvid) }
        optimizer?.open(video)
    }

    fun exposureTicket() = optimizer?.ticket()

    fun close() {
        if (closed) return
        closed = true
        generation++
        pendingDismisses.clear()
        synchronized(exposedBvids) { exposedBvids.clear() }
        mutable.update { it.copy(loading = false, refreshing = false, loadingMore = false) }
    }

    fun requestRefresh() {
        if (!closed) mutable.update { it.copy(meta = it.meta.copy(refreshRequest = it.refreshRequest + 1)) }
    }

    fun clearBanner(id: Long) {
        if (!closed) mutable.update { if (it.banner?.id == id) it.copy(banner = null) else it }
    }

    fun dismissRecommendation(
        video: VideoItem, creator: Boolean = false, category: String? = null,
        undo: (suspend () -> Outcome<Unit>)? = null,
    ) {
        if (closed) return
        if (!started) interactedBeforeInitialNetwork = true
        pendingDismisses[video.bvid] = PendingDismiss(video, creator, category, undo)
        mutable.update { it.filterExcluded(exclusions) }
    }

    /** 撤销条超时或刷新前：把待决卡片正式排除，并对屏外未曝光同类推荐降权。 */
    fun commitDismissed(bvid: String? = null, lastVisibleIndex: Int = Int.MAX_VALUE) {
        if (closed || pendingDismisses.isEmpty()) return
        val committed = if (bvid != null) listOfNotNull(pendingDismisses.remove(bvid))
        else pendingDismisses.values.toList().also { pendingDismisses.clear() }
        if (committed.isEmpty()) return
        committed.forEach { exclusions.exclude(it.video, it.creator, it.category) }
        val dismissedVideos = committed.map { it.video }
        val stillPendingIds = pendingDismisses.keys.toSet()
        val exposedSnapshot = synchronized(exposedBvids) { exposedBvids.toSet() }
        mutable.update { old ->
            old.commitDismissedWithDemotionAligned(
                exclusions, dismissedVideos, exposedSnapshot, lastVisibleIndex, stillPendingIds, alignmentColumns,
            )
        }
    }

    suspend fun undoDismissed(bvid: String): Outcome<Unit> {
        if (closed) return Outcome.Success(Unit)
        val pending = pendingDismisses[bvid] ?: return Outcome.Success(Unit)
        val undo = pending.undo ?: return Outcome.Success(Unit).also { pendingDismisses.remove(bvid) }
        return try {
            when (val result = undo()) {
                is Outcome.Success -> result.also { pendingDismisses.remove(bvid) }
                is Outcome.Failure -> result
            }
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (error: Exception) {
            Outcome.Failure(AppError.Unknown(error.message ?: "撤销失败，请重试"))
        }
    }

    suspend fun ensureLoaded(isAtTop: Boolean = true): Unit = ensureLoaded { isAtTop }

    suspend fun ensureLoaded(isAtTop: () -> Boolean) = firstLoad.withLock {
        if (closed || started) return@withLock
        val mode = optimizer?.ticket()
        val ticket = ++generation
        mutable.update { it.copy(loading = true, error = null, meta = it.meta.copy(loadMoreError = null, empty = false)) }
        try {
            var hadCached = mutable.value.videos.isNotEmpty()
            if (!hadCached) {
                val saved = (cache?.read() as? Outcome.Success)?.value.orEmpty().filter(exclusions::accepts)
                if (current(ticket, mode) && saved.isNotEmpty()) {
                    val aligned = alignSection(saved, alignmentColumns, flush = false)
                    val slice = trimVideosWithBoundary(aligned.shown, null, alignmentColumns = alignmentColumns)
                    cacheShownAt = now()
                    interactedBeforeInitialNetwork = false
                    hadCached = true
                    mutable.update { it.copy(videos = slice.videos, carryOver = aligned.carryOver, loading = false) }
                    mutableFirstScreenReady.value = true
                }
            } else if (cacheShownAt == 0L) { cacheShownAt = now(); interactedBeforeInitialNetwork = false }
            when (val result = recommendations(1, ticket, mode)) {
                is Outcome.Failure -> if (current(ticket, mode)) mutable.update { it.copy(error = result.error) }
                is Outcome.Success -> if (current(ticket, mode)) {
                    applyInitialNetworkItems(result.value.items.distinctBy { it.bvid }, hadCached, isAtTop)
                }
            }
        } finally {
            if (current(ticket, mode)) {
                mutable.update { it.copy(loading = false, refreshing = false) }
                if (currentCoroutineContext().isActive) mutableFirstScreenReady.value = true
            }
        }
    }

    private suspend fun applyInitialNetworkItems(distinct: List<VideoItem>, hadCached: Boolean, isAtTop: () -> Boolean) {
        if (distinct.isEmpty()) {
            mutable.update { it.copy(meta = it.meta.copy(empty = it.videos.isEmpty())) }
            return
        }
        page = 1; started = true
        val currentVideos = mutable.value.videos
        val existingIds = currentVideos.mapTo(HashSet()) { it.bvid }
        val unseen = distinct.filter { it.bvid !in existingIds }
        if (shouldDeferColdStartFresh(hadCached, currentVideos.isNotEmpty(), isAtTop(), interactedBeforeInitialNetwork, now() - cacheShownAt)) {
            if (unseen.isNotEmpty()) mutable.update {
                it.copy(pendingFresh = unseen, banner = newBanner(HomeFeedBannerKind.PendingFresh(unseen.size)),
                    meta = it.meta.copy(endReached = false, empty = false))
            }
            return
        }
        val aligned = alignSection(distinct, alignmentColumns, flush = false)
        val shown = aligned.shown
        val same = currentVideos.size == shown.size && currentVideos.indices.all { currentVideos[it].bvid == shown[it].bvid }
        val slice = trimVideosWithBoundary(if (same) currentVideos else shown, null, alignmentColumns = alignmentColumns)
        mutable.update {
            it.copy(videos = slice.videos, carryOver = aligned.carryOver, pendingFresh = emptyList(), banner = null,
                meta = it.meta.copy(endReached = false, empty = false))
        }
        if (slice.videos.isNotEmpty()) mutableFirstScreenReady.value = true
        if (if (currentVideos.isEmpty()) slice.videos.isNotEmpty() else unseen.isNotEmpty()) cache?.write(slice.videos)
    }

    fun applyPendingFresh() {
        if (closed) return
        var cacheItems: List<VideoItem> = emptyList()
        mutable.update { old ->
            val applied = old.applyPendingFreshVideosAligned(exclusions, alignmentColumns)
            if (applied.freshCount > 0) cacheItems = applied.state.videos
            applied.state
        }
        if (cacheItems.isNotEmpty() && cache != null) {
            (backgroundScope ?: CoroutineScope(Dispatchers.Unconfined)).launch(start = CoroutineStart.UNDISPATCHED) {
                cache.write(cacheItems)
            }
        }
    }

    suspend fun refresh() {
        if (closed || mutable.value.refreshing) return
        commitDismissed()
        val mode = optimizer?.ticket()
        val ticket = ++generation
        val baselineIds = if (resetOnRefresh) emptySet() else mutable.value.videos.mapTo(HashSet()) { it.bvid }
        mutable.update {
            it.copy(refreshing = true, loadingMore = false, error = null, banner = null,
                meta = it.meta.copy(loadMoreError = null, filteredPage = false, empty = false))
        }
        try {
            var result = refreshRecommendations(++refreshBatch, ticket, mode)
            if (baselineIds.isNotEmpty() && current(ticket, mode) &&
                result is Outcome.Success && result.value.items.none { it.bvid !in baselineIds }
            ) {
                result = refreshRecommendations(++refreshBatch, ticket, mode)
            }
            when (result) {
                is Outcome.Failure -> if (current(ticket, mode)) mutable.update { old ->
                    val errBanner = if (old.videos.isNotEmpty()) {
                        newBanner(HomeFeedBannerKind.RefreshError(result.error.messageOr("刷新失败，请稍后重试")))
                    } else null
                    old.copy(error = result.error, banner = errBanner)
                }
                is Outcome.Success -> if (current(ticket, mode)) handleRefreshSuccess(result.value.items)
            }
        } finally {
            if (current(ticket, mode)) {
                mutable.update { it.copy(refreshing = false) }
                if (currentCoroutineContext().isActive) mutableFirstScreenReady.value = true
            }
        }
    }

    private suspend fun handleRefreshSuccess(rawItems: List<VideoItem>) {
        val items = rawItems.distinctBy { it.bvid }
        if (items.isNotEmpty()) started = true
        var freshCount = 0
        var cacheItems: List<VideoItem> = emptyList()
        mutable.update { old ->
            val reset = resetOnRefresh
            if (reset) { page = 1; synchronized(exposedBvids) { exposedBvids.clear() } }
            resetOnRefresh = false
            val applied = old.applyRefreshedVideosAligned(items, reset, alignmentColumns, exclusions, ::newBanner)
            freshCount = applied.freshCount
            cacheItems = applied.state.videos
            applied.state
        }
        if (items.isNotEmpty()) mutableFirstScreenReady.value = true
        if (freshCount > 0) cache?.write(cacheItems)
    }

    suspend fun loadMore() {
        val current = mutable.value
        if (closed || current.loadingMore || current.endReached || current.loading || current.refreshing) return
        val mode = optimizer?.ticket()
        val ticket = generation
        var next = page + 1
        mutable.update { it.copy(loadingMore = true, meta = it.meta.copy(loadMoreError = null, filteredPage = false)) }
        try {
            var result = recommendations(next, ticket, mode)
            var extra = 0
            val initialVideos = mutable.value.videos
            val initialIds by lazy(LazyThreadSafetyMode.NONE) { initialVideos.mapTo(HashSet()) { it.bvid } }
            while (extra < 2 && optimizer?.state?.value?.enabled == true && current(ticket, mode) &&
                result is Outcome.Success && result.value.items.none { it.bvid !in initialIds }
            ) {
                extra++; next++; result = recommendations(next, ticket, mode)
            }
            when (result) {
                is Outcome.Failure -> if (current(ticket, mode)) mutable.update { it.copy(meta = it.meta.copy(loadMoreError = result.error)) }
                is Outcome.Success -> if (current(ticket, mode)) {
                    page = next
                    mutable.update {
                        it.applyAppendedPageVideosAligned(
                            result.value.items, result.value.rawEmpty, initialVideos, initialIds,
                            optimizer?.state?.value?.enabled == true, exclusions, alignmentColumns,
                        )
                    }
                }
            }
        } finally {
            if (current(ticket, mode)) mutable.update { it.copy(loadingMore = false) }
        }
    }

    private suspend fun recommendations(page: Int, ticket: Long, mode: RecommendationTicket?): Outcome<Batch> =
        withTimeoutOrNull(requestTimeoutMs) { loadBatch(ticket, mode) { feed.recommend(page) } }
            ?: Outcome.Failure(AppError.Network("网络较慢，请稍后重试"))

    private suspend fun refreshRecommendations(batch: Int, ticket: Long, mode: RecommendationTicket?): Outcome<Batch> =
        withTimeoutOrNull(requestTimeoutMs) { loadBatch(ticket, mode) { feed.recommendRefresh(batch) } }
            ?: Outcome.Failure(AppError.Network("网络较慢，请稍后重试"))

    private suspend fun loadBatch(
        ticket: Long, mode: RecommendationTicket?, fetch: suspend () -> Outcome<List<VideoItem>>,
    ): Outcome<Batch> {
        val items = when (val result = fetch()) {
            is Outcome.Failure -> return result
            is Outcome.Success -> result.value
        }
        currentCoroutineContext().ensureActive()
        if (resolvedCategories.size > 1_000) resolvedCategories.clear()
        items.forEach { if (it.bvid.isNotBlank() && it.categoryName.isNotBlank()) resolvedCategories[it.bvid] = it.categoryName }
        val hydrated = hydrateCachedCategories(items, resolvedCategories)
        val candidates = if (exclusions.hasCategories && hydrated.any { it.categoryName.isBlank() }) {
            val scope = backgroundScope
            if (scope == null) resolveMissingCategories(hydrated) else {
                val unresolved = hydrated.filter { it.categoryName.isBlank() && exclusions.accepts(it) }
                if (unresolved.isNotEmpty()) launchBackgroundCategoryResolution(scope, unresolved, ticket, mode)
                hydrated
            }
        } else hydrated
        val filtered = candidates.filter(exclusions::accepts)
        val rankTicket = optimizer?.ticket()
        val ranked = if (rankTicket == null) filtered else withContext(Dispatchers.Default) {
            optimizer.rank(filtered, mutable.value.videos, rankTicket)
        }
        return Outcome.Success(Batch(ranked, items.isEmpty()))
    }

    private fun launchBackgroundCategoryResolution(
        scope: CoroutineScope, items: List<VideoItem>, ticket: Long, mode: RecommendationTicket?,
    ) {
        val targets = items.filter {
            it.bvid.isNotBlank() && !resolvedCategories.containsKey(it.bvid) && resolvingCategories.add(it.bvid)
        }
        if (targets.isEmpty()) return
        scope.launch {
            try {
                val resolved = resolveMissingCategories(targets)
                if (current(ticket, mode) && resolved.any { it.categoryName.isNotBlank() }) {
                    mutable.update { state ->
                        state.copy(
                            videos = hydrateCachedCategories(state.videos, resolvedCategories),
                            carryOver = hydrateCachedCategories(state.carryOver, resolvedCategories),
                            pendingFresh = hydrateCachedCategories(state.pendingFresh, resolvedCategories),
                        ).filterExcludedAligned(exclusions, alignmentColumns)
                    }
                }
            } finally {
                targets.forEach { resolvingCategories.remove(it.bvid) }
            }
        }
    }

    private suspend fun resolveMissingCategories(items: List<VideoItem>): List<VideoItem> = coroutineScope {
        val limit = Semaphore(3)
        val pending = items.map { video ->
            if (video.categoryName.isNotBlank() || resolvedCategories.containsKey(video.bvid)) null else async {
                limit.withPermit {
                    when (val detail = videos.videoDetail(video.bvid)) {
                        is Outcome.Success -> {
                            val tname = detail.value.tname
                            if (tname.isNotBlank() && video.bvid.isNotBlank()) resolvedCategories[video.bvid] = tname
                            video.copy(extras = video.extras.copy(categoryName = tname))
                        }
                        is Outcome.Failure -> video
                    }
                }
            }
        }
        items.mapIndexed { index, video ->
            pending[index]?.await() ?: resolvedCategories[video.bvid]?.let { cached ->
                if (video.categoryName.isBlank()) video.copy(extras = video.extras.copy(categoryName = cached)) else video
            } ?: video
        }
    }
}

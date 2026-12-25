package com.aritxonly.bdfun.feature.home.application

import com.aritxonly.bdfun.core.common.AppError
import com.aritxonly.bdfun.core.domain.RecommendationExclusions
import com.aritxonly.bdfun.core.model.video.VideoItem

internal data class HomeFeedUiState(
    val videos: List<VideoItem> = emptyList(),
    val carryOver: List<VideoItem> = emptyList(),
    val loading: Boolean = true,
    val refreshing: Boolean = false,
    val loadingMore: Boolean = false,
    val error: AppError? = null,
    val refreshBoundary: Int? = null,
    val pendingFresh: List<VideoItem> = emptyList(),
    val banner: HomeFeedBanner? = null,
    val meta: HomeFeedPagingMeta = HomeFeedPagingMeta(),
) : com.aritxonly.bdfun.core.application.UiState {
    val loadMoreError: AppError? get() = meta.loadMoreError
    val endReached: Boolean get() = meta.endReached
    val filteredPage: Boolean get() = meta.filteredPage
    val empty: Boolean get() = meta.empty
    val refreshRequest: Int get() = meta.refreshRequest
    val scrollRevision: Long get() = meta.scrollRevision
}

internal data class HomeFeedPagingMeta(
    val loadMoreError: AppError? = null,
    val endReached: Boolean = false,
    val filteredPage: Boolean = false,
    val empty: Boolean = false,
    val refreshRequest: Int = 0,
    val scrollRevision: Long = 0,
)

const val MAX_HOME_FEED_VIDEOS = 240
const val COLD_START_DIRECT_REPLACE_WINDOW_MS = 3_000L
const val STALE_REFRESH_THRESHOLD_MS = 15 * 60_000L

internal fun shouldDeferColdStartFresh(
    hadCached: Boolean,
    hasCurrentVideos: Boolean,
    isAtTop: Boolean,
    userInteracted: Boolean,
    elapsedSinceCacheShownMs: Long,
    directReplaceWindowMs: Long = COLD_START_DIRECT_REPLACE_WINDOW_MS,
): Boolean {
    if (!hadCached || !hasCurrentVideos) return false
    return !isAtTop || userInteracted || elapsedSinceCacheShownMs > directReplaceWindowMs
}

sealed interface HomeFeedBannerKind {
    data class PendingFresh(val count: Int) : HomeFeedBannerKind
    data class Updated(val count: Int) : HomeFeedBannerKind
    data object NoNewContent : HomeFeedBannerKind
    data class RefreshError(val message: String) : HomeFeedBannerKind
}

data class HomeFeedBanner(
    val id: Long,
    val kind: HomeFeedBannerKind,
)

data class HomeFeedWindowSlice(
    val videos: List<VideoItem>,
    val refreshBoundary: Int?,
)

fun trimVideosWithBoundary(
    videos: List<VideoItem>,
    refreshBoundary: Int? = null,
    maxVideos: Int = MAX_HOME_FEED_VIDEOS,
    keepHead: Boolean = true,
    alignmentColumns: Int = 1,
): HomeFeedWindowSlice {
    val rawLimit = maxVideos.coerceAtLeast(1)
    val cols = alignmentColumns.coerceAtLeast(1)
    val limit = if (cols > 1 && rawLimit >= cols) (rawLimit / cols) * cols else rawLimit
    if (videos.size <= limit) {
        return HomeFeedWindowSlice(videos, refreshBoundary?.takeIf { it in 1 until videos.size })
    }
    return if (keepHead) {
        val trimmed = videos.take(limit)
        HomeFeedWindowSlice(trimmed, refreshBoundary?.takeIf { it in 1 until trimmed.size })
    } else {
        val trimmed = videos.takeLast(limit)
        val dropped = videos.size - trimmed.size
        HomeFeedWindowSlice(trimmed, refreshBoundary?.minus(dropped)?.takeIf { it in 1 until trimmed.size })
    }
}

fun demoteUnexposedSimilarVideos(
    videos: List<VideoItem>,
    dismissed: List<VideoItem>,
    exposedBvids: Set<String> = emptySet(),
    lastVisibleIndex: Int = Int.MAX_VALUE,
    refreshBoundary: Int? = null,
    protectedBvids: Set<String> = emptySet(),
): HomeFeedWindowSlice {
    if (videos.isEmpty() || dismissed.isEmpty() || lastVisibleIndex >= videos.lastIndex) {
        return HomeFeedWindowSlice(videos, refreshBoundary?.takeIf { it in 1 until videos.size })
    }
    val splitIndex = (lastVisibleIndex + 1).coerceIn(0, videos.size)
    val dismissedOwners = dismissed.mapNotNullTo(HashSet()) { item -> item.ownerMid.takeIf { it > 0L } }
    val dismissedCategories = dismissed.mapNotNullTo(HashSet()) { item ->
        item.categoryName.takeIf { it.isNotBlank() }
    }
    if (dismissedOwners.isEmpty() && dismissedCategories.isEmpty()) {
        return HomeFeedWindowSlice(videos, refreshBoundary?.takeIf { it in 1 until videos.size })
    }
    val keptOffscreen = ArrayList<VideoItem>(videos.size - splitIndex)
    val demotedOffscreen = ArrayList<VideoItem>()
    var demotedBeforeBoundary = 0
    for (index in splitIndex until videos.size) {
        val candidate = videos[index]
        val isProtected = candidate.bvid in exposedBvids || candidate.bvid in protectedBvids
        val isSimilar = (candidate.ownerMid > 0L && candidate.ownerMid in dismissedOwners) ||
            (candidate.categoryName.isNotBlank() && candidate.categoryName in dismissedCategories)
        if (!isProtected && isSimilar) {
            demotedOffscreen += candidate
            if (refreshBoundary != null && index < refreshBoundary) demotedBeforeBoundary++
        } else {
            keptOffscreen += candidate
        }
    }
    if (demotedOffscreen.isEmpty()) {
        return HomeFeedWindowSlice(videos, refreshBoundary?.takeIf { it in 1 until videos.size })
    }
    val reordered = buildList(videos.size) {
        addAll(videos.subList(0, splitIndex))
        addAll(keptOffscreen)
        addAll(demotedOffscreen)
    }
    val adjustedBoundary = refreshBoundary?.minus(demotedBeforeBoundary)?.takeIf { it in 1 until reordered.size }
    return HomeFeedWindowSlice(reordered, adjustedBoundary)
}

internal fun HomeFeedUiState.filterExcluded(exclusions: RecommendationExclusions): HomeFeedUiState {
    val filtered = videos.filter(exclusions::accepts)
    val boundary = refreshBoundary?.let { videos.take(it).count(exclusions::accepts) }
    val filteredPending = if (pendingFresh.isEmpty()) emptyList() else pendingFresh.filter(exclusions::accepts)
    val nextBanner = banner?.let { active ->
        if (active.kind is HomeFeedBannerKind.PendingFresh) {
            if (filteredPending.isEmpty()) null else active.copy(kind = HomeFeedBannerKind.PendingFresh(filteredPending.size))
        } else active
    }
    return copy(
        videos = filtered,
        refreshBoundary = boundary?.takeIf { it in 1 until filtered.size },
        pendingFresh = filteredPending,
        banner = nextBanner,
    )
}

internal fun HomeFeedUiState.commitDismissedWithDemotion(
    exclusions: RecommendationExclusions,
    dismissedVideos: List<VideoItem>,
    exposedBvids: Set<String>,
    lastVisibleIndex: Int,
    protectedBvids: Set<String>,
): HomeFeedUiState {
    val removedVisible = if (lastVisibleIndex == Int.MAX_VALUE || lastVisibleIndex < 0) 0 else {
        videos.take((lastVisibleIndex + 1).coerceAtMost(videos.size)).count { !exclusions.accepts(it) }
    }
    val effectiveVisible = if (lastVisibleIndex == Int.MAX_VALUE) Int.MAX_VALUE else lastVisibleIndex - removedVisible
    val filtered = filterExcluded(exclusions)
    val reordered = demoteUnexposedSimilarVideos(
        filtered.videos, dismissedVideos, exposedBvids, effectiveVisible, filtered.refreshBoundary, protectedBvids,
    )
    return filtered.copy(videos = reordered.videos, refreshBoundary = reordered.refreshBoundary)
}

internal data class AppliedRefreshResult(
    val state: HomeFeedUiState,
    val freshCount: Int,
)

internal fun HomeFeedUiState.applyPendingFreshVideos(exclusions: RecommendationExclusions): AppliedRefreshResult {
    if (pendingFresh.isEmpty()) {
        val next = if (banner?.kind is HomeFeedBannerKind.PendingFresh) copy(banner = null) else this
        return AppliedRefreshResult(next, 0)
    }
    val retained = videos.filter(exclusions::accepts)
    val known = retained.mapTo(HashSet()) { it.bvid }
    val fresh = pendingFresh.filter { exclusions.accepts(it) && known.add(it.bvid) }
    val rawBoundary = if (fresh.isNotEmpty() && retained.isNotEmpty()) fresh.size else refreshBoundary
    val slice = trimVideosWithBoundary(if (fresh.isEmpty()) retained else fresh + retained, rawBoundary)
    val next = copy(
        videos = slice.videos,
        refreshBoundary = slice.refreshBoundary,
        pendingFresh = emptyList(),
        banner = null,
        meta = meta.copy(
            endReached = if (fresh.isNotEmpty()) false else endReached,
            empty = slice.videos.isEmpty(),
        ),
    )
    return AppliedRefreshResult(next, fresh.size)
}

internal fun HomeFeedUiState.applyRefreshedVideos(
    items: List<VideoItem>,
    reset: Boolean,
    bannerFactory: (HomeFeedBannerKind) -> HomeFeedBanner,
): AppliedRefreshResult {
    val retained = if (reset) emptyList() else videos
    val known = retained.mapTo(HashSet()) { it.bvid }
    val fresh = items.filter { known.add(it.bvid) }
    val rawBoundary = when {
        reset -> null
        fresh.isNotEmpty() && retained.isNotEmpty() -> fresh.size
        else -> refreshBoundary
    }
    val slice = trimVideosWithBoundary(if (fresh.isEmpty()) retained else fresh + retained, rawBoundary)
    val nextBanner = when {
        fresh.isNotEmpty() -> bannerFactory(HomeFeedBannerKind.Updated(fresh.size))
        retained.isNotEmpty() -> bannerFactory(HomeFeedBannerKind.NoNewContent)
        else -> null
    }
    val next = copy(
        videos = slice.videos,
        refreshBoundary = slice.refreshBoundary,
        pendingFresh = emptyList(),
        banner = nextBanner,
        meta = meta.copy(
            endReached = if (fresh.isNotEmpty()) false else endReached,
            empty = slice.videos.isEmpty(),
            scrollRevision = if (items.isNotEmpty()) scrollRevision + 1 else scrollRevision,
        ),
    )
    return AppliedRefreshResult(next, fresh.size)
}

internal fun HomeFeedUiState.applyAppendedPageVideos(
    items: List<VideoItem>,
    rawEmpty: Boolean,
    initialVideos: List<VideoItem>,
    initialIds: Set<String>,
    optimizationEnabled: Boolean,
    exclusionsEmpty: Boolean,
): HomeFeedUiState {
    val fresh = if (items.isEmpty()) emptyList() else {
        val known = if (videos === initialVideos) initialIds else videos.mapTo(HashSet()) { it.bvid }
        val freshIds = HashSet<String>()
        items.filter { it.bvid !in known && freshIds.add(it.bvid) }
    }
    val slice = if (fresh.isEmpty()) HomeFeedWindowSlice(videos, refreshBoundary)
    else trimVideosWithBoundary(videos + fresh, refreshBoundary, keepHead = false)
    val ended = !optimizationEnabled && (rawEmpty || (fresh.isEmpty() && exclusionsEmpty))
    return copy(
        videos = slice.videos,
        refreshBoundary = slice.refreshBoundary,
        meta = meta.copy(endReached = ended, filteredPage = fresh.isEmpty() && !ended),
    )
}

internal fun hydrateCachedCategories(items: List<VideoItem>, cache: Map<String, String>): List<VideoItem> {
    if (cache.isEmpty()) return items
    return items.map { video ->
        if (video.categoryName.isNotBlank()) video
        else cache[video.bvid]?.let { video.copy(extras = video.extras.copy(categoryName = it)) } ?: video
    }
}

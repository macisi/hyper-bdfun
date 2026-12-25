package com.aritxonly.bdfun.feature.home.application

import com.aritxonly.bdfun.core.domain.RecommendationExclusions
import com.aritxonly.bdfun.core.model.video.VideoItem

internal data class AlignedSection(
    val shown: List<VideoItem>,
    val carryOver: List<VideoItem>,
)

internal fun alignSection(
    items: List<VideoItem>,
    columns: Int,
    flush: Boolean,
): AlignedSection {
    val cols = columns.coerceAtLeast(1)
    if (cols <= 1 || flush || items.size < cols) {
        return AlignedSection(items, emptyList())
    }
    val rem = items.size % cols
    if (rem == 0) return AlignedSection(items, emptyList())
    return AlignedSection(items.dropLast(rem), items.takeLast(rem))
}

private fun alignTwoSections(
    top: List<VideoItem>,
    bottom: List<VideoItem>,
    carryOver: List<VideoItem>,
    columns: Int,
    flush: Boolean,
): Triple<List<VideoItem>, Int?, List<VideoItem>> {
    val cols = columns.coerceAtLeast(1)
    val known = HashSet<String>(top.size + bottom.size + carryOver.size).apply {
        top.forEach { add(it.bvid) }
        bottom.forEach { add(it.bvid) }
    }
    val usableCarry = carryOver.filter { known.add(it.bvid) }
    if (top.isEmpty()) {
        val aligned = alignSection(bottom + usableCarry, cols, flush)
        return Triple(aligned.shown, null, aligned.carryOver)
    }
    val neededForTop = if (cols > 1 && !flush && top.size % cols != 0 && usableCarry.isNotEmpty()) {
        (cols - (top.size % cols)).coerceAtMost(usableCarry.size)
    } else {
        0
    }
    val fill = if (neededForTop > 0) usableCarry.take(neededForTop) else emptyList()
    val restCarry = if (neededForTop > 0) usableCarry.drop(neededForTop) else usableCarry
    val alignedTop = alignSection(top + fill, cols, flush)
    val alignedBottom = alignSection(bottom + restCarry, cols, flush)
    val nextCarry = alignedTop.carryOver + alignedBottom.carryOver
    val combined = alignedTop.shown + alignedBottom.shown
    val boundary = if (alignedTop.shown.isNotEmpty() && alignedBottom.shown.isNotEmpty()) {
        alignedTop.shown.size
    } else {
        null
    }
    return Triple(combined, boundary, nextCarry)
}

internal fun HomeFeedUiState.realignForColumns(
    columns: Int,
    exclusions: RecommendationExclusions,
): HomeFeedUiState {
    val cols = columns.coerceAtLeast(1)
    val validCarry = carryOver.filter(exclusions::accepts)
    val boundary = refreshBoundary?.takeIf { it in 1 until videos.size }
    val top = if (boundary != null) videos.subList(0, boundary) else emptyList()
    val bottom = if (boundary != null) videos.subList(boundary, videos.size) else videos
    val (combined, nextBoundary, nextCarry) = alignTwoSections(
        top = top,
        bottom = bottom,
        carryOver = validCarry,
        columns = cols,
        flush = endReached || cols <= 1,
    )
    val slice = trimVideosWithBoundary(combined, nextBoundary, alignmentColumns = cols)
    return copy(
        videos = slice.videos,
        refreshBoundary = slice.refreshBoundary,
        carryOver = nextCarry,
    )
}

internal fun HomeFeedUiState.applyRefreshedVideosAligned(
    items: List<VideoItem>,
    reset: Boolean,
    columns: Int,
    exclusions: RecommendationExclusions,
    bannerFactory: (HomeFeedBannerKind) -> HomeFeedBanner,
): AppliedRefreshResult {
    val cols = columns.coerceAtLeast(1)
    val retained = if (reset) emptyList() else videos
    val priorCarry = if (reset) emptyList() else carryOver.filter(exclusions::accepts)
    val known = retained.mapTo(HashSet()) { it.bvid }
    val fresh = items.filter { known.add(it.bvid) }
    if (fresh.isEmpty()) {
        val nextBanner = if (retained.isNotEmpty()) bannerFactory(HomeFeedBannerKind.NoNewContent) else null
        val slice = trimVideosWithBoundary(retained, if (reset) null else refreshBoundary, alignmentColumns = cols)
        return AppliedRefreshResult(
            state = copy(
                videos = slice.videos,
                refreshBoundary = slice.refreshBoundary,
                carryOver = priorCarry,
                pendingFresh = emptyList(),
                banner = nextBanner,
                meta = meta.copy(
                    empty = slice.videos.isEmpty(),
                    scrollRevision = if (items.isNotEmpty()) scrollRevision + 1 else scrollRevision,
                ),
            ),
            freshCount = 0,
        )
    }
    val usableCarry = priorCarry.filter { known.add(it.bvid) }
    val alignedFresh = alignSection(fresh + usableCarry, cols, flush = cols <= 1)
    val shownFresh = alignedFresh.shown
    val rawBoundary = if (!reset && retained.isNotEmpty()) shownFresh.size else null
    val slice = trimVideosWithBoundary(shownFresh + retained, rawBoundary, alignmentColumns = cols)
    val next = copy(
        videos = slice.videos,
        refreshBoundary = slice.refreshBoundary,
        carryOver = alignedFresh.carryOver,
        pendingFresh = emptyList(),
        banner = bannerFactory(HomeFeedBannerKind.Updated(shownFresh.size)),
        meta = meta.copy(
            endReached = false,
            empty = slice.videos.isEmpty(),
            scrollRevision = scrollRevision + 1,
        ),
    )
    return AppliedRefreshResult(next, shownFresh.size)
}

internal fun HomeFeedUiState.applyPendingFreshVideosAligned(
    exclusions: RecommendationExclusions,
    columns: Int,
): AppliedRefreshResult {
    if (pendingFresh.isEmpty()) {
        val next = if (banner?.kind is HomeFeedBannerKind.PendingFresh) copy(banner = null) else this
        return AppliedRefreshResult(next, 0)
    }
    val cols = columns.coerceAtLeast(1)
    val retained = videos.filter(exclusions::accepts)
    val priorCarry = carryOver.filter(exclusions::accepts)
    val known = retained.mapTo(HashSet()) { it.bvid }
    val fresh = pendingFresh.filter { exclusions.accepts(it) && known.add(it.bvid) }
    if (fresh.isEmpty()) {
        val slice = trimVideosWithBoundary(retained, refreshBoundary, alignmentColumns = cols)
        val next = copy(
            videos = slice.videos,
            refreshBoundary = slice.refreshBoundary,
            carryOver = priorCarry,
            pendingFresh = emptyList(),
            banner = null,
            meta = meta.copy(empty = slice.videos.isEmpty()),
        )
        return AppliedRefreshResult(next, 0)
    }
    val usableCarry = priorCarry.filter { known.add(it.bvid) }
    val alignedFresh = alignSection(fresh + usableCarry, cols, flush = cols <= 1)
    val shownFresh = alignedFresh.shown
    val rawBoundary = if (retained.isNotEmpty()) shownFresh.size else refreshBoundary
    val slice = trimVideosWithBoundary(shownFresh + retained, rawBoundary, alignmentColumns = cols)
    val next = copy(
        videos = slice.videos,
        refreshBoundary = slice.refreshBoundary,
        carryOver = alignedFresh.carryOver,
        pendingFresh = emptyList(),
        banner = null,
        meta = meta.copy(endReached = false, empty = slice.videos.isEmpty()),
    )
    return AppliedRefreshResult(next, shownFresh.size)
}

internal fun HomeFeedUiState.applyAppendedPageVideosAligned(
    items: List<VideoItem>,
    rawEmpty: Boolean,
    initialVideos: List<VideoItem>,
    initialIds: Set<String>,
    optimizationEnabled: Boolean,
    exclusions: RecommendationExclusions,
    columns: Int,
): HomeFeedUiState {
    val cols = columns.coerceAtLeast(1)
    val existingKnown = if (videos === initialVideos) initialIds else videos.mapTo(HashSet()) { it.bvid }
    val freshIds = HashSet<String>()
    val fresh = if (items.isEmpty()) emptyList() else {
        items.filter { it.bvid !in existingKnown && freshIds.add(it.bvid) }
    }
    val ended = !optimizationEnabled && (rawEmpty || (fresh.isEmpty() && exclusions.isEmpty))
    val boundary = refreshBoundary?.takeIf { it in 1 until videos.size }
    val top = if (boundary != null) videos.subList(0, boundary) else emptyList()
    val bottom = if (boundary != null) videos.subList(boundary, videos.size) else videos
    val known = HashSet<String>(existingKnown)
    val usableCarry = carryOver.filter { exclusions.accepts(it) && known.add(it.bvid) }
    val freshDedup = fresh.filter { known.add(it.bvid) }
    if (freshDedup.isEmpty() && usableCarry.isEmpty()) {
        val bottomAlreadyAligned = cols <= 1 || (!ended && (bottom.size < cols || bottom.size % cols == 0))
        if (bottomAlreadyAligned) {
            return copy(
                meta = meta.copy(
                    endReached = ended,
                    filteredPage = fresh.isEmpty() && !ended,
                ),
            )
        }
    }
    val alignedBottom = alignSection(bottom + usableCarry + freshDedup, cols, flush = ended || cols <= 1)
    val combined = top + alignedBottom.shown
    val rawBoundary = top.size.takeIf { it > 0 && alignedBottom.shown.isNotEmpty() }
    val slice = trimVideosWithBoundary(combined, rawBoundary, keepHead = false, alignmentColumns = cols)
    return copy(
        videos = slice.videos,
        refreshBoundary = slice.refreshBoundary,
        carryOver = alignedBottom.carryOver,
        meta = meta.copy(
            endReached = ended,
            filteredPage = fresh.isEmpty() && !ended,
        ),
    )
}

internal fun HomeFeedUiState.filterExcludedAligned(
    exclusions: RecommendationExclusions,
    columns: Int,
): HomeFeedUiState = filterExcluded(exclusions)
    .copy(carryOver = carryOver.filter(exclusions::accepts))
    .realignForColumns(columns, exclusions)

internal fun HomeFeedUiState.commitDismissedWithDemotionAligned(
    exclusions: RecommendationExclusions,
    dismissedVideos: List<VideoItem>,
    exposedBvids: Set<String>,
    lastVisibleIndex: Int,
    protectedBvids: Set<String>,
    columns: Int,
): HomeFeedUiState = commitDismissedWithDemotion(
    exclusions, dismissedVideos, exposedBvids, lastVisibleIndex, protectedBvids,
).copy(carryOver = carryOver.filter(exclusions::accepts)).realignForColumns(columns, exclusions)

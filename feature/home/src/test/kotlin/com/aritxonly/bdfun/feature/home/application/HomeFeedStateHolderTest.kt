package com.aritxonly.bdfun.feature.home.application

import com.aritxonly.bdfun.core.common.*
import com.aritxonly.bdfun.core.domain.*
import com.aritxonly.bdfun.core.model.feed.FeedPage
import com.aritxonly.bdfun.core.model.video.*
import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Test

class HomeFeedStateHolderTest {
    private fun item(id: String, owner: Long = 1, category: String = "游戏") =
        VideoItem(
            bvid = id,
            aid = 1,
            title = id,
            cover = "",
            ownerName = "",
            ownerFace = "",
            ownerMid = owner,
            play = 0,
            danmaku = 0,
            duration = 0,
            pubdate = 0,
            extras = VideoItemExtras(
                categoryName = category,
            ),
        )

    private class Feed : FeedRepository {
        val requests = mutableListOf<Int>()
        val refreshRequests = mutableListOf<Int>()
        var load: suspend (Int) -> Outcome<List<VideoItem>> = { Outcome.Success(emptyList()) }
        var loadRefresh: (suspend (Int) -> Outcome<List<VideoItem>>)? = null
        override suspend fun recommend(page: Int): Outcome<List<VideoItem>> {
            requests += page
            return load(page)
        }
        override suspend fun recommendRefresh(batch: Int): Outcome<List<VideoItem>> {
            refreshRequests += batch
            return loadRefresh?.invoke(batch) ?: load(batch)
        }
        override suspend fun dynamics(offset: String): Outcome<FeedPage> = error("unused")
    }

    private val videoRepository = object : VideoRepository {
        override suspend fun videoDetail(bvid: String): Outcome<VideoDetail> = Outcome.Failure(AppError.Network("offline"))
        override suspend fun related(bvid: String): Outcome<List<VideoItem>> = Outcome.Success(emptyList())
    }

    @Test fun firstPageDeduplicatesAndReturningDoesNotRefetch() = runBlocking {
        val feed = Feed().apply { load = { Outcome.Success(listOf(item("a"), item("a"), item("b"))) } }
        val state = HomeFeedStateHolder(feed, videoRepository)
        state.ensureLoaded(); state.ensureLoaded()
        assertEquals(listOf(1), feed.requests)
        assertEquals(listOf("a", "b"), state.state.value.videos.map { it.bvid })
        assertFalse(state.state.value.loading)
    }

    @Test fun concurrentInitialRequestsShareOneLoad() = runBlocking {
        val pending = CompletableDeferred<Outcome<List<VideoItem>>>()
        val feed = Feed().apply { load = { pending.await() } }
        val state = HomeFeedStateHolder(feed, videoRepository)
        val first = launch(start = CoroutineStart.UNDISPATCHED) { state.ensureLoaded() }
        val second = launch(start = CoroutineStart.UNDISPATCHED) { state.ensureLoaded() }
        pending.complete(Outcome.Success(listOf(item("a"))))
        joinAll(first, second)
        assertEquals(listOf(1), feed.requests)
    }

    @Test fun refreshPrependsNewVideosRetainsOldOrderAndRequestsScroll() = runBlocking {
        val feed = Feed().apply { load = { Outcome.Success(listOf(item("a"), item("b"))) } }
        val state = HomeFeedStateHolder(feed, videoRepository)
        state.ensureLoaded()
        feed.load = { Outcome.Success(listOf(item("b"), item("c"), item("d"))) }
        state.refresh()
        assertEquals(listOf("c", "d", "a", "b"), state.state.value.videos.map { it.bvid })
        assertEquals(2, state.state.value.refreshBoundary)
        assertEquals(HomeFeedBannerKind.Updated(2), state.state.value.banner?.kind)
        feed.load = { Outcome.Success(listOf(item("d"))) }
        state.refresh()
        assertEquals(2, state.state.value.refreshBoundary)
        assertEquals(HomeFeedBannerKind.NoNewContent, state.state.value.banner?.kind)
        state.dismissRecommendation(item("c"))
        state.commitDismissed()
        assertEquals(1, state.state.value.refreshBoundary)
        assertEquals(2L, state.state.value.scrollRevision)
        assertFalse(state.state.value.refreshing)
    }

    @Test fun paginationDeduplicatesAndRawEmptyPageEnds() = runBlocking {
        val feed = Feed().apply { load = { page -> Outcome.Success(when (page) {
            1 -> listOf(item("a"), item("b")); 2 -> listOf(item("b"), item("c")); else -> emptyList()
        }) } }
        val state = HomeFeedStateHolder(feed, videoRepository)
        state.ensureLoaded(); state.loadMore(); state.loadMore(); state.loadMore()
        assertEquals(listOf(1, 2, 3), feed.requests)
        assertEquals(listOf("a", "b", "c"), state.state.value.videos.map { it.bvid })
        assertTrue(state.state.value.endReached)
    }

    @Test fun failedPaginationCanRetryTheSamePage() = runBlocking {
        val feed = Feed().apply { load = { Outcome.Success(listOf(item("a"))) } }
        val state = HomeFeedStateHolder(feed, videoRepository)
        state.ensureLoaded()
        feed.load = { Outcome.Failure(AppError.Network("offline")) }
        state.loadMore()
        assertFalse(state.state.value.endReached)
        assertEquals(AppError.Network("offline"), state.state.value.loadMoreError)
        feed.load = { Outcome.Success(listOf(item("b"))) }
        state.loadMore()
        assertEquals(listOf(1, 2, 2), feed.requests)
        assertEquals(listOf("a", "b"), state.state.value.videos.map { it.bvid })
    }

    @Test fun excludedOnlyPageDoesNotHideLaterPages() = runBlocking {
        val feed = Feed().apply { load = { Outcome.Success(listOf(item("a"))) } }
        val state = HomeFeedStateHolder(feed, videoRepository)
        state.ensureLoaded()
        state.dismissRecommendation(item("a"), creator = true)
        // 撤销窗口结束后才把本地过滤规则落盘；后续分页仍按旧行为拦截。
        state.commitDismissed()
        feed.load = { page -> Outcome.Success(listOf(item(if (page == 2) "blocked" else "visible", if (page == 2) 1 else 2))) }
        state.loadMore()
        assertFalse(state.state.value.endReached)
        assertTrue(state.state.value.filteredPage)
        state.loadMore()
        assertEquals(listOf("visible"), state.state.value.videos.map { it.bvid })
    }

    @Test fun failedCategoryResolutionKeepsUnrelatedUnknownVideoVisible() = runBlocking {
        val feed = Feed().apply { load = { Outcome.Success(listOf(item("a"))) } }
        val state = HomeFeedStateHolder(feed, videoRepository)
        state.ensureLoaded()
        state.dismissRecommendation(item("a"), category = "游戏")
        state.commitDismissed()
        feed.load = { Outcome.Success(listOf(item("unknown", 2, ""))) }
        state.loadMore()
        assertEquals("unknown", state.state.value.videos.single().bvid)
    }

    @Test fun categoryResolutionRequestsOnlyMissingCategoriesAndPreservesOrder() = runBlocking {
        val requested = mutableListOf<String>()
        val repository = object : VideoRepository by videoRepository {
            override suspend fun videoDetail(bvid: String): Outcome<VideoDetail> {
                requested += bvid
                val category = if (bvid == "hidden") "游戏" else "音乐"
                return Outcome.Success(VideoDetail(
                    bvid = bvid, aid = 1, title = "", cover = "", desc = "",
                    owner = VideoDetailOwner("", "", 1, ""),
                    counts = VideoDetailCounts(0, 0, 0, 0, 0, 0, 0),
                    info = VideoDetailInfo(0, 0, 0, category, emptyList()),
                ))
            }
        }
        val seed = item("seed", category = "")
        val feed = Feed().apply { load = { Outcome.Success(listOf(seed)) } }
        val state = HomeFeedStateHolder(feed, repository)
        state.ensureLoaded()
        assertTrue(requested.isEmpty())
        state.dismissRecommendation(seed, category = "游戏")
        state.commitDismissed()
        feed.load = {
            Outcome.Success(listOf(item("known", category = "音乐"), item("hidden", category = ""),
                item("resolved", category = ""), item("last", category = "生活")))
        }
        state.loadMore()
        assertEquals(setOf("hidden", "resolved"), requested.toSet())
        assertEquals(2, requested.size)
        assertEquals(listOf("known", "resolved", "last"), state.state.value.videos.map { it.bvid })
        assertEquals("音乐", state.state.value.videos[1].categoryName)
    }

    @Test fun refreshDiscardsLatePaginationWithoutLosingCurrentItems() = runBlocking {
        val pending = CompletableDeferred<Outcome<List<VideoItem>>>()
        val feed = Feed().apply { load = { page -> if (page == 1) Outcome.Success(listOf(item("old"))) else pending.await() } }
        val state = HomeFeedStateHolder(feed, videoRepository)
        state.ensureLoaded()
        val loading = launch(start = CoroutineStart.UNDISPATCHED) { state.loadMore() }
        feed.load = { Outcome.Success(listOf(item("new"))) }
        state.refresh()
        pending.complete(Outcome.Success(listOf(item("stale"))))
        loading.join()
        assertEquals(listOf("new", "old"), state.state.value.videos.map { it.bvid })
        assertFalse(state.state.value.loadingMore)
    }

    @Test fun cancellationClearsLoadingAndAllowsNextAttempt() = runBlocking {
        val feed = Feed().apply { load = { awaitCancellation() } }
        val state = HomeFeedStateHolder(feed, videoRepository)
        val loading = launch(start = CoroutineStart.UNDISPATCHED) { state.ensureLoaded() }
        loading.cancelAndJoin()
        assertFalse(state.state.value.loading)
        assertNull(state.state.value.error)
        assertFalse(state.firstScreenReady.value)
        feed.load = { Outcome.Success(listOf(item("retry"))) }
        state.ensureLoaded()
        assertEquals("retry", state.state.value.videos.single().bvid)
        assertTrue(state.firstScreenReady.value)
    }

    @Test fun emptySuccessfulPageHasAnExplicitEmptyState() = runBlocking {
        val feed = Feed()
        val state = HomeFeedStateHolder(feed, videoRepository)
        state.ensureLoaded()
        assertTrue(state.state.value.empty)
        assertFalse(state.state.value.loading)
        assertNull(state.state.value.error)
    }

    @Test fun closeInvalidatesPendingFirstLoadAndBlocksFutureCommands() = runBlocking {
        val pending = CompletableDeferred<Outcome<List<VideoItem>>>()
        val feed = Feed().apply { load = { pending.await() } }
        val state = HomeFeedStateHolder(feed, videoRepository)
        val request = launch(start = CoroutineStart.UNDISPATCHED) { state.ensureLoaded() }
        state.close(); state.close(); pending.complete(Outcome.Success(listOf(item("old")))); request.join()
        state.ensureLoaded(); state.refresh(); state.loadMore(); state.requestRefresh()
        assertEquals(listOf(1), feed.requests); assertTrue(state.state.value.videos.isEmpty())
        assertFalse(state.state.value.loading); assertEquals(0, state.state.value.refreshRequest)
    }

    @Test fun closeInvalidatesPendingRefreshWithoutScrollingOrPublishingError() = runBlocking {
        val feed = Feed().apply { load = { Outcome.Success(listOf(item("kept"))) } }
        val state = HomeFeedStateHolder(feed, videoRepository); state.ensureLoaded()
        val pending = CompletableDeferred<Outcome<List<VideoItem>>>()
        feed.load = { pending.await() }
        val request = launch(start = CoroutineStart.UNDISPATCHED) { state.refresh() }
        state.close(); pending.complete(Outcome.Failure(AppError.Network("late"))); request.join()
        assertEquals(listOf("kept"), state.state.value.videos.map { it.bvid })
        assertNull(state.state.value.error); assertFalse(state.state.value.refreshing)
        assertEquals(0L, state.state.value.scrollRevision)
    }

    @Test fun closeInvalidatesPaginationAndLateDismissal() = runBlocking {
        val feed = Feed().apply { load = { Outcome.Success(listOf(item("kept"))) } }
        val state = HomeFeedStateHolder(feed, videoRepository); state.ensureLoaded()
        val pending = CompletableDeferred<Outcome<List<VideoItem>>>()
        feed.load = { pending.await() }
        val request = launch(start = CoroutineStart.UNDISPATCHED) { state.loadMore() }
        state.close(); pending.complete(Outcome.Success(listOf(item("late")))); request.join()
        state.dismissRecommendation(item("kept"))
        assertEquals(listOf("kept"), state.state.value.videos.map { it.bvid })
        assertFalse(state.state.value.loadingMore)
    }

    @Test fun cachedFirstScreenIsVisibleWhileNetworkWaitsAndSurvivesTimeout() = runBlocking {
        val saved = item("cached")
        val cache = object : HomeFeedCache {
            override suspend fun read() = Outcome.Success(listOf(saved))
            override suspend fun write(items: List<VideoItem>) = Outcome.Success(Unit)
        }
        val gate = CompletableDeferred<Unit>()
        val feed = Feed().apply { load = { gate.complete(Unit); awaitCancellation() } }
        val holder = HomeFeedStateHolder(feed, videoRepository, cache = cache, requestTimeoutMs = 50)
        val job = launch(start = CoroutineStart.UNDISPATCHED) { holder.ensureLoaded() }
        gate.await()
        assertEquals(listOf(saved), holder.state.value.videos)
        assertFalse(holder.state.value.loading)
        assertTrue(holder.firstScreenReady.value)
        job.join()
        assertNotNull(holder.state.value.error)
        assertEquals(listOf(saved), holder.state.value.videos)
    }

    @Test fun modeChangeDuringInitialLoadDoesNotPublishFirstScreenReadyUntilRefreshSettles() = runBlocking {
        val first = CompletableDeferred<Outcome<List<VideoItem>>>()
        val feed = Feed().apply { load = { first.await() } }
        val holder = HomeFeedStateHolder(feed, videoRepository)
        val request = launch(start = CoroutineStart.UNDISPATCHED) { holder.ensureLoaded() }
        assertFalse(holder.firstScreenReady.value)

        holder.modeChanged()
        assertFalse(holder.state.value.loading)
        assertFalse(holder.firstScreenReady.value)

        first.complete(Outcome.Success(listOf(item("stale"))))
        request.join()
        assertTrue(holder.state.value.videos.isEmpty())
        assertFalse(holder.firstScreenReady.value)

        feed.load = { Outcome.Success(listOf(item("fresh"))) }
        holder.refresh()
        assertTrue(holder.firstScreenReady.value)
        assertEquals(listOf("fresh"), holder.state.value.videos.map { it.bvid })
    }

    @Test fun emptyResultAndFailureStillPublishFirstScreenReady() = runBlocking {
        val emptyFeed = Feed().apply { load = { Outcome.Success(emptyList()) } }
        val empty = HomeFeedStateHolder(emptyFeed, videoRepository)
        empty.ensureLoaded()
        assertTrue(empty.state.value.empty)
        assertFalse(empty.state.value.loading)
        assertTrue(empty.firstScreenReady.value)

        val failedFeed = Feed().apply { load = { Outcome.Failure(AppError.Network("offline")) } }
        val failed = HomeFeedStateHolder(failedFeed, videoRepository)
        failed.ensureLoaded()
        assertNotNull(failed.state.value.error)
        assertFalse(failed.state.value.loading)
        assertTrue(failed.firstScreenReady.value)
    }

    @Test fun modeChangeWhileCacheWriteIsPendingKeepsPublishedFirstScreenReady() = runBlocking {
        val gate = CompletableDeferred<Unit>()
        val cache = object : HomeFeedCache {
            override suspend fun read(): Outcome<List<VideoItem>> = Outcome.Success(emptyList())
            override suspend fun write(items: List<VideoItem>): Outcome<Unit> {
                gate.await()
                return Outcome.Success(Unit)
            }
        }
        val feed = Feed().apply { load = { Outcome.Success(listOf(item("fresh"))) } }
        val holder = HomeFeedStateHolder(feed, videoRepository, cache = cache)
        val request = launch(start = CoroutineStart.UNDISPATCHED) { holder.ensureLoaded() }
        assertEquals(listOf("fresh"), holder.state.value.videos.map { it.bvid })
        assertTrue(holder.firstScreenReady.value)

        holder.modeChanged()
        gate.complete(Unit)
        request.join()
        assertTrue(holder.firstScreenReady.value)
    }

    @Test fun refreshUsesSeparateBatchCursorAndAutoRetriesOnceOnAllDuplicates() = runBlocking {
        var cacheWrites = 0
        val cache = object : HomeFeedCache {
            override suspend fun read() = Outcome.Success(emptyList<VideoItem>())
            override suspend fun write(items: List<VideoItem>): Outcome<Unit> {
                cacheWrites++
                return Outcome.Success(Unit)
            }
        }
        val feed = Feed().apply {
            load = { page -> Outcome.Success(listOf(item("p$page"))) }
            loadRefresh = { batch ->
                Outcome.Success(
                    when (batch) {
                        1 -> listOf(item("p1")) // 0 unseen -> triggers single auto-retry (batch 2)
                        2 -> listOf(item("p1"), item("r2"))
                        else -> listOf(item("p1"), item("r2")) // batches 3 & 4 both yield 0 unseen
                    },
                )
            }
        }
        val state = HomeFeedStateHolder(feed, videoRepository, cache = cache)
        state.ensureLoaded()
        assertEquals(listOf(1), feed.requests)
        assertTrue(feed.refreshRequests.isEmpty())
        assertEquals(1, cacheWrites)

        // First refresh: batch 1 yields 0 new, auto-retries batch 2 -> finds r2!
        state.refresh()
        assertEquals(listOf(1, 2), feed.refreshRequests)
        assertEquals(listOf("r2", "p1"), state.state.value.videos.map { it.bvid })
        assertEquals(HomeFeedBannerKind.Updated(1), state.state.value.banner?.kind)
        assertEquals(2, cacheWrites)

        // Load-more still advances pagination cursor from page 1 -> page 2 independently of refreshBatch.
        state.loadMore()
        assertEquals(listOf(1, 2), feed.requests)
        assertEquals(listOf("r2", "p1", "p2"), state.state.value.videos.map { it.bvid })

        // Second refresh: batch 3 yields 0 new, auto-retries batch 4 -> still 0 new -> NoNewContent, no cache write.
        state.refresh()
        assertEquals(listOf(1, 2, 3, 4), feed.refreshRequests)
        assertEquals(HomeFeedBannerKind.NoNewContent, state.state.value.banner?.kind)
        assertEquals(2, cacheWrites)
    }

    @Test fun refreshFailurePublishesBannerOnlyWhenVideosExistAndClearBannerChecksId() = runBlocking {
        val feed = Feed().apply {
            load = { Outcome.Failure(AppError.Network("离线")) }
        }
        val emptyHolder = HomeFeedStateHolder(feed, videoRepository)
        emptyHolder.refresh()
        assertNotNull(emptyHolder.state.value.error)
        assertNull(emptyHolder.state.value.banner)

        feed.load = { Outcome.Success(listOf(item("seed"))) }
        val holder = HomeFeedStateHolder(feed, videoRepository)
        holder.ensureLoaded()
        feed.loadRefresh = { Outcome.Failure(AppError.Network("刷新超时")) }
        holder.refresh()

        val banner = holder.state.value.banner
        assertNotNull(banner)
        assertEquals(HomeFeedBannerKind.RefreshError("刷新超时"), banner?.kind)

        holder.clearBanner(banner!!.id + 100L)
        assertEquals(banner, holder.state.value.banner)

        holder.clearBanner(banner.id)
        assertNull(holder.state.value.banner)
    }

    @Test fun coldStartDirectReplacesCacheWithinWindowWhenAtTop() = runBlocking {
        var clock = 1_000L
        val written = mutableListOf<List<String>>()
        val cache = object : HomeFeedCache {
            override suspend fun read() = Outcome.Success(listOf(item("cached1"), item("cached2")))
            override suspend fun write(items: List<VideoItem>): Outcome<Unit> {
                written += items.map { it.bvid }
                return Outcome.Success(Unit)
            }
        }
        val feed = Feed().apply {
            load = {
                clock += COLD_START_DIRECT_REPLACE_WINDOW_MS // exact boundary 3000ms <= window
                Outcome.Success(listOf(item("cached1"), item("fresh1")))
            }
        }
        val holder = HomeFeedStateHolder(feed, videoRepository, cache = cache, now = { clock })
        holder.ensureLoaded(isAtTop = true)

        assertEquals(listOf("cached1", "fresh1"), holder.state.value.videos.map { it.bvid })
        assertTrue(holder.state.value.pendingFresh.isEmpty())
        assertNull(holder.state.value.banner)
        assertEquals(listOf(listOf("cached1", "fresh1")), written)
    }

    @Test fun coldStartDefersToPendingFreshAfterWindowOrScrolledAndApplyWritesCache() = runBlocking {
        var clock = 1_000L
        val written = mutableListOf<List<String>>()
        val cache = object : HomeFeedCache {
            override suspend fun read() = Outcome.Success(listOf(item("c1"), item("c2")))
            override suspend fun write(items: List<VideoItem>): Outcome<Unit> {
                written += items.map { it.bvid }
                return Outcome.Success(Unit)
            }
        }
        val feed = Feed().apply {
            load = {
                clock += COLD_START_DIRECT_REPLACE_WINDOW_MS + 1L // 3001ms > 3000ms
                Outcome.Success(listOf(item("c1"), item("n1"), item("n2")))
            }
        }
        val holder = HomeFeedStateHolder(feed, videoRepository, cache = cache, now = { clock })
        holder.ensureLoaded(isAtTop = true)

        // Cached cards stay untouched to prevent mistap; unseen items wait in pendingFresh + banner.
        assertEquals(listOf("c1", "c2"), holder.state.value.videos.map { it.bvid })
        assertEquals(listOf("n1", "n2"), holder.state.value.pendingFresh.map { it.bvid })
        assertEquals(HomeFeedBannerKind.PendingFresh(2), holder.state.value.banner?.kind)
        assertTrue(written.isEmpty())

        holder.applyPendingFresh()
        assertEquals(listOf("n1", "n2", "c1", "c2"), holder.state.value.videos.map { it.bvid })
        assertEquals(2, holder.state.value.refreshBoundary)
        assertTrue(holder.state.value.pendingFresh.isEmpty())
        assertNull(holder.state.value.banner)
        assertEquals(listOf(listOf("n1", "n2", "c1", "c2")), written)

        // Also defer even within <= 3000ms when user is no longer at top (!isAtTop).
        var fastClock = 5_000L
        val scrolledFeed = Feed().apply {
            load = {
                fastClock += 50L
                Outcome.Success(listOf(item("n3")))
            }
        }
        val scrolledHolder = HomeFeedStateHolder(scrolledFeed, videoRepository, cache = cache, now = { fastClock })
        scrolledHolder.ensureLoaded(isAtTop = false)
        assertEquals(listOf("c1", "c2"), scrolledHolder.state.value.videos.map { it.bvid })
        assertEquals(listOf("n3"), scrolledHolder.state.value.pendingFresh.map { it.bvid })
        assertEquals(HomeFeedBannerKind.PendingFresh(1), scrolledHolder.state.value.banner?.kind)
    }

    @Test fun coldStartDefersWhenUserScrollsOrInteractsDuringInFlightLoad() = runBlocking {
        val saved = item("c1")
        val cache = object : HomeFeedCache {
            override suspend fun read() = Outcome.Success(listOf(saved))
            override suspend fun write(items: List<VideoItem>) = Outcome.Success(Unit)
        }
        var scrollClock = 1_000L
        val scrollGate = CompletableDeferred<Unit>()
        var atTop = true
        val scrollFeed = Feed().apply {
            load = {
                scrollGate.await()
                scrollClock += 200L
                Outcome.Success(listOf(item("n1")))
            }
        }
        val scrollHolder = HomeFeedStateHolder(scrollFeed, videoRepository, cache = cache, now = { scrollClock })
        val scrollJob = launch(start = CoroutineStart.UNDISPATCHED) { scrollHolder.ensureLoaded { atTop } }
        atTop = false
        scrollGate.complete(Unit)
        scrollJob.join()
        assertEquals(listOf("c1"), scrollHolder.state.value.videos.map { it.bvid })
        assertEquals(listOf("n1"), scrollHolder.state.value.pendingFresh.map { it.bvid })
        assertEquals(HomeFeedBannerKind.PendingFresh(1), scrollHolder.state.value.banner?.kind)

        var openClock = 2_000L
        val openGate = CompletableDeferred<Unit>()
        val openFeed = Feed().apply {
            load = {
                openGate.await()
                openClock += 200L
                Outcome.Success(listOf(item("n2")))
            }
        }
        val openHolder = HomeFeedStateHolder(openFeed, videoRepository, cache = cache, now = { openClock })
        val openJob = launch(start = CoroutineStart.UNDISPATCHED) { openHolder.ensureLoaded { true } }
        openHolder.open(saved)
        openGate.complete(Unit)
        openJob.join()
        assertEquals(listOf("c1"), openHolder.state.value.videos.map { it.bvid })
        assertEquals(listOf("n2"), openHolder.state.value.pendingFresh.map { it.bvid })
        assertEquals(HomeFeedBannerKind.PendingFresh(1), openHolder.state.value.banner?.kind)
    }

    @Test fun shouldDeferColdStartFreshCoversAllPolicyBranches() {
        assertFalse(shouldDeferColdStartFresh(false, true, false, true, 9_999L))
        assertFalse(shouldDeferColdStartFresh(true, false, false, true, 9_999L))
        assertFalse(shouldDeferColdStartFresh(true, true, true, false, COLD_START_DIRECT_REPLACE_WINDOW_MS))
        assertTrue(shouldDeferColdStartFresh(true, true, true, false, COLD_START_DIRECT_REPLACE_WINDOW_MS + 1L))
        assertTrue(shouldDeferColdStartFresh(true, true, false, false, 100L))
        assertTrue(shouldDeferColdStartFresh(true, true, true, true, 100L))
    }

    @Test fun commitDismissedRemovesTargetDemotesOffscreenUnexposedSimilarAndRefreshAutoCommits() = runBlocking {
        val v0 = item("v0", owner = 10, category = "游戏")
        val v1 = item("v1", owner = 10, category = "数码") // visible (index 1 <= lastVisibleIndex 1) -> must stay in place
        val v2 = item("v2", owner = 10, category = "影视") // offscreen same owner, unexposed -> demote
        val v3 = item("v3", owner = 30, category = "生活") // offscreen unrelated -> stay before demoted
        val v4 = item("v4", owner = 40, category = "游戏") // offscreen same category, BUT exposed -> stay before demoted
        val v5 = item("v5", owner = 50, category = "游戏") // offscreen same category, unexposed -> demote
        val v6 = item("v6", owner = 60, category = "美食") // pending dismiss on another card -> stay untouched until committed

        val feed = Feed().apply { load = { Outcome.Success(listOf(v0, v1, v2, v3, v4, v5, v6)) } }
        val holder = HomeFeedStateHolder(feed, videoRepository)
        holder.ensureLoaded()
        holder.open(v4) // marks v4 as exposed

        holder.dismissRecommendation(v0)
        holder.dismissRecommendation(v6)

        // Commit only v0 while indices 0..1 are visible.
        holder.commitDismissed(bvid = "v0", lastVisibleIndex = 1)
        assertEquals(listOf("v1", "v3", "v4", "v6", "v2", "v5"), holder.state.value.videos.map { it.bvid })

        // Starting refresh() auto-commits remaining pending dismissal (v6) before merging refresh items.
        feed.loadRefresh = { Outcome.Success(listOf(v6, item("fresh", owner = 99, category = "科技"))) }
        holder.refresh()
        assertEquals(listOf("fresh", "v1", "v3", "v4", "v2", "v5"), holder.state.value.videos.map { it.bvid })
    }

    @Test fun windowCapEnforces240VideosAcrossRefreshAndLoadMore() = runBlocking {
        val initial = (1..230).map { item("init-$it", owner = it.toLong(), category = "生活") }
        val feed = Feed().apply {
            load = { page ->
                if (page == 1) Outcome.Success(initial)
                else Outcome.Success((1..15).map { item("more-$page-$it", owner = (1000 + it).toLong(), category = "科技") })
            }
            loadRefresh = { batch ->
                Outcome.Success((1..25).map { item("ref-$batch-$it", owner = (2000 + it).toLong(), category = "音乐") })
            }
        }
        val holder = HomeFeedStateHolder(feed, videoRepository)
        holder.ensureLoaded()
        assertEquals(230, holder.state.value.videos.size)

        holder.refresh()
        assertEquals(MAX_HOME_FEED_VIDEOS, holder.state.value.videos.size)
        assertEquals("ref-1-1", holder.state.value.videos.first().bvid)
        assertEquals("init-215", holder.state.value.videos.last().bvid)
        assertEquals(25, holder.state.value.refreshBoundary)

        holder.loadMore()
        assertEquals(MAX_HOME_FEED_VIDEOS, holder.state.value.videos.size)
        assertEquals("more-2-15", holder.state.value.videos.last().bvid)
        assertEquals(10, holder.state.value.refreshBoundary)
    }

    @Test fun backgroundScopeResolvesCategoriesAsynchronouslyAndCachesThem() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            val gate = CompletableDeferred<Unit>()
            val requested = mutableListOf<String>()
            val repository = object : VideoRepository by videoRepository {
                override suspend fun videoDetail(bvid: String): Outcome<VideoDetail> {
                    requested += bvid
                    gate.await()
                    val tname = if (bvid == "hidden") "游戏" else "音乐"
                    return Outcome.Success(VideoDetail(
                        bvid = bvid, aid = 1, title = "", cover = "", desc = "",
                        owner = VideoDetailOwner("", "", 2, ""),
                        counts = VideoDetailCounts(0, 0, 0, 0, 0, 0, 0),
                        info = VideoDetailInfo(0, 0, 0, tname, emptyList()),
                    ))
                }
            }
            val seed = item("seed", owner = 1, category = "游戏")
            val feed = Feed().apply { load = { Outcome.Success(listOf(seed)) } }
            val holder = HomeFeedStateHolder(feed, repository, backgroundScope = scope)
            holder.ensureLoaded()
            holder.dismissRecommendation(seed, category = "游戏")
            holder.commitDismissed()

            feed.load = {
                Outcome.Success(listOf(item("known", 2, "生活"), item("hidden", 3, ""), item("resolved", 4, "")))
            }
            // loadMore must NOT block waiting for gate!
            holder.loadMore()
            assertFalse(holder.state.value.loadingMore)
            assertEquals(listOf("known", "hidden", "resolved"), holder.state.value.videos.map { it.bvid })

            // Once background detail calls finish, excluded category is removed and resolved category is hydrated.
            gate.complete(Unit)
            assertEquals(listOf("known", "resolved"), holder.state.value.videos.map { it.bvid })
            assertEquals("音乐", holder.state.value.videos[1].categoryName)
            assertEquals(setOf("hidden", "resolved"), requested.toSet())

            // Subsequent refresh seeing "hidden" again filters it immediately from category cache without re-querying.
            feed.loadRefresh = { Outcome.Success(listOf(item("hidden", 3, ""), item("fresh", 5, "科技"))) }
            holder.refresh()
            assertEquals(listOf("fresh", "known", "resolved"), holder.state.value.videos.map { it.bvid })
            assertEquals(2, requested.size)
        } finally {
            scope.cancel()
        }
    }
}

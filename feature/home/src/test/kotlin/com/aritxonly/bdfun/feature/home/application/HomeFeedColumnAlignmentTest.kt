package com.aritxonly.bdfun.feature.home.application

import com.aritxonly.bdfun.core.common.*
import com.aritxonly.bdfun.core.domain.*
import com.aritxonly.bdfun.core.model.feed.FeedPage
import com.aritxonly.bdfun.core.model.video.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class HomeFeedColumnAlignmentTest {
    private fun item(id: String, owner: Long = 1, category: String = "科技") =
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
            extras = VideoItemExtras(categoryName = category),
        )

    private class Feed : FeedRepository {
        var load: suspend (Int) -> Outcome<List<VideoItem>> = { Outcome.Success(emptyList()) }
        var loadRefresh: (suspend (Int) -> Outcome<List<VideoItem>>)? = null
        override suspend fun recommend(page: Int) = load(page)
        override suspend fun recommendRefresh(batch: Int) = loadRefresh?.invoke(batch) ?: load(batch)
        override suspend fun dynamics(offset: String): Outcome<FeedPage> = error("unused")
    }

    private val videoRepository = object : VideoRepository {
        override suspend fun videoDetail(bvid: String): Outcome<VideoDetail> = Outcome.Failure(AppError.Network("offline"))
        override suspend fun related(bvid: String): Outcome<List<VideoItem>> = Outcome.Success(emptyList())
    }

    @Test fun initialOddPageHoldsLastItemAndPairsOnLoadMoreWithoutLoss() = runBlocking {
        val page1 = (1..19).map { item("p1-$it") }
        val page2 = (1..19).map { item("p2-$it") }
        val feed = Feed().apply {
            load = { page -> Outcome.Success(if (page == 1) page1 else page2) }
        }
        val holder = HomeFeedStateHolder(feed, videoRepository, alignmentColumns = 2)
        holder.ensureLoaded()
        assertEquals(18, holder.state.value.videos.size)
        assertEquals(listOf("p1-19"), holder.state.value.carryOver.map { it.bvid })

        holder.loadMore()
        assertEquals(38, holder.state.value.videos.size)
        assertEquals((page1 + page2).map { it.bvid }, holder.state.value.videos.map { it.bvid })
        assertTrue(holder.state.value.carryOver.isEmpty())
    }

    @Test fun refreshHoldsRemainderInCarryOverAndPairsOnNextRefresh() = runBlocking {
        val seed = (1..18).map { item("seed-$it") }
        val refresh1 = (1..19).map { item("r1-$it") }
        val refresh2 = (1..19).map { item("r2-$it") }
        val feed = Feed().apply {
            load = { Outcome.Success(seed) }
            loadRefresh = { batch -> Outcome.Success(if (batch == 1) refresh1 else refresh2) }
        }
        val holder = HomeFeedStateHolder(feed, videoRepository, alignmentColumns = 2)
        holder.ensureLoaded()
        holder.refresh()
        assertEquals(18, holder.state.value.refreshBoundary)
        assertEquals(HomeFeedBannerKind.Updated(18), holder.state.value.banner?.kind)
        assertEquals(listOf("r1-19"), holder.state.value.carryOver.map { it.bvid })
        assertEquals(36, holder.state.value.videos.size)

        holder.refresh()
        assertEquals(20, holder.state.value.refreshBoundary)
        assertEquals(HomeFeedBannerKind.Updated(20), holder.state.value.banner?.kind)
        assertTrue(holder.state.value.carryOver.isEmpty())
        assertEquals("r1-19", holder.state.value.videos[19].bvid)
        assertEquals(56, holder.state.value.videos.size)
    }

    @Test fun duplicateRefreshDoesNotConsumeCarryOverAndShowsNoNewContent() = runBlocking {
        val page1 = (1..19).map { item("p1-$it") }
        val feed = Feed().apply {
            load = { Outcome.Success(page1) }
            loadRefresh = { Outcome.Success(page1.take(18)) }
        }
        val holder = HomeFeedStateHolder(feed, videoRepository, alignmentColumns = 2)
        holder.ensureLoaded()
        assertEquals(listOf("p1-19"), holder.state.value.carryOver.map { it.bvid })

        holder.refresh()
        assertEquals(18, holder.state.value.videos.size)
        assertEquals(listOf("p1-19"), holder.state.value.carryOver.map { it.bvid })
        assertEquals(HomeFeedBannerKind.NoNewContent, holder.state.value.banner?.kind)
    }

    @Test fun endReachedFlushesHeldCarryOverItemWithoutDroppingData() = runBlocking {
        val page1 = (1..19).map { item("p1-$it") }
        val feed = Feed().apply {
            load = { page -> Outcome.Success(if (page == 1) page1 else emptyList()) }
        }
        val holder = HomeFeedStateHolder(feed, videoRepository, alignmentColumns = 2)
        holder.ensureLoaded()
        assertEquals(18, holder.state.value.videos.size)

        holder.loadMore()
        assertTrue(holder.state.value.endReached)
        assertEquals(19, holder.state.value.videos.size)
        assertEquals("p1-19", holder.state.value.videos.last().bvid)
        assertTrue(holder.state.value.carryOver.isEmpty())
    }

    @Test fun commitDismissedRealignsSectionsUsingCarryOverOrTrailingShift() = runBlocking {
        val seed = (1..18).map { item("s-$it", owner = it.toLong(), category = "sc-$it") }
        val refresh1 = (1..19).map { item("r-$it", owner = (100 + it).toLong(), category = "rc-$it") }
        val feed = Feed().apply {
            load = { Outcome.Success(seed) }
            loadRefresh = { Outcome.Success(refresh1) }
        }
        val holder = HomeFeedStateHolder(feed, videoRepository, alignmentColumns = 2)
        holder.ensureLoaded()
        holder.refresh()
        assertEquals(18, holder.state.value.refreshBoundary)
        assertEquals(listOf("r-19"), holder.state.value.carryOver.map { it.bvid })

        // Dismiss 1 item in top section -> backfilled with r-19 so top stays 18 and carryOver drains.
        holder.dismissRecommendation(refresh1[0])
        holder.commitDismissed(bvid = "r-1", lastVisibleIndex = 5)
        assertEquals(18, holder.state.value.refreshBoundary)
        assertEquals("r-19", holder.state.value.videos[17].bvid)
        assertTrue(holder.state.value.carryOver.isEmpty())

        // Dismiss another item with empty carryOver -> trailing item moves into carryOver so top stays even (16).
        holder.dismissRecommendation(refresh1[1])
        holder.commitDismissed(bvid = "r-2", lastVisibleIndex = 5)
        assertEquals(16, holder.state.value.refreshBoundary)
        assertEquals(listOf("r-19"), holder.state.value.carryOver.map { it.bvid })

        // Single remaining item (< columns) still stays visible.
        val tinyFeed = Feed().apply { load = { Outcome.Success(listOf(item("a", owner = 1, category = "c1"), item("b", owner = 2, category = "c2"))) } }
        val tinyHolder = HomeFeedStateHolder(tinyFeed, videoRepository, alignmentColumns = 2)
        tinyHolder.ensureLoaded()
        tinyHolder.dismissRecommendation(item("a", owner = 1))
        tinyHolder.commitDismissed(bvid = "a", lastVisibleIndex = 1)
        assertEquals(listOf("b"), tinyHolder.state.value.videos.map { it.bvid })
    }

    @Test fun setAlignmentColumnsSwitchesBetweenSingleTwoAndThreeColumnsLosslessly() = runBlocking {
        val page1 = (1..19).map { item("v-$it") }
        val feed = Feed().apply { load = { Outcome.Success(page1) } }
        val holder = HomeFeedStateHolder(feed, videoRepository, alignmentColumns = 2)
        holder.ensureLoaded()
        assertEquals(18, holder.state.value.videos.size)
        assertEquals(1, holder.state.value.carryOver.size)

        holder.setAlignmentColumns(1)
        assertEquals(19, holder.state.value.videos.size)
        assertTrue(holder.state.value.carryOver.isEmpty())

        holder.setAlignmentColumns(2)
        assertEquals(18, holder.state.value.videos.size)
        assertEquals(listOf("v-19"), holder.state.value.carryOver.map { it.bvid })

        holder.setAlignmentColumns(3)
        assertEquals(18, holder.state.value.videos.size)
        assertEquals(listOf("v-19"), holder.state.value.carryOver.map { it.bvid })

        holder.setAlignmentColumns(4)
        assertEquals(16, holder.state.value.videos.size)
        assertEquals(listOf("v-17", "v-18", "v-19"), holder.state.value.carryOver.map { it.bvid })
    }

    @Test fun modeChangedClearsCarryOver() = runBlocking {
        val feed = Feed().apply { load = { Outcome.Success((1..19).map { item("v-$it") }) } }
        val holder = HomeFeedStateHolder(feed, videoRepository, alignmentColumns = 2)
        holder.ensureLoaded()
        assertEquals(1, holder.state.value.carryOver.size)

        holder.modeChanged()
        assertTrue(holder.state.value.carryOver.isEmpty())
    }

    @Test fun singleItemInitialResponseRendersInsteadOfEmptyState() = runBlocking {
        val feed = Feed().apply { load = { Outcome.Success(listOf(item("only"))) } }
        val holder = HomeFeedStateHolder(feed, videoRepository, alignmentColumns = 2)
        holder.ensureLoaded()
        assertEquals(listOf("only"), holder.state.value.videos.map { it.bvid })
        assertTrue(holder.state.value.carryOver.isEmpty())
        assertFalse(holder.state.value.empty)
    }
}

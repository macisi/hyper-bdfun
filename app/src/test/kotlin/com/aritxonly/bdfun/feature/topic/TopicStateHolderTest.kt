package com.aritxonly.bdfun.feature.topic

import com.aritxonly.bdfun.core.common.AppError
import com.aritxonly.bdfun.core.common.Outcome
import com.aritxonly.bdfun.core.domain.DynamicReportReason
import com.aritxonly.bdfun.core.domain.FeedPageRepository
import com.aritxonly.bdfun.core.domain.TopicRepository
import com.aritxonly.bdfun.core.model.feed.FeedCounts
import com.aritxonly.bdfun.core.model.feed.FeedItem
import com.aritxonly.bdfun.core.model.feed.FeedItemAuthor
import com.aritxonly.bdfun.core.model.feed.FeedPage
import com.aritxonly.bdfun.core.model.feed.FeedPortal
import com.aritxonly.bdfun.core.model.feed.FeedUpPage
import com.aritxonly.bdfun.core.model.topic.TopicDetail
import com.aritxonly.bdfun.core.model.topic.TopicFeedPage
import com.aritxonly.bdfun.core.model.topic.TopicSortOption
import com.aritxonly.bdfun.core.model.topic.TopicStats
import com.aritxonly.bdfun.feature.topic.application.TopicStateHolder
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TopicStateHolderTest {
    private fun feedItem(id: String, liked: Boolean = false, like: Int = 5) = FeedItem(
        id = id,
        author = FeedItemAuthor("UP", "", 1L),
        time = "1小时前",
        text = "text-$id",
        images = emptyList(),
        video = null,
        counts = FeedCounts(like = like, comment = 0, forward = 0, liked = liked),
    )

    private class FakeTopicRepo : TopicRepository {
        var detailResult: Outcome<TopicDetail> = Outcome.Success(
            TopicDetail(100L, "话题", stats = TopicStats(likeCount = 20L, favCount = 40L)),
        )
        var likeResult: Outcome<Boolean> = Outcome.Success(true)
        var favResult: Outcome<Boolean> = Outcome.Success(true)
        var feedHandler: suspend (Long, Int, String) -> Outcome<TopicFeedPage> = { _, _, _ ->
            Outcome.Success(TopicFeedPage(emptyList(), hasMore = false, offset = ""))
        }
        override suspend fun topDetails(topicId: Long) = detailResult
        override suspend fun feed(topicId: Long, sortBy: Int, offset: String, pageSize: Int) =
            feedHandler(topicId, sortBy, offset)
        override suspend fun setTopicLike(topicId: Long, upMid: Long, like: Boolean) = likeResult
        override suspend fun setTopicFavorite(topicId: Long, favorite: Boolean) = favResult
    }

    private class FakeFeedRepo : FeedPageRepository {
        var likeResult: Outcome<Boolean> = Outcome.Success(true)
        override suspend fun dynamicPage(type: String, offset: String, hostMid: Long?) =
            Outcome.Success(FeedPage(emptyList(), "", false))
        override suspend fun dynamicPortal() =
            Outcome.Success(FeedPortal(FeedUpPage(emptyList(), "", false), emptyList(), 0))
        override suspend fun dynamicUpList(offset: String) = Outcome.Success(FeedUpPage(emptyList(), "", false))
        override suspend fun likeFeed(id: String, like: Boolean) = likeResult
        override suspend fun reportDynamic(dynamicId: String, accusedMid: Long, reason: DynamicReportReason) =
            Outcome.Success(Unit)
    }

    @Test
    fun keepsSortOptionsAndDedupesItemsAcrossLoadMoreAndHandlesRetry() = runBlocking {
        val topicRepo = FakeTopicRepo()
        val sorts = listOf(TopicSortOption(2, "热门"), TopicSortOption(3, "最新"))
        var failSecondPage = true
        topicRepo.feedHandler = { _, _, offset ->
            if (offset.isEmpty()) {
                Outcome.Success(TopicFeedPage(listOf(feedItem("1"), feedItem("2")), true, "p2", sorts, 2))
            } else if (failSecondPage) {
                Outcome.Failure(AppError.Network("临时断网"))
            } else {
                Outcome.Success(TopicFeedPage(listOf(feedItem("2"), feedItem("3")), false, "", emptyList(), 2))
            }
        }
        val holder = TopicStateHolder(100L, "初始", topicRepo, FakeFeedRepo(), isLoggedIn = { true })
        holder.refreshFeed()
        assertEquals(listOf("1", "2"), holder.state.value.items.map { it.id })
        assertEquals(2, holder.state.value.sortOptions.size)

        holder.loadMore()
        assertNotNull(holder.state.value.loadMoreError)
        assertTrue(holder.state.value.hasMore)

        failSecondPage = false
        holder.loadMore()
        assertNull(holder.state.value.loadMoreError)
        assertFalse(holder.state.value.hasMore)
        assertEquals(listOf("1", "2", "3"), holder.state.value.items.map { it.id })
        assertEquals(2, holder.state.value.sortOptions.size)
    }

    @Test
    fun rollsBackLikeOnFailureAndBlocksWhenLoggedOut() = runBlocking {
        val feedRepo = FakeFeedRepo()
        val topicRepo = FakeTopicRepo().apply {
            feedHandler = { _, _, _ ->
                Outcome.Success(TopicFeedPage(listOf(feedItem("1", liked = false, like = 5)), false, ""))
            }
        }
        var loggedIn = false
        val holder = TopicStateHolder(100L, "话题", topicRepo, feedRepo, isLoggedIn = { loggedIn })
        holder.refreshFeed()

        assertEquals("请先登录", holder.toggleLike(holder.state.value.items.first()))
        assertEquals(5, holder.state.value.items.first().like)

        loggedIn = true
        feedRepo.likeResult = Outcome.Failure(AppError.Network("失败"))
        assertNotNull(holder.toggleLike(holder.state.value.items.first()))
        assertFalse(holder.state.value.items.first().liked)
        assertEquals(5, holder.state.value.items.first().like)
    }

    @Test
    fun togglesTopicLikeAndFavoriteWithLoginGateAndRollback() = runBlocking {
        val topicRepo = FakeTopicRepo()
        var loggedIn = false
        val holder = TopicStateHolder(100L, "话题", topicRepo, FakeFeedRepo(), isLoggedIn = { loggedIn })
        holder.loadDetail()

        assertEquals("请先登录", holder.toggleTopicLike())
        assertEquals("请先登录", holder.toggleTopicFavorite())
        loggedIn = true

        topicRepo.likeResult = Outcome.Failure(AppError.Network("fail"))
        holder.toggleTopicLike()
        assertFalse(holder.state.value.detail?.isLiked == true)
        assertEquals(20L, holder.state.value.detail?.likeCount)

        topicRepo.likeResult = Outcome.Success(true)
        assertEquals("已点赞话题", holder.toggleTopicLike())
        assertTrue(holder.state.value.detail?.isLiked == true)
        assertEquals(21L, holder.state.value.detail?.likeCount)

        topicRepo.favResult = Outcome.Failure(AppError.Network("fail"))
        holder.toggleTopicFavorite()
        assertFalse(holder.state.value.detail?.isFaved == true)
        assertEquals(40L, holder.state.value.detail?.favCount)

        topicRepo.favResult = Outcome.Success(true)
        assertEquals("已收藏话题", holder.toggleTopicFavorite())
        assertTrue(holder.state.value.detail?.isFaved == true)
        assertEquals(41L, holder.state.value.detail?.favCount)
    }

    @Test
    fun discardsStaleLoadDetailResponseOnOverlappingRefresh() = runBlocking {
        val first = CompletableDeferred<Outcome<TopicDetail>>()
        var calls = 0
        val topicRepo = FakeTopicRepo()
        val holder = TopicStateHolder(
            topicId = 100L,
            initialName = "话题",
            topicRepository = object : TopicRepository by topicRepo {
                override suspend fun topDetails(topicId: Long): Outcome<TopicDetail> {
                    calls++
                    return if (calls == 1) first.await() else Outcome.Success(TopicDetail(topicId, "最新话题"))
                }
            },
            feedRepository = FakeFeedRepo(),
            isLoggedIn = { true },
        )
        val staleJob = async { holder.loadDetail() }
        val freshJob = async { holder.loadDetail() }
        freshJob.await()
        first.complete(Outcome.Success(TopicDetail(100L, "过期话题")))
        staleJob.await()
        assertEquals("最新话题", holder.state.value.detail?.name)
    }
}

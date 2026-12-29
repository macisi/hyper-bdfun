package com.aritxonly.bdfun.feature.library.application

import com.aritxonly.bdfun.core.common.AppError
import com.aritxonly.bdfun.core.common.Outcome
import com.aritxonly.bdfun.core.domain.LibraryRepository
import com.aritxonly.bdfun.core.model.library.CollectedFavoriteItem
import com.aritxonly.bdfun.core.model.library.CollectedFavoriteKind
import com.aritxonly.bdfun.core.model.library.CollectedFavoritePage
import com.aritxonly.bdfun.core.model.library.FavoriteFolder
import com.aritxonly.bdfun.core.model.library.HistoryItem
import com.aritxonly.bdfun.core.model.library.HistoryPage
import com.aritxonly.bdfun.core.model.video.VideoItem
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LibraryCollectedStateHolderTest {
    private val season = CollectedFavoriteItem(101L, 1L, "合集", "", "", 2, 21, CollectedFavoriteKind.UgcSeason, "UP")
    private val folder = CollectedFavoriteItem(202L, 2L, "收藏夹", "", "", 1, 11, CollectedFavoriteKind.CollectedFolder, "UP2")
    private val sampleVideo = VideoItem("BV1xx411c7mD", 1L, "标题", "", "UP", "", 1L, 10L, 1L, 60, 0L)

    @Test fun dispatchesDetailByKindAndUncollectsCorrectEndpoint() = runBlocking {
        val calls = mutableListOf<String>()
        val repo = object : LibraryRepository {
            override suspend fun folders() = Outcome.Success(emptyList<FavoriteFolder>())
            override suspend fun collectedFolders(page: Int) = Outcome.Success(
                CollectedFavoritePage(listOf(season, folder), hasMore = false, total = 2),
            )
            override suspend fun seasonVideos(seasonId: Long, page: Int): Outcome<Pair<List<VideoItem>, Boolean>> {
                calls += "seasonVideos:$seasonId:$page"
                return Outcome.Success(listOf(sampleVideo) to false)
            }
            override suspend fun videos(folderId: Long, page: Int): Outcome<Pair<List<VideoItem>, Boolean>> {
                calls += "folderVideos:$folderId:$page"
                return Outcome.Success(listOf(sampleVideo) to false)
            }
            override suspend fun uncollectSeason(seasonId: Long): Outcome<Unit> {
                calls += "uncollectSeason:$seasonId"
                return Outcome.Success(Unit)
            }
            override suspend fun uncollectFolder(folderId: Long): Outcome<Unit> {
                calls += "uncollectFolder:$folderId"
                return Outcome.Success(Unit)
            }
            override suspend fun history(max: Long, viewAt: Long, business: String) =
                Outcome.Success(HistoryPage(emptyList(), 0, 0, "", false))
            override suspend fun enrich(items: List<HistoryItem>) = Outcome.Success(items)
            override suspend fun watchLater() = Outcome.Success(emptyList<HistoryItem>())
            override suspend fun removeFavorite(aid: Long, folderId: Long) = Outcome.Success(false)
            override suspend fun addFavorite(aid: Long, folderId: Long) = Outcome.Success(false)
            override suspend fun deleteHistory(aid: Long) = Outcome.Success(false)
            override suspend fun deleteWatchLater(aid: Long) = Outcome.Success(false)
        }
        val holder = LibraryCollectedStateHolder(repo) { true }
        holder.loadIfNeeded()
        assertEquals(2, holder.state.value.items.size)

        holder.openDetail(season)
        assertTrue("seasonVideos:101:1" in calls)
        assertEquals(1, holder.state.value.detail.videos.size)

        holder.openDetail(folder)
        assertTrue("folderVideos:202:1" in calls)

        assertNull(holder.uncollect(folder))
        assertTrue("uncollectFolder:202" in calls)
        assertEquals(listOf(season), holder.state.value.items)
        assertNull(holder.state.value.detail.activeItem)

        assertNull(holder.uncollect(season))
        assertTrue("uncollectSeason:101" in calls)
        assertTrue(holder.state.value.items.isEmpty())
    }

    @Test fun cancellingLoadResetsLoadingAndAllowsRetry() = runBlocking {
        val entered = CompletableDeferred<Unit>()
        var block = true
        val repo = object : LibraryRepository {
            override suspend fun folders() = Outcome.Success(emptyList<FavoriteFolder>())
            override suspend fun collectedFolders(page: Int): Outcome<CollectedFavoritePage> {
                if (block) {
                    entered.complete(Unit)
                    awaitCancellation()
                }
                return Outcome.Success(CollectedFavoritePage(listOf(season), hasMore = false, total = 1))
            }
            override suspend fun seasonVideos(seasonId: Long, page: Int): Outcome<Pair<List<VideoItem>, Boolean>> {
                if (block) {
                    entered.complete(Unit)
                    awaitCancellation()
                }
                return Outcome.Success(listOf(sampleVideo) to false)
            }
            override suspend fun videos(folderId: Long, page: Int) = Outcome.Success(emptyList<VideoItem>() to false)
            override suspend fun history(max: Long, viewAt: Long, business: String) =
                Outcome.Success(HistoryPage(emptyList(), 0, 0, "", false))
            override suspend fun enrich(items: List<HistoryItem>) = Outcome.Success(items)
            override suspend fun watchLater() = Outcome.Success(emptyList<HistoryItem>())
            override suspend fun removeFavorite(aid: Long, folderId: Long) = Outcome.Success(false)
            override suspend fun addFavorite(aid: Long, folderId: Long) = Outcome.Success(false)
            override suspend fun deleteHistory(aid: Long) = Outcome.Success(false)
            override suspend fun deleteWatchLater(aid: Long) = Outcome.Success(false)
        }
        val holder = LibraryCollectedStateHolder(repo) { true }
        val job = launch { holder.loadIfNeeded() }
        entered.await()
        job.cancelAndJoin()
        assertFalse(holder.state.value.loading)

        block = false
        holder.loadIfNeeded()
        assertEquals(listOf(season), holder.state.value.items)
    }

    @Test fun transferCopyFromExternalVideosAddsFavoriteAndGuardsEmptyMatch() = runBlocking {
        val addedCalls = mutableListOf<Pair<Long, Long>>()
        val target = FavoriteFolder(id = 77L, title = "默认收藏夹", count = 0, cover = "", attr = 0)
        val repo = object : LibraryRepository {
            override suspend fun folders() = Outcome.Success(listOf(target))
            override suspend fun videos(folderId: Long, page: Int) = Outcome.Success(emptyList<VideoItem>() to false)
            override suspend fun history(max: Long, viewAt: Long, business: String) =
                Outcome.Success(HistoryPage(emptyList(), 0, 0, "", false))
            override suspend fun enrich(items: List<HistoryItem>) = Outcome.Success(items)
            override suspend fun watchLater() = Outcome.Success(emptyList<HistoryItem>())
            override suspend fun removeFavorite(aid: Long, folderId: Long) = Outcome.Success(false)
            override suspend fun addFavorite(aid: Long, folderId: Long): Outcome<Boolean> {
                addedCalls += aid to folderId
                return Outcome.Success(true)
            }
            override suspend fun deleteHistory(aid: Long) = Outcome.Success(false)
            override suspend fun deleteWatchLater(aid: Long) = Outcome.Success(false)
        }
        val holder = LibraryStateHolder(repo) { true }
        holder.loadFavorites()
        val msg = holder.transferSelected(
            moving = false,
            target = target,
            ids = setOf(sampleVideo.bvid),
            externalVideos = listOf(sampleVideo),
        )
        assertEquals("已复制到「默认收藏夹」", msg)
        assertEquals(listOf(sampleVideo.aid to target.id), addedCalls)

        val emptyMsg = holder.transferSelected(
            moving = false,
            target = target,
            ids = setOf("BV_MISSING"),
            externalVideos = listOf(sampleVideo),
        )
        assertEquals("未找到可操作的视频", emptyMsg)
    }
}

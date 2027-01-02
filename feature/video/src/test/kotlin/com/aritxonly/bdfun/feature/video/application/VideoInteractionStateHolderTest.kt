package com.aritxonly.bdfun.feature.video.application

import com.aritxonly.bdfun.core.model.video.VideoDetailOwner

import com.aritxonly.bdfun.core.model.video.VideoDetailInfo

import com.aritxonly.bdfun.core.model.video.VideoDetailCounts

import com.aritxonly.bdfun.core.common.*
import com.aritxonly.bdfun.core.domain.VideoActionsRepository
import com.aritxonly.bdfun.core.model.library.FavoriteFolder
import com.aritxonly.bdfun.core.model.video.VideoDetail
import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Test

class VideoInteractionStateHolderTest {
    private val detail = VideoDetail(
        bvid = "one",
        aid = 42,
        title = "标题",
        cover = "",
        desc = "简介",
        owner = VideoDetailOwner(
            ownerName = "UP",
            ownerFace = "",
            ownerMid = 7,
            ownerSign = "",
        ),
        counts = VideoDetailCounts(
            play = 0,
            danmaku = 0,
            like = 10,
            coin = 3,
            favorite = 4,
            share = 0,
            reply = 0,
        ),
        info = VideoDetailInfo(
            pubdate = 0,
            duration = 10,
            cid = 12,
            tname = "分区",
            pages = emptyList(),
        ),
    )
    @Test fun seasonSubscriptionOnlyChangesAfterSuccessfulWrite() = runBlocking {
        val repo = Fake()
        val holder = VideoInteractionStateHolder(repo)
        holder.bind(detail.copy(info = detail.info.copy(ugcSeasonId = 9)))
        holder.loadSeasonFavorite()
        assertEquals(false, holder.state.value.seasonFav)
        assertNull(holder.toggleSeasonFavorite())
        assertEquals(true, holder.state.value.seasonFav)
        repo.seasonFail = true
        assertNotNull(holder.toggleSeasonFavorite())
        assertEquals(true, holder.state.value.seasonFav)
    }

    private class Fake : VideoActionsRepository {
        var seasonValue = false
        var seasonFail = false
        override suspend fun seasonFavorite(bvid: String): Outcome<Boolean> = Outcome.Success(seasonValue)
        override suspend fun setSeasonFavorite(seasonId: Long, enabled: Boolean): Outcome<Unit> {
            if (seasonFail) return Outcome.Failure(AppError.Network("offline"))
            seasonValue = enabled
            return Outcome.Success(Unit)
        }
        var likeAction: suspend () -> Outcome<Unit> = { Outcome.Success(Unit) }
        var favoriteAction: suspend () -> Outcome<Boolean> = { Outcome.Success(true) }
        var foldersAction: suspend () -> Outcome<List<FavoriteFolder>> = { Outcome.Success(listOf(FavoriteFolder(1, "默认", 0, ""))) }
        var createdTitle: String? = null
        var createdPrivacy: Int? = null
        var createAction: suspend (String, Int) -> Outcome<FavoriteFolder> = { title, _ ->
            Outcome.Success(FavoriteFolder(99, title, 0, ""))
        }
        var coinResult: Outcome<Unit> = Outcome.Success(Unit)
        var calls = 0
        var removals = mutableListOf<Long>()
        override suspend fun like(aid: Long, enabled: Boolean): Outcome<Unit> { calls++; return likeAction() }
        override suspend fun dislike(aid: Long, enabled: Boolean) = likeAction()
        override suspend fun coin(aid: Long, count: Int, alsoLike: Boolean) = coinResult
        override suspend fun follow(mid: Long, enabled: Boolean) = likeAction()
        override suspend fun watchLater(aid: Long): Outcome<Boolean> = Outcome.Success(false)
        override suspend fun folders() = foldersAction()
        override suspend fun createFolder(title: String, privacy: Int): Outcome<FavoriteFolder> {
            createdTitle = title
            createdPrivacy = privacy
            return createAction(title, privacy)
        }
        override suspend fun folderIds(aid: Long): Outcome<Set<Long>> = Outcome.Success(setOf(1))
        override suspend fun setFavorite(aid: Long, folderId: Long, enabled: Boolean): Outcome<Boolean> {
            removals += folderId
            return favoriteAction()
        }
        override suspend fun removeFavorites(aid: Long, folderIds: Set<Long>): Outcome<Unit> = Outcome.Failure(AppError.Network("offline"))
    }
    private fun holder(fake: Fake = Fake()) = VideoInteractionStateHolder(fake).apply { bind(detail) }

    @Test fun failedLikeRollsBackCountAndHighlight() = runBlocking {
        val fake = Fake().apply { likeAction = { Outcome.Failure(AppError.Network("offline")) } }
        val holder = holder(fake)
        assertEquals("offline", holder.toggleLike())
        assertFalse(holder.state.value.liked)
        assertEquals(10L, holder.state.value.likeCount)
        assertFalse(holder.state.value.busy)
    }

    @Test fun cancelledOptimisticWriteRollsBackAndUnlocks() = runBlocking {
        val gate = CompletableDeferred<Unit>()
        val fake = Fake().apply { likeAction = { gate.await(); Outcome.Success(Unit) } }
        val holder = holder(fake)
        val job = launch(start = CoroutineStart.UNDISPATCHED) { holder.toggleLike() }
        assertTrue(holder.state.value.liked)
        job.cancelAndJoin()
        assertFalse(holder.state.value.liked)
        assertFalse(holder.state.value.busy)
    }

    @Test fun repeatedLikeDoesNotSubmitTwice() = runBlocking {
        val gate = CompletableDeferred<Unit>()
        val fake = Fake().apply { likeAction = { gate.await(); Outcome.Success(Unit) } }
        val holder = holder(fake)
        val job = launch(start = CoroutineStart.UNDISPATCHED) { holder.toggleLike() }
        assertNull(holder.toggleLike())
        assertEquals(1, fake.calls)
        gate.complete(Unit); job.join()
        assertEquals(11L, holder.state.value.likeCount)
    }

    @Test fun oldFailureCannotRollbackNewEpisode() = runBlocking {
        val gate = CompletableDeferred<Unit>()
        val fake = Fake().apply { likeAction = { gate.await(); Outcome.Failure(AppError.Network("offline")) } }
        val holder = holder(fake)
        val job = launch(start = CoroutineStart.UNDISPATCHED) { holder.toggleLike() }
        holder.bind(detail.copy(
            bvid = "two",
            aid = 43,
            interaction = detail.interaction.copy(
                liked = true,
            ),
            counts = detail.counts.copy(
                like = 100,
            ),
        ))
        gate.complete(Unit); job.join()
        assertTrue(holder.state.value.liked)
        assertEquals(100L, holder.state.value.likeCount)
        assertFalse(holder.state.value.busy)
    }

    @Test fun failedDislikeRestoresExistingLike() = runBlocking {
        val fake = Fake().apply { likeAction = { Outcome.Failure(AppError.Network("offline")) } }
        val holder = VideoInteractionStateHolder(fake).apply { bind(detail.copy(
            interaction = detail.interaction.copy(
                liked = true,
            ),
        )) }
        holder.toggleDislike()
        assertTrue(holder.state.value.liked)
        assertFalse(holder.state.value.disliked)
        assertEquals(10L, holder.state.value.likeCount)
    }

    @Test fun relationResponseCannotOverwriteRecentFollow() = runBlocking {
        val holder = holder()
        val old = holder.relationToken()
        holder.toggleFollow(7)
        holder.restoreFollowed(false, old)
        assertTrue(holder.state.value.followed)
    }

    @Test fun staffFollowIsIndependentFromOwner() = runBlocking {
        val holder = holder()
        val token = holder.staffRelationToken()
        holder.restoreStaffRelations(mapOf(8L to AuthorRelation(followed = true)), token)
        assertTrue(holder.state.value.memberRelations.getValue(8L).followed)
        assertEquals("已取消关注", holder.toggleStaffFollow(8))
        assertFalse(holder.state.value.memberRelations.getValue(8L).followed)
        assertFalse(holder.state.value.followed)
        holder.restoreStaffRelations(mapOf(8L to AuthorRelation(followed = true)), token)
        assertFalse(holder.state.value.memberRelations.getValue(8L).followed)
    }

    @Test fun staffFollowOnlyInvalidatesTouchedMember() = runBlocking {
        val holder = holder()
        val token = holder.staffRelationToken()
        holder.toggleStaffFollow(8)
        holder.restoreStaffRelations(
            mapOf(8L to AuthorRelation(followed = false), 9L to AuthorRelation(followed = true)),
            token,
        )
        assertTrue(holder.state.value.memberRelations.getValue(8L).followed)
        assertTrue(holder.state.value.memberRelations.getValue(9L).followed)
    }

    @Test fun rejectedFolderWriteKeepsSelectionAndReleasesPending() = runBlocking {
        val fake = Fake().apply { favoriteAction = { Outcome.Success(false) } }
        val holder = holder(fake)
        holder.loadFavorites()
        assertEquals("取消收藏失败", holder.toggleFolder(1))
        assertEquals(setOf(1L), holder.state.value.folderIds)
        assertNull(holder.state.value.pendingFolder)
        assertFalse(holder.state.value.busy)
    }

    @Test fun cancelledFolderPrefetchCanRetry() = runBlocking {
        val fake = Fake().apply { foldersAction = { awaitCancellation() } }
        val holder = holder(fake)
        val job = launch(start = CoroutineStart.UNDISPATCHED) { holder.loadFavorites() }
        job.cancelAndJoin()
        assertFalse(holder.state.value.favoritesLoading)
        assertFalse(holder.state.value.favoritesLoaded)
        fake.foldersAction = { Outcome.Success(emptyList()) }
        holder.loadFavorites()
        assertTrue(holder.state.value.favoritesLoaded)
    }

    @Test fun tripleKeepsSuccessfulPartsWhenCoinFails() = runBlocking {
        val fake = Fake().apply { coinResult = Outcome.Failure(AppError.Network("offline")) }
        val holder = holder(fake)
        assertEquals("一键三连部分失败", holder.tripleAction())
        assertTrue(holder.state.value.liked)
        assertFalse(holder.state.value.coined)
        assertTrue(holder.state.value.favorited)
        assertEquals(11L, holder.state.value.likeCount)
        assertEquals(3L, holder.state.value.coinCount)
    }

    @Test fun declinedWatchLaterDoesNotReportSuccess() = runBlocking {
        assertEquals("添加稍后再看失败", holder().watchLater())
    }

    @Test fun coinWithAlsoLikeMarksLikedAndBumpsCountOnce() = runBlocking {
        val fake = Fake()
        val holder = holder(fake)
        assertEquals("投币成功", holder.coin(count = 2, alsoLike = true))
        assertTrue(holder.state.value.coined)
        assertTrue(holder.state.value.liked)
        assertEquals(5L, holder.state.value.coinCount)
        assertEquals(11L, holder.state.value.likeCount)
        // 已经点赞过时再投币不应重复加赞。
        holder.coin(count = 1, alsoLike = true)
        assertEquals(11L, holder.state.value.likeCount)
    }

    @Test fun createdFolderUsesPrivacyAndIsPrependedForAutoSelection() = runBlocking {
        val fake = Fake()
        val holder = holder(fake)
        holder.loadFavorites()
        val result = holder.createFolder("  新夹  ", isPublic = false)
        assertTrue(result is Outcome.Success)
        assertEquals("新夹", fake.createdTitle)
        assertEquals(1, fake.createdPrivacy)
        assertEquals(listOf(99L, 1L), holder.state.value.folders.map { it.id })
        assertEquals(99L, holder.state.value.lastCreatedFolderId)
        assertFalse(holder.state.value.creatingFolder)
        holder.createFolder("公开夹", isPublic = true)
        assertEquals(0, fake.createdPrivacy)
    }

    @Test fun invalidOrFailedFolderCreationLeavesListAndSelectionUntouched() = runBlocking {
        val fake = Fake()
        fake.createAction = { _, _ -> Outcome.Failure(AppError.Network("offline")) }
        val holder = holder(fake)
        holder.loadFavorites()
        assertTrue(holder.createFolder("   ", isPublic = false) is Outcome.Failure)
        assertTrue(holder.createFolder("夹".repeat(21), isPublic = false) is Outcome.Failure)
        assertNull(fake.createdTitle)
        assertTrue(holder.createFolder("新夹", isPublic = false) is Outcome.Failure)
        assertEquals(listOf(1L), holder.state.value.folders.map { it.id })
        assertNull(holder.state.value.lastCreatedFolderId)
        assertFalse(holder.state.value.creatingFolder)
    }

    @Test fun prefetchDoesNotDropFolderCreatedWhileLoading() = runBlocking {
        val gate = CompletableDeferred<Unit>()
        val fake = Fake().apply {
            foldersAction = { gate.await(); Outcome.Success(listOf(FavoriteFolder(1, "默认", 0, ""))) }
        }
        val holder = holder(fake)
        val job = launch(start = CoroutineStart.UNDISPATCHED) { holder.loadFavorites() }
        assertTrue(holder.state.value.favoritesLoading)
        assertTrue(holder.createFolder("新夹", isPublic = false) is Outcome.Success)
        gate.complete(Unit)
        job.join()
        assertEquals(listOf(99L, 1L), holder.state.value.folders.map { it.id })
        assertTrue(holder.state.value.favoritesLoaded)
    }

    @Test fun applyFoldersFlagsSavingAndDoesNotMoveRejectedFolderIds() = runBlocking {
        val gate = CompletableDeferred<Unit>()
        val fake = Fake().apply { favoriteAction = { gate.await(); Outcome.Success(true) } }
        val holder = holder(fake)
        holder.loadFavorites()
        val job = launch(start = CoroutineStart.UNDISPATCHED) { holder.applyFolders(setOf(1, 2)) }
        assertTrue(holder.state.value.savingFolders)
        assertTrue(holder.createFolder("新夹", isPublic = false) is Outcome.Failure)
        gate.complete(Unit)
        job.join()
        assertFalse(holder.state.value.savingFolders)
        assertEquals(setOf(1L, 2L), holder.state.value.folderIds)
        assertTrue(holder.state.value.favorited)

        val rejected = Fake().apply { favoriteAction = { Outcome.Success(false) } }
        val strict = holder(rejected)
        strict.loadFavorites()
        assertEquals("部分收藏夹保存失败", strict.applyFolders(emptySet()))
        assertEquals(setOf(1L), strict.state.value.folderIds)
        assertTrue(strict.state.value.favorited)
    }
}

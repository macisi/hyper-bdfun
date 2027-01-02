package com.aritxonly.bdfun.feature.library.application

import com.aritxonly.bdfun.core.common.*
import com.aritxonly.bdfun.core.domain.LibraryRepository
import com.aritxonly.bdfun.core.domain.HistoryDeleteTarget
import com.aritxonly.bdfun.core.model.library.*
import com.aritxonly.bdfun.core.model.video.VideoItem
import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Test

class LibraryStateHolderTest {
    @Test fun deletingFoldersKeepsTheActiveIdAndFallsBackOnlyWhenRemoved() = runBlocking {
        val holder = LibraryStateHolder(Fake().apply {
            videos = listOf(video(1))
            folderList = listOf(
                FavoriteFolder(1, "默认夹", 2, "", canDelete = false),
                FavoriteFolder(2, "第二个", 2, "", canDelete = true),
                FavoriteFolder(3, "第三个", 2, "", canDelete = true),
                FavoriteFolder(4, "第四个", 2, "", canDelete = true),
            )
        })
        holder.loadFavorites()
        holder.loadFolder(3)
        holder.foldersDeleted(setOf(1L, 3L))
        val after = holder.state.value.favorites
        assertEquals(listOf(1L, 2L, 4L), after.folders.map { it.id })
        assertEquals(2, after.index)
        holder.foldersDeleted(setOf(4L))
        assertEquals(0, holder.state.value.favorites.index)
        assertEquals(listOf(video(1)), holder.state.value.favorites.videos)
    }

    @Test fun deleteFolderRemoteUsesSingleRepositoryAndRejectsDefaultFolder() = runBlocking {
        val fake = Fake().apply {
            folderList = listOf(
                FavoriteFolder(1, "默认夹", 1, "", canDelete = false),
                FavoriteFolder(2, "自建夹", 1, "", canDelete = true),
            )
        }
        val holder = LibraryStateHolder(fake)
        holder.loadFavorites()
        assertTrue(holder.deleteFolderRemote(1L) is Outcome.Failure)
        assertTrue(holder.deleteFolderRemote(99L) is Outcome.Failure)
        assertTrue(fake.deletedFolders.isEmpty())
        assertTrue(holder.deleteFolderRemote(2L) is Outcome.Success)
        assertEquals(listOf(2L), fake.deletedFolders)
    }

    private fun video(id: Long) = VideoItem("BV$id", id, "标题", "", "UP", "", 1, 0, 0, 1, 0)
    private fun history(id: Long, business: String = "") = HistoryItem("BV$id", "标题", "", "UP", 0, 0, 10,
        source = com.aritxonly.bdfun.core.model.library.HistoryItemSource(aid = id, business = business))
    private class Fake : LibraryRepository {
        var videos = emptyList<VideoItem>()
        var history = HistoryPage(emptyList(), 0, 0, "", false)
        var later = emptyList<HistoryItem>()
        var success = true
        var historyBatch = 1
        var laterBatch = 1
        override val historyBatchSize get() = historyBatch
        override val watchLaterBatchSize get() = laterBatch
        val historyBatches = mutableListOf<List<HistoryDeleteTarget>>()
        val laterBatches = mutableListOf<List<Long>>()
        var failBatch = false
        override suspend fun deleteHistoryBatch(targets: List<HistoryDeleteTarget>): Outcome<Set<HistoryDeleteTarget>> {
            historyBatches += targets
            if (historyBatch == 1) return super.deleteHistoryBatch(targets)
            return if (failBatch && historyBatches.size == 2) Outcome.Failure(AppError.Network("offline")) else Outcome.Success(targets.toSet())
        }
        override suspend fun deleteWatchLaterBatch(aids: List<Long>): Outcome<Set<Long>> {
            laterBatches += aids
            if (laterBatch == 1) return super.deleteWatchLaterBatch(aids)
            return if (failBatch && laterBatches.size == 2) Outcome.Failure(AppError.Network("offline")) else Outcome.Success(aids.toSet())
        }
        var batchSize = 1
        override val favoriteBatchSize get() = batchSize
        val batchCalls = mutableListOf<List<Long>>()
        var batchResult: ((List<Long>) -> Outcome<Set<Long>>)? = null
        var createdTitle: String? = null
        var createdPrivacy: Int? = null
        var createdIntro: String? = null
        var nextCreatedId = 9L
        var createAction: suspend (String, Int) -> Outcome<FavoriteFolder> = { title, _ ->
            Outcome.Success(FavoriteFolder(nextCreatedId++, title, 0, ""))
        }
        override suspend fun createFolder(title: String, privacy: Int, intro: String): Outcome<FavoriteFolder> {
            createdTitle = title
            createdPrivacy = privacy
            createdIntro = intro
            return createAction(title, privacy)
        }
        data class EditFolderCall(
            val id: Long, val title: String, val intro: String, val privacy: Int, val cover: String,
        )
        val editCalls = mutableListOf<EditFolderCall>()
        var editResult: ((EditFolderCall) -> Outcome<FavoriteFolder>)? = null
        override suspend fun editFolder(
            folderId: Long, title: String, intro: String, privacy: Int, cover: String,
        ): Outcome<FavoriteFolder> {
            val call = EditFolderCall(folderId, title, intro, privacy, cover)
            editCalls += call
            return editResult?.invoke(call) ?: Outcome.Success(
                FavoriteFolder(folderId, title, 0, "", intro, if (privacy == 0) 22 else 23),
            )
        }
        val deletedFolders = mutableListOf<Long>()
        var deleteResult: (Long) -> Outcome<Unit> = { Outcome.Success(Unit) }
        override suspend fun deleteFolder(folderId: Long): Outcome<Unit> {
            deletedFolders += folderId
            return deleteResult(folderId)
        }
        override suspend fun removeFavorites(aids: List<Long>, folderId: Long): Outcome<Set<Long>> {
            batchCalls += aids
            return batchResult?.invoke(aids) ?: super.removeFavorites(aids, folderId)
        }
        val historyDeletes = mutableListOf<Pair<Long, String>>()
        override suspend fun deleteHistory(aid: Long, business: String): Outcome<Boolean> {
            historyDeletes += aid to business
            return Outcome.Success(success)
        }
        val removed = mutableListOf<Pair<Long, Long>>()
        val added = mutableListOf<Pair<Long, Long>>()
        var requestedCursor: Triple<Long, Long, String>? = null
        var loadingVideo: (suspend (Long) -> Unit)? = null
        var videoPage: ((Int) -> Outcome<Pair<List<VideoItem>, Boolean>>)? = null
        var folderVideos: ((Long, Int) -> Outcome<Pair<List<VideoItem>, Boolean>>)? = null
        var folderList = listOf(FavoriteFolder(1, "原夹", 2, ""), FavoriteFolder(2, "目标夹", 2, ""))
        override suspend fun folders() = Outcome.Success(folderList)
        val requestedFolders = mutableListOf<Long>()
        override suspend fun videos(folderId: Long, page: Int): Outcome<Pair<List<VideoItem>, Boolean>> {
            requestedFolders += folderId
            loadingVideo?.invoke(folderId)
            videoPage?.let { return it(page) }
            folderVideos?.let { return it(folderId, page) }
            return Outcome.Success(videos to (page == 1))
        }
        override suspend fun history(max: Long, viewAt: Long, business: String): Outcome<HistoryPage> {
            requestedCursor = Triple(max, viewAt, business); return Outcome.Success(history)
        }
        override suspend fun enrich(items: List<HistoryItem>) = Outcome.Failure(AppError.Network("offline"))
        override suspend fun watchLater() = Outcome.Success(later)
        override suspend fun removeFavorite(aid: Long, folderId: Long): Outcome<Boolean> {
            removed += aid to folderId; return Outcome.Success(success)
        }
        override suspend fun addFavorite(aid: Long, folderId: Long): Outcome<Boolean> {
            added += aid to folderId; return Outcome.Success(success)
        }
        override suspend fun deleteHistory(aid: Long) = Outcome.Success(success)
        override suspend fun deleteWatchLater(aid: Long) = Outcome.Success(success)
    }

    @Test fun favoritePlaylistContinuesPastHundredAndAnEmptyMappedPage() = runBlocking {
        val source = Fake()
        val requested = mutableListOf<Int>()
        source.videoPage = { page ->
            requested += page
            val items = if (page == 6) emptyList() else (0 until 20).map { video((page * 100 + it).toLong()) }
            Outcome.Success(items to (page < 8))
        }
        val holder = LibraryStateHolder(source)
        holder.loadFavorites()
        var result = emptyList<VideoItem>()
        holder.completeFavoritePlaylist(holder.state.value.favorites.revision) { result = it; true }
        assertEquals((1..8).toList(), requested)
        assertEquals(140, result.size)
        assertEquals("BV800", result[120].bvid)
    }

    @Test fun favoritePlaylistRetriesFailedPageWithoutLosingOrder() = runBlocking {
        val source = Fake()
        var attempts = 0
        source.videoPage = { page ->
            if (page == 2 && attempts++ == 0) Outcome.Failure(AppError.Network("offline"))
            else Outcome.Success(listOf(video(page.toLong())) to (page < 3))
        }
        val holder = LibraryStateHolder(source)
        holder.loadFavorites()
        var result = emptyList<VideoItem>()
        holder.completeFavoritePlaylist(holder.state.value.favorites.revision) { result = it; true }
        assertEquals(listOf("BV1", "BV2", "BV3"), result.map { it.bvid })
        assertEquals(2, attempts)
    }

    @Test fun historyAndLaterUseChunksAndRetainFailedBatch() = runBlocking {
        for (mode in 1..2) {
            val source = Fake(); val entries = (1L..25L).map {
                history(it).copy(source = com.aritxonly.bdfun.core.model.library.HistoryItemSource(
                    aid = it, historyKid = it + 1000, business = "pgc"))
            }
            source.history = HistoryPage(entries, 0, 0, "", false); source.later = entries
            source.historyBatch = 20; source.laterBatch = 20; source.failBatch = true
            val holder = LibraryStateHolder(source, deleteWait = {})
            if (mode == 1) holder.loadHistory() else holder.loadWatchLater()
            assertEquals("部分删除失败，请重试", holder.deleteSelected(mode, entries.map { it.bvid }.toSet()))
            val remaining = if (mode == 1) holder.state.value.history.entries else holder.state.value.watchLater
            assertEquals((21L..25L).map { "BV$it" }, remaining.map { it.bvid })
            if (mode == 1) {
                assertEquals(listOf(20, 5), source.historyBatches.map { it.size })
                assertEquals(HistoryDeleteTarget(1001, "pgc"), source.historyBatches.first().first())
            } else assertEquals(listOf(20, 5), source.laterBatches.map { it.size })
            source.failBatch = false
            assertEquals("已删除 5 项", holder.deleteSelected(mode, remaining.map { it.bvid }.toSet()))
        }
    }

    @Test fun multipleSuccessfulChunksPublishOnlyOneRemovalPerTab() = runBlocking {
        for (mode in 0..2) {
            val fake = Fake()
            val ids = 1L..43L
            fake.videos = ids.map(::video)
            fake.later = ids.map(::history)
            fake.history = HistoryPage(fake.later, 0, 0, "", false)
            fake.historyBatch = 20
            fake.laterBatch = 20
            fake.batchSize = 20
            fake.batchResult = { Outcome.Success(it.toSet()) }
            val holder = LibraryStateHolder(fake, deleteWait = {})
            when (mode) {
                0 -> holder.loadFavorites()
                1 -> holder.loadHistory()
                else -> holder.loadWatchLater()
            }
            val keys = ids.map { "BV$it" }.toSet()
            holder.deleteSelected(mode, keys)
            assertEquals(1, holder.state.value.removalSeq)
            assertEquals(keys, holder.state.value.removedKeys)
        }
    }

    @Test fun favoriteChunksKeepFailedBatchForRetry() = runBlocking {
        val source = Fake(); source.videos = (1L..25L).map { video(it) }; source.batchSize = 20
        source.batchResult = { if (it.first() == 1L) Outcome.Success(it.toSet()) else Outcome.Failure(AppError.Network("offline")) }
        val waits = mutableListOf<Long>(); val holder = LibraryStateHolder(source, deleteWait = { waits += it })
        holder.loadFavorites()
        assertEquals("部分删除失败，请重试", holder.deleteSelected(0, source.videos.map { it.bvid }.toSet()))
        assertEquals(listOf(20, 5), source.batchCalls.map { it.size })
        assertEquals(listOf(800L), waits)
        assertEquals((21L..25L).map { "BV$it" }, holder.state.value.favorites.videos.map { it.bvid })
        source.batchResult = { Outcome.Success(it.toSet()) }
        assertEquals("已删除 5 项", holder.deleteSelected(0, holder.state.value.favorites.videos.map { it.bvid }.toSet()))
    }

    @Test fun historyPreservesBusinessAndStopsAfterConsecutiveFailures() = runBlocking {
        val source = Fake(); source.history = HistoryPage((1L..4L).map { history(it, if (it == 1L) "pgc" else "archive") }, 0, 0, "", false)
        val waits = mutableListOf<Long>(); val holder = LibraryStateHolder(source, deleteWait = { waits += it })
        holder.loadHistory(); source.success = false
        holder.deleteSelected(1, (1L..4L).map { "BV$it" }.toSet())
        assertEquals(listOf(1L to "pgc", 2L to "archive", 3L to "archive"), source.historyDeletes)
        assertEquals(listOf(800L, 800L), waits)
        assertEquals(4, holder.state.value.history.entries.size)
    }

    @Test fun failedDeletesStayVisibleAcrossAllThreeTabs() = runBlocking {
        val source = Fake(); source.videos = listOf(video(1)); source.later = listOf(history(1))
        source.history = HistoryPage(source.later, 10, 20, "archive", true)
        val holder = LibraryStateHolder(source)
        holder.loadFavorites(); holder.loadHistory(); holder.loadWatchLater(); source.success = false
        for (tab in 0..2) assertEquals("部分删除失败，请重试", holder.deleteSelected(tab, setOf("BV1")))
        assertEquals(1, holder.state.value.favorites.videos.size)
        assertEquals(1, holder.state.value.history.entries.size)
        assertEquals(1, holder.state.value.watchLater.size)
        assertFalse(holder.state.value.busy)
    }

    @Test fun successfulDeleteRemovesOnlySelectedItem() = runBlocking {
        val source = Fake(); source.videos = listOf(video(1), video(2))
        val holder = LibraryStateHolder(source); holder.loadFavorites()
        assertEquals("已删除 1 项", holder.deleteSelected(0, setOf("BV1")))
        assertEquals(listOf("BV2"), holder.state.value.favorites.videos.map { it.bvid })
        assertEquals(listOf(1L to 1L), source.removed)
    }

    @Test fun failedMoveKeepsSourceAndNeverDeletesAfterFailedAdd() = runBlocking {
        val source = Fake(); source.videos = listOf(video(1))
        val holder = LibraryStateHolder(source); holder.loadFavorites(); source.success = false
        holder.transferSelected(true, FavoriteFolder(2, "目标夹", 0, ""), setOf("BV1"))
        assertTrue(source.removed.isEmpty())
        assertEquals(1, holder.state.value.favorites.videos.size)
    }

    @Test fun moveIntoSameFolderCannotDeleteSource() = runBlocking {
        val source = Fake(); source.videos = listOf(video(1))
        val holder = LibraryStateHolder(source); holder.loadFavorites()
        assertEquals("已在「原夹」中", holder.transferSelected(true, FavoriteFolder(1, "原夹", 1, ""), setOf("BV1")))
        assertTrue(source.added.isEmpty()); assertTrue(source.removed.isEmpty())
        assertEquals(1, holder.state.value.favorites.videos.size)
    }

    @Test fun createdFolderIsPrependedAndExposedForAutoSelection() = runBlocking {
        val source = Fake()
        val holder = LibraryStateHolder(source)
        holder.loadFavorites()
        val result = holder.createFolder("  新夹  ", isPublic = false)
        assertTrue(result is Outcome.Success)
        assertEquals("新夹", source.createdTitle)
        assertEquals(1, source.createdPrivacy)
        assertEquals(listOf(9L, 1L, 2L), holder.state.value.favorites.folders.map { it.id })
        assertEquals(1, holder.state.value.favorites.index)
        assertEquals(9L, holder.state.value.favorites.createdFolderId)
        assertFalse(holder.state.value.favorites.creatingFolder)
        holder.createFolder("公开夹", isPublic = true)
        assertEquals(0, source.createdPrivacy)
        assertEquals(2, holder.state.value.favorites.index)
    }

    @Test fun creatingFolderFromTransferKeepsOriginalSourceForMove() = runBlocking {
        val source = Fake()
        source.videos = listOf(video(1))
        val holder = LibraryStateHolder(source)
        holder.loadFavorites()
        holder.createFolder("新夹", isPublic = false)
        val favorites = holder.state.value.favorites
        assertEquals(1, favorites.index)
        assertEquals("原夹", favorites.folders[favorites.index].title)
        val created = favorites.folders.first { it.id == 9L }
        holder.transferSelected(moving = true, target = created, ids = setOf("BV1"))
        assertEquals(listOf(1L to 9L), source.added)
        assertEquals(listOf(1L to 1L), source.removed)
        assertEquals("原夹", holder.state.value.favorites.folders[holder.state.value.favorites.index].title)
    }

    @Test fun editingLegacyFolderWithoutAttrKeepsCustomFolderSemantics() = runBlocking {
        val source = Fake()
        source.folderList = listOf(FavoriteFolder(1, "旧收藏夹", 2, ""))
        source.editResult = { call -> Outcome.Success(FavoriteFolder(call.id, call.title, 0, "")) }
        val holder = LibraryStateHolder(source)
        holder.loadFavorites()
        assertTrue(holder.editFolder(1, "新名字", isPublic = false) is Outcome.Success)
        val folder = holder.state.value.favorites.folders.single()
        assertEquals(3, folder.attr)
        assertFalse(folder.isDefault)
        assertTrue(holder.deleteFolder(1) is Outcome.Success)
    }

    @Test fun invalidOrFailedFolderCreationLeavesFoldersUntouched() = runBlocking {
        val source = Fake()
        source.createAction = { _, _ -> Outcome.Failure(AppError.Network("offline")) }
        val holder = LibraryStateHolder(source)
        holder.loadFavorites()
        assertTrue(holder.createFolder("  ", isPublic = false) is Outcome.Failure)
        assertTrue(holder.createFolder("夹".repeat(21), isPublic = false) is Outcome.Failure)
        assertNull(source.createdTitle)
        assertTrue(holder.createFolder("新夹", isPublic = false) is Outcome.Failure)
        assertEquals(listOf(1L, 2L), holder.state.value.favorites.folders.map { it.id })
        assertNull(holder.state.value.favorites.createdFolderId)
        assertFalse(holder.state.value.favorites.creatingFolder)
    }

    @Test fun editingFolderUpdatesTitlePrivacyAndKeepsListCount() = runBlocking {
        val source = Fake()
        source.folderList = listOf(
            FavoriteFolder(1, "原夹", 2, "https://cover", intro = "简介", attr = 22,
                sourceCover = "https://raw.cover/1.jpg"),
            FavoriteFolder(2, "目标夹", 2, "", attr = 22),
        )
        source.videos = listOf(video(1))
        val holder = LibraryStateHolder(source)
        holder.loadFavorites()
        val result = holder.editFolder(1, "  新名字  ", isPublic = false)
        assertTrue(result is Outcome.Success)
        val call = source.editCalls.single()
        assertEquals(1L, call.id)
        assertEquals("新名字", call.title)
        assertEquals("简介", call.intro)
        assertEquals(1, call.privacy)
        assertEquals("https://raw.cover/1.jpg", call.cover)
        val folder = holder.state.value.favorites.folders.first()
        assertEquals("新名字", folder.title)
        assertEquals(2, folder.count)
        assertEquals("https://cover", folder.cover)
        assertEquals(23, folder.attr)
        assertEquals("简介", folder.intro)
        assertEquals(0, holder.state.value.favorites.index)
        assertEquals(listOf("BV1"), holder.state.value.favorites.videos.map { it.bvid })
        assertFalse(holder.state.value.favorites.folderMutating)
    }

    @Test fun editingPublicFolderSendsPrivacyZeroAndPreservesDefaultFlags() = runBlocking {
        val source = Fake()
        source.folderList = listOf(FavoriteFolder(1, "原夹", 2, "", attr = 3))
        source.editResult = { call -> Outcome.Success(FavoriteFolder(call.id, call.title, 0, "", attr = null)) }
        val holder = LibraryStateHolder(source)
        holder.loadFavorites()
        assertTrue(holder.editFolder(1, "公开夹", isPublic = true) is Outcome.Success)
        assertEquals(0, source.editCalls.single().privacy)
        assertEquals(2, holder.state.value.favorites.folders.single().attr)
    }

    @Test fun invalidMissingOrFailedFolderEditKeepsFolderUntouched() = runBlocking {
        val source = Fake()
        source.folderList = listOf(FavoriteFolder(1, "原夹", 2, "", attr = 22))
        val holder = LibraryStateHolder(source)
        holder.loadFavorites()
        assertTrue(holder.editFolder(1, "  ", isPublic = false) is Outcome.Failure)
        assertTrue(holder.editFolder(99, "新名字", isPublic = false) is Outcome.Failure)
        source.editResult = { Outcome.Failure(AppError.Network("offline")) }
        assertTrue(holder.editFolder(1, "新名字", isPublic = false) is Outcome.Failure)
        assertEquals(1, source.editCalls.size)
        assertEquals("原夹", holder.state.value.favorites.folders.single().title)
        assertFalse(holder.state.value.favorites.folderMutating)
    }

    @Test fun deletingCurrentFolderSelectsNextAndLoadsItsVideos() = runBlocking {
        val source = Fake()
        source.folderList = listOf(
            FavoriteFolder(1, "一", 1, "", attr = 22),
            FavoriteFolder(2, "二", 0, "", attr = 22),
        )
        source.videos = listOf(video(1))
        val holder = LibraryStateHolder(source)
        holder.loadFavorites()
        assertEquals(listOf(1L), source.requestedFolders)
        assertTrue(holder.deleteFolder(1) is Outcome.Success)
        assertEquals(listOf(2L), holder.state.value.favorites.folders.map { it.id })
        assertEquals(0, holder.state.value.favorites.index)
        assertEquals(listOf(1L, 2L), source.requestedFolders)
        assertEquals(listOf(1L), source.deletedFolders)
        assertFalse(holder.state.value.favorites.folderMutating)
    }

    @Test fun deletingFolderBeforeCurrentKeepsSameSelectedFolder() = runBlocking {
        val source = Fake()
        source.folderList = listOf(
            FavoriteFolder(1, "一", 0, "", attr = 22),
            FavoriteFolder(2, "二", 0, "", attr = 22),
            FavoriteFolder(3, "三", 0, "", attr = 22),
        )
        val holder = LibraryStateHolder(source)
        holder.loadFavorites()
        holder.loadFolder(1)
        assertEquals(listOf(1L, 2L), source.requestedFolders)
        assertTrue(holder.deleteFolder(1) is Outcome.Success)
        assertEquals(listOf(2L, 3L), holder.state.value.favorites.folders.map { it.id })
        assertEquals(0, holder.state.value.favorites.index)
        assertEquals("二", holder.state.value.favorites.folders[0].title)
        assertEquals(listOf(1L, 2L), source.requestedFolders)
    }

    @Test fun deletingLastFolderClearsContentAndShowsEmptyReadyState() = runBlocking {
        val source = Fake()
        source.folderList = listOf(FavoriteFolder(1, "唯一", 1, "", attr = 22))
        source.videos = listOf(video(1))
        val holder = LibraryStateHolder(source)
        holder.loadFavorites()
        assertTrue(holder.deleteFolder(1) is Outcome.Success)
        val favorites = holder.state.value.favorites
        assertTrue(favorites.folders.isEmpty())
        assertTrue(favorites.videos.isEmpty())
        assertTrue(favorites.ready)
        assertEquals("还没有收藏夹", holder.state.value.errors[0])
        assertEquals(listOf(1L), source.requestedFolders)
    }

    @Test fun emptyFolderListMarksReadyForManagementEntry() = runBlocking {
        val source = Fake()
        source.folderList = emptyList()
        val holder = LibraryStateHolder(source)
        holder.loadFavorites()
        assertTrue(holder.state.value.favorites.ready)
        assertTrue(holder.state.value.favorites.folders.isEmpty())
        assertEquals("还没有收藏夹", holder.state.value.errors[0])
        assertTrue(source.requestedFolders.isEmpty())
    }

    @Test fun defaultFolderCannotBeDeleted() = runBlocking {
        val source = Fake()
        source.folderList = listOf(FavoriteFolder(1, "默认收藏夹", 1, "", attr = 0))
        val holder = LibraryStateHolder(source)
        holder.loadFavorites()
        assertTrue(holder.deleteFolder(1) is Outcome.Failure)
        assertTrue(source.deletedFolders.isEmpty())
        assertEquals(listOf(1L), holder.state.value.favorites.folders.map { it.id })
        assertFalse(holder.state.value.favorites.folderMutating)
    }

    @Test fun failedFolderDeletionKeepsFoldersAndSelection() = runBlocking {
        val source = Fake()
        source.folderList = listOf(
            FavoriteFolder(1, "一", 0, "", attr = 22),
            FavoriteFolder(2, "二", 0, "", attr = 22),
        )
        source.deleteResult = { Outcome.Failure(AppError.Network("offline")) }
        val holder = LibraryStateHolder(source)
        holder.loadFavorites()
        assertTrue(holder.deleteFolder(1) is Outcome.Failure)
        assertEquals(listOf(1L, 2L), holder.state.value.favorites.folders.map { it.id })
        assertEquals(0, holder.state.value.favorites.index)
        assertEquals(listOf(1L), source.requestedFolders)
        assertFalse(holder.state.value.favorites.folderMutating)
    }

    @Test fun selectionContinuesPastFilteredOrDuplicateHistoryPages() = runBlocking {
        val source = Fake()
        source.history = HistoryPage(listOf(history(1)), 10, 20, "archive", true)
        val holder = LibraryStateHolder(source)
        holder.loadHistory()
        source.history = HistoryPage(emptyList(), 11, 21, "live", true)
        holder.loadMoreHistory(includeStats = false)
        assertTrue(holder.state.value.history.hasMore)
        source.history = HistoryPage(listOf(history(2)), 12, 22, "archive", false)
        holder.loadMoreHistory(includeStats = false)
        assertEquals(listOf("BV1", "BV2"), holder.state.value.history.entries.map { it.bvid })
    }

    @Test fun historyKeepsAllCursorFieldsAndStopsOnDuplicatePage() = runBlocking {
        val source = Fake(); source.history = HistoryPage(listOf(history(1)), 10, 20, "archive", true)
        val holder = LibraryStateHolder(source); holder.loadHistory(); holder.loadMoreHistory()
        assertEquals(Triple(10L, 20L, "archive"), source.requestedCursor)
        assertFalse(holder.state.value.history.hasMore)
        assertEquals(1, holder.state.value.history.entries.size)
    }

    @Test fun staleFolderResponseCannotReplaceNewSelection() = runBlocking {
        val source = Fake(); source.videos = listOf(video(1))
        val holder = LibraryStateHolder(source); holder.loadFavorites()
        val gate = CompletableDeferred<Unit>()
        source.loadingVideo = { if (it == 1L) gate.await() }
        val old = launch(start = CoroutineStart.UNDISPATCHED) { holder.loadFolder(0) }
        source.videos = listOf(video(2)); holder.loadFolder(1)
        source.videos = listOf(video(1)); gate.complete(Unit); old.join()
        assertEquals(1, holder.state.value.favorites.index)
        assertEquals(listOf("BV2"), holder.state.value.favorites.videos.map { it.bvid })
        assertFalse(holder.state.value.loading[0] == true)
    }

    @Test fun cancellationDoesNotLeavePaginationLocked() = runBlocking {
        val source = Fake(); source.videos = listOf(video(1))
        val holder = LibraryStateHolder(source); holder.loadFavorites()
        source.loadingVideo = { awaitCancellation() }
        val job = launch(start = CoroutineStart.UNDISPATCHED) { holder.loadMoreFolders() }
        job.cancelAndJoin()
        assertFalse(holder.state.value.favorites.loadingMore)
        assertTrue(holder.state.value.favorites.hasMore)
    }

    @Test fun loadFavoritesSelectsExplicitDefaultFolderAndSeedsPreview() = runBlocking {
        val source = Fake()
        source.folderList = listOf(
            FavoriteFolder(1, "自建", 2, "", attr = 22),
            FavoriteFolder(2, "默认", 3, "", attr = 0),
        )
        source.videos = listOf(video(1), video(2), video(3), video(4))
        val holder = LibraryStateHolder(source)
        holder.loadFavorites()
        val favorites = holder.state.value.favorites
        assertEquals(1, favorites.index)
        assertEquals(2L, favorites.folders[favorites.index].id)
        assertEquals(listOf(2L), source.requestedFolders)
        assertEquals(listOf("BV1", "BV2", "BV3"), favorites.folderPreviews[2L]?.map { it.bvid })
        assertNull(favorites.folderPreviews[1L])
    }

    @Test fun createFolderPassesNormalizedIntro() = runBlocking {
        val source = Fake()
        val holder = LibraryStateHolder(source)
        holder.loadFavorites()
        val result = holder.createFolder("新夹", isPublic = true, intro = "  这是简介  ")
        assertTrue(result is Outcome.Success)
        assertEquals("这是简介", source.createdIntro)
        assertEquals(0, source.createdPrivacy)
        assertEquals("这是简介", holder.state.value.favorites.folders.first { it.id == 9L }.intro)
        assertEquals("这是简介", (result as Outcome.Success).value.intro)
    }

    @Test fun editFolderUpdatesAndClearsIntroExplicitly() = runBlocking {
        val source = Fake()
        source.folderList = listOf(FavoriteFolder(1, "原夹", 2, "", intro = "旧简介", attr = 22))
        val holder = LibraryStateHolder(source)
        holder.loadFavorites()
        // 不传 intro（默认 null）沿用旧简介。
        assertTrue(holder.editFolder(1, "改一", isPublic = true) is Outcome.Success)
        assertEquals("旧简介", source.editCalls.last().intro)
        assertEquals("旧简介", holder.state.value.favorites.folders.single().intro)
        // 传入新简介时归一化后保存。
        assertTrue(holder.editFolder(1, "改二", isPublic = true, intro = "  新简介  ") is Outcome.Success)
        assertEquals("新简介", source.editCalls.last().intro)
        assertEquals("新简介", holder.state.value.favorites.folders.single().intro)
        // 明确传空串时要真正清空，不能回退旧值。
        assertTrue(holder.editFolder(1, "改三", isPublic = false, intro = "") is Outcome.Success)
        assertEquals("", source.editCalls.last().intro)
        assertEquals("", holder.state.value.favorites.folders.single().intro)
    }

    @Test fun loadFolderPreviewLazyLoadsTop3DeduplicatesAndSkipsEmpty() = runBlocking {
        val source = Fake()
        source.folderList = listOf(
            FavoriteFolder(1, "默认", 10, "", attr = 0),
            FavoriteFolder(2, "多图", 5, "", attr = 22),
            FavoriteFolder(3, "空夹", 0, "", attr = 22),
        )
        source.videos = listOf(video(1), video(2), video(3), video(4), video(5))
        val holder = LibraryStateHolder(source)
        holder.loadFavorites()
        assertEquals(listOf("BV1", "BV2", "BV3"), holder.state.value.favorites.folderPreviews[1L]?.map { it.bvid })
        source.requestedFolders.clear()
        holder.loadFolderPreview(2)
        assertEquals(listOf(2L), source.requestedFolders)
        assertEquals(listOf("BV1", "BV2", "BV3"), holder.state.value.favorites.folderPreviews[2L]?.map { it.bvid })
        holder.loadFolderPreview(2)
        assertEquals(listOf(2L), source.requestedFolders)
        holder.loadFolderPreview(3)
        assertEquals(listOf(2L), source.requestedFolders)
        assertNull(holder.state.value.favorites.folderPreviews[3L])
        assertTrue(holder.state.value.favorites.previewLoadingIds.isEmpty())
    }

    @Test fun loadFolderPreviewConcurrentCallsRequestOnce() = runBlocking {
        val source = Fake()
        source.folderList = listOf(
            FavoriteFolder(1, "默认", 1, "", attr = 0),
            FavoriteFolder(2, "目标", 2, "", attr = 22),
        )
        source.videos = listOf(video(1), video(2), video(3))
        val holder = LibraryStateHolder(source)
        holder.loadFavorites()
        source.requestedFolders.clear()
        val gate = CompletableDeferred<Unit>()
        var entered = 0
        source.loadingVideo = { if (it == 2L) { entered++; gate.await() } }
        val first = launch(start = CoroutineStart.UNDISPATCHED) { holder.loadFolderPreview(2) }
        val second = launch(start = CoroutineStart.UNDISPATCHED) { holder.loadFolderPreview(2) }
        assertTrue(2L in holder.state.value.favorites.previewLoadingIds)
        assertEquals(1, source.requestedFolders.count { it == 2L })
        gate.complete(Unit)
        first.join(); second.join()
        assertEquals(1, source.requestedFolders.count { it == 2L })
        assertEquals(1, entered)
        assertTrue(holder.state.value.favorites.previewLoadingIds.isEmpty())
        assertEquals(3, holder.state.value.favorites.folderPreviews[2L]?.size)
    }

    @Test fun loadFolderPreviewFailureMarksFailedAndAvoidsRepeatLoop() = runBlocking {
        val source = Fake()
        source.folderList = listOf(
            FavoriteFolder(1, "默认", 2, "", attr = 0),
            FavoriteFolder(2, "失败夹", 2, "", attr = 22),
        )
        source.videos = listOf(video(1), video(2))
        source.folderVideos = { id, _ ->
            if (id == 2L) Outcome.Failure(AppError.Network("offline")) else Outcome.Success(source.videos to true)
        }
        val holder = LibraryStateHolder(source)
        holder.loadFavorites()
        source.requestedFolders.clear()
        holder.loadFolderPreview(2)
        assertTrue(2L in holder.state.value.favorites.previewFailedIds)
        assertEquals(listOf(2L), source.requestedFolders)
        assertTrue(holder.state.value.favorites.previewLoadingIds.isEmpty())
        holder.loadFolderPreview(2)
        assertEquals(listOf(2L), source.requestedFolders)
        assertNull(holder.state.value.favorites.folderPreviews[2L])
    }

    @Test fun mutationsInvalidateOrUpdateFolderPreviews() = runBlocking {
        val source = Fake()
        source.folderList = listOf(
            FavoriteFolder(1, "默认", 5, "", attr = 0),
            FavoriteFolder(2, "目标", 3, "", attr = 22),
            FavoriteFolder(3, "待删", 2, "", attr = 22),
        )
        source.videos = (1L..5L).map { video(it) }
        source.batchSize = 20
        source.batchResult = { Outcome.Success(it.toSet()) }
        val holder = LibraryStateHolder(source)
        holder.loadFavorites()
        // 删除当前夹的视频后，预览同步为剩余视频的前 3 条。
        holder.deleteSelected(0, setOf("BV1"))
        assertEquals(listOf("BV2", "BV3", "BV4"), holder.state.value.favorites.folderPreviews[1L]?.map { it.bvid })
        // 目标夹已有预览缓存，移动后失效，下次曝光会重新拉取。
        holder.loadFolderPreview(2)
        assertEquals(3, holder.state.value.favorites.folderPreviews[2L]?.size)
        holder.transferSelected(moving = true, target = FavoriteFolder(2, "目标", 3, "", attr = 22), ids = setOf("BV2"))
        assertNull(holder.state.value.favorites.folderPreviews[2L])
        assertEquals(listOf("BV3", "BV4", "BV5"), holder.state.value.favorites.folderPreviews[1L]?.map { it.bvid })
        // 删除收藏夹时清掉缓存、加载标记与失败标记。
        holder.loadFolderPreview(3)
        assertNotNull(holder.state.value.favorites.folderPreviews[3L])
        assertTrue(holder.deleteFolder(3) is Outcome.Success)
        assertNull(holder.state.value.favorites.folderPreviews[3L])
        assertFalse(3L in holder.state.value.favorites.previewLoadingIds)
        assertFalse(3L in holder.state.value.favorites.previewFailedIds)
    }

    @Test fun loadFavoritesDoesNotClearLoadingWhileConcurrentLoadFolderIsInFlight() = runBlocking {
        val source = Fake()
        source.folderList = listOf(
            FavoriteFolder(1, "默认", 2, "", attr = 0),
            FavoriteFolder(2, "详情夹", 2, "", attr = 22),
        )
        val defaultGate = CompletableDeferred<Unit>()
        val detailGate = CompletableDeferred<Unit>()
        source.loadingVideo = { id ->
            if (id == 1L) defaultGate.await() else detailGate.await()
        }
        source.folderVideos = { id, _ ->
            Outcome.Success(listOf(video(if (id == 1L) 10 else 20)) to false)
        }
        val holder = LibraryStateHolder(source)
        val favJob = launch(start = CoroutineStart.UNDISPATCHED) { holder.loadFavorites() }
        // 等 folders 列表就绪并进入默认夹拉取后，并发触发重建恢复的详情夹拉取。
        val detailJob = launch(start = CoroutineStart.UNDISPATCHED) { holder.loadFolder(1) }
        assertTrue(holder.state.value.loading[0] == true)
        defaultGate.complete(Unit)
        favJob.join()
        // 默认夹完成不得把并发中详情夹的 loading[0] 清成 false。
        assertTrue(holder.state.value.loading[0] == true)
        assertEquals(1, holder.state.value.favorites.index)
        detailGate.complete(Unit)
        detailJob.join()
        assertFalse(holder.state.value.loading[0] == true)
        assertEquals(listOf("BV20"), holder.state.value.favorites.videos.map { it.bvid })
    }
}

package com.aritxonly.bdfun.feature.library.application

import com.aritxonly.bdfun.core.common.Outcome
import com.aritxonly.bdfun.core.domain.GeneralSettings
import com.aritxonly.bdfun.core.domain.LibraryRepository
import com.aritxonly.bdfun.core.domain.PlaybackQueueLaunchMode
import com.aritxonly.bdfun.core.domain.PlaybackQueueOrigin
import com.aritxonly.bdfun.core.model.library.CollectedFavoriteItem
import com.aritxonly.bdfun.core.model.library.CollectedFavoriteKind
import com.aritxonly.bdfun.core.model.library.CollectedFavoritePage
import com.aritxonly.bdfun.core.model.library.FavoriteFolder
import com.aritxonly.bdfun.core.model.library.HistoryItem
import com.aritxonly.bdfun.core.model.library.HistoryItemSource
import com.aritxonly.bdfun.core.model.library.HistoryPage
import com.aritxonly.bdfun.core.model.video.VideoItem
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableSharedFlow

internal fun sampleVideo(id: Long, title: String = "视频$id", owner: String = "UP$id"): VideoItem = VideoItem(
    bvid = "BV$id",
    aid = id,
    title = title,
    cover = "https://img/$id.jpg",
    ownerName = owner,
    ownerFace = "",
    ownerMid = id,
    play = 100L,
    danmaku = 10L,
    duration = 120,
    pubdate = 1000L,
)

internal fun sampleHistory(
    id: Long,
    bvid: String = "BV$id",
    business: String = "archive",
    uri: String = "",
): HistoryItem = HistoryItem(
    bvid = bvid,
    title = "历史$id",
    cover = "https://img/$id.jpg",
    author = "UP$id",
    viewedAt = 100L + id,
    progress = 30,
    duration = 120,
    source = HistoryItemSource(aid = id, cid = id * 10, business = business, uri = uri),
)

internal class FakeLibrarySettings : GeneralSettings {
    override var previewNoticeAcked: Boolean = false
    override var smartRefresh: Boolean = true
    override var notifAsked: Boolean = false
    override var recommendWeb: Boolean = false
    override var showViewerCount: Boolean = true
    override var showHotSearch: Boolean = true
    override var showSearchHistory: Boolean = true
    override var showSearchDiscovery: Boolean = true
    override var showSearchSuggestions: Boolean = true
    override var autoCheckUpdate: Boolean = false
    override var launchPortraitFeed: Boolean = false
    override var portraitModeDisabled: Boolean = false
    override var onboardingAcked: Boolean = true
    override var termsAckedVersion: String = "1"
    override var lastSeenVersion: String = "1"
    override val searchHistory: List<String> = emptyList()
    override fun addSearchHistory(keyword: String) = Unit
    override fun clearSearchHistory() = Unit
    override fun removeSearchHistory(keywords: Collection<String>) = Unit

    private val scoped = mutableMapOf<String, MutableList<String>>()
    val changes = MutableSharedFlow<Unit>(extraBufferCapacity = 8)

    override fun searchHistory(scope: String): List<String> = scoped[scope]?.toList().orEmpty()
    override fun addSearchHistory(scope: String, keyword: String) {
        val list = scoped.getOrPut(scope) { mutableListOf() }
        list.remove(keyword)
        list.add(0, keyword)
        changes.tryEmit(Unit)
    }

    override fun clearSearchHistory(scope: String) {
        scoped.remove(scope)
        changes.tryEmit(Unit)
    }
}

internal class FakePlaybackQueuePort : LibraryPlaybackQueuePort {
    data class SetCall(
        val items: List<VideoItem>,
        val currentBvid: String,
        val title: String,
        val autoContinue: Boolean,
        val sourceLabel: String,
        val origin: PlaybackQueueOrigin,
        val launchMode: PlaybackQueueLaunchMode,
    )

    var currentGeneration: Long = 1L
    val setCalls = mutableListOf<SetCall>()
    val replacedBatches = mutableListOf<Pair<Long, List<VideoItem>>>()
    val loadingMoreStates = mutableListOf<Pair<Long, Boolean>>()
    val localCollections = mutableListOf<Triple<String, List<VideoItem>, String>>()
    var clearedLocalCount = 0

    override fun generation(): Long = currentGeneration

    override fun set(
        items: List<VideoItem>,
        currentBvid: String,
        title: String,
        autoContinue: Boolean,
        sourceLabel: String,
        origin: PlaybackQueueOrigin,
        launchMode: PlaybackQueueLaunchMode,
    ) {
        currentGeneration++
        setCalls += SetCall(items, currentBvid, title, autoContinue, sourceLabel, origin, launchMode)
    }

    override fun replaceItems(generation: Long, items: List<VideoItem>): Boolean {
        if (generation != currentGeneration) return false
        replacedBatches += generation to items
        return true
    }

    override fun setLoadingMore(generation: Long, loading: Boolean) {
        loadingMoreStates += generation to loading
    }

    override fun setLocalCollection(bvid: String, items: List<VideoItem>, title: String) {
        localCollections += Triple(bvid, items, title)
    }

    override fun clearLocalCollection() {
        clearedLocalCount++
    }
}

internal class FakeSessionLibraryRepo : LibraryRepository {
    val defaultFolder = FavoriteFolder(id = 1L, title = "默认收藏夹", count = 2, cover = "", attr = 0)
    val customFolder = FavoriteFolder(id = 2L, title = "自建收藏夹", count = 1, cover = "", attr = 2)
    val season = CollectedFavoriteItem(101L, 1L, "订阅合集", "", "", 1, 21, CollectedFavoriteKind.UgcSeason, "UP")

    var folderList = listOf(defaultFolder, customFolder)
    var foldersCalls = 0
    var folderVideos: (Long, Int) -> Outcome<Pair<List<VideoItem>, Boolean>> = { fid, _ ->
        val list = if (fid == 1L) listOf(sampleVideo(1), sampleVideo(2)) else listOf(sampleVideo(3))
        Outcome.Success(list to false)
    }
    var historyPage = HistoryPage(listOf(sampleHistory(10)), max = 0, viewAt = 0, business = "", hasMore = false)
    var watchLaterItems = listOf(sampleHistory(20))
    var collectedPage = CollectedFavoritePage(listOf(season), hasMore = false, total = 1)
    var seasonVideosResult: Outcome<Pair<List<VideoItem>, Boolean>> = Outcome.Success(listOf(sampleVideo(99)) to false)

    var createGate: CompletableDeferred<Unit>? = null
    var createEntered: CompletableDeferred<Unit>? = null
    var deleteGate: CompletableDeferred<Unit>? = null
    var deleteEntered: CompletableDeferred<Unit>? = null
    var nextFolderId = 50L
    val deletedFolderIds = mutableListOf<Long>()
    val removedFavorites = mutableListOf<Pair<Long, Long>>()
    val addedFavorites = mutableListOf<Pair<Long, Long>>()
    var removeResult: (Long, Long) -> Outcome<Boolean> = { _, _ -> Outcome.Success(true) }
    var deleteFolderOutcome: (Long) -> Outcome<Unit> = { id ->
        folderList = folderList.filterNot { it.id == id }
        Outcome.Success(Unit)
    }

    override suspend fun folders(): Outcome<List<FavoriteFolder>> {
        foldersCalls++
        return Outcome.Success(folderList)
    }

    override suspend fun createFolder(title: String, privacy: Int, intro: String): Outcome<FavoriteFolder> {
        createEntered?.complete(Unit)
        createGate?.await()
        val created = FavoriteFolder(nextFolderId++, title, 0, "", intro, if (privacy == 0) 2 else 3)
        folderList = folderList + created
        return Outcome.Success(created)
    }

    override suspend fun deleteFolder(folderId: Long): Outcome<Unit> {
        deleteEntered?.complete(Unit)
        deleteGate?.await()
        deletedFolderIds += folderId
        return deleteFolderOutcome(folderId)
    }

    override suspend fun videos(folderId: Long, page: Int) = folderVideos(folderId, page)
    override suspend fun history(max: Long, viewAt: Long, business: String) = Outcome.Success(historyPage)
    override suspend fun enrich(items: List<HistoryItem>) = Outcome.Success(items)
    override suspend fun watchLater() = Outcome.Success(watchLaterItems)
    override suspend fun collectedFolders(page: Int) = Outcome.Success(collectedPage)
    override suspend fun seasonVideos(seasonId: Long, page: Int) = seasonVideosResult

    override suspend fun removeFavorite(aid: Long, folderId: Long): Outcome<Boolean> {
        removedFavorites += aid to folderId
        return removeResult(aid, folderId)
    }

    override suspend fun addFavorite(aid: Long, folderId: Long): Outcome<Boolean> {
        addedFavorites += aid to folderId
        return Outcome.Success(true)
    }

    override suspend fun deleteHistory(aid: Long) = Outcome.Success(true)
    override suspend fun deleteWatchLater(aid: Long) = Outcome.Success(true)
}

internal fun createTestLibrarySession(
    scope: CoroutineScope,
    repo: FakeSessionLibraryRepo = FakeSessionLibraryRepo(),
    queue: FakePlaybackQueuePort = FakePlaybackQueuePort(),
    settings: FakeLibrarySettings = FakeLibrarySettings(),
    ownerActive: () -> Boolean = { true },
    initialMode: Int = 0,
): Triple<LibrarySession, FakeSessionLibraryRepo, FakePlaybackQueuePort> {
    val data = LibraryStateHolder(repo, currentOwner = ownerActive, deleteWait = {})
    val interaction = LibraryInteractionStateHolder(settings, settings.changes, scope, "library_test")
    val collected = LibraryCollectedStateHolder(repo, ownerActive)
    val session = LibrarySession(
        deps = LibrarySessionDependencies(
            data = data,
            interaction = interaction,
            collected = collected,
            playbackQueue = queue,
            autoContinue = { true },
        ),
        parentScope = scope,
        initialMode = initialMode,
    )
    return Triple(session, repo, queue)
}

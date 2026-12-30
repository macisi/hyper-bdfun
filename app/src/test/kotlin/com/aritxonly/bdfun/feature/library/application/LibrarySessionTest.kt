package com.aritxonly.bdfun.feature.library.application

import com.aritxonly.bdfun.core.common.Outcome
import com.aritxonly.bdfun.core.domain.PlaybackQueueLaunchMode
import com.aritxonly.bdfun.core.domain.PlaybackQueueOrigin
import com.aritxonly.bdfun.core.model.library.HistoryPage
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LibrarySessionTest {
    private suspend fun drain() {
        repeat(12) { yield() }
    }

    @Test
    fun folderBusyGuardBlocksDismissOnBack() = runBlocking {
        val repo = FakeSessionLibraryRepo()
        val (session, _, _) = createTestLibrarySession(this, repo = repo)
        session.start(loggedIn = true, fixedMode = 0)
        drain()

        session.selectFavoriteTab(FavoriteViewTab.Folders)
        session.openFolderDetail(repo.customFolder)
        drain()
        session.openEditFolder(repo.customFolder)
        session.requestDeleteFolder(repo.customFolder.id)
        drain()

        // 1. 顶栏菜单优先级最高
        assertEquals(LibraryBackOutcome.Consumed, session.onBack(topMenuOpen = true))
        drain()
        assertEquals(2L, session.state.value.favoritesView.confirmDeleteFolderId)

        // 2. 删除进行中时拒绝通过返回关闭删夹确认或编辑窗
        val entered = CompletableDeferred<Unit>()
        val gate = CompletableDeferred<Unit>()
        repo.deleteEntered = entered
        repo.deleteGate = gate
        session.confirmDeleteFolder()
        entered.await()
        drain()
        assertTrue(session.state.value.folderBusy)
        assertEquals(LibraryBackOutcome.Consumed, session.onBack(topMenuOpen = false))
        drain()
        assertEquals(2L, session.state.value.favoritesView.confirmDeleteFolderId)
        gate.complete(Unit)
        drain()
        session.close()
    }

    @Test
    fun onBackFollowsPriorityOrder() = runBlocking {
        val repo = FakeSessionLibraryRepo()
        val (session, _, _) = createTestLibrarySession(this, repo = repo)
        session.start(loggedIn = true, fixedMode = 0)
        drain()

        session.openFolderDetail(repo.customFolder)
        session.openEditFolder(repo.customFolder)
        session.requestDeleteFolder(repo.customFolder.id)
        session.toggleBatch()
        session.toggleSelected("BV3")
        session.batchAction("move")
        session.toggleSearch()
        session.changeSearchDraft("待清草稿")
        drain()

        assertEquals(LibraryBackOutcome.Consumed, session.onBack(topMenuOpen = false))
        drain()
        assertNull(session.state.value.favoritesView.confirmDeleteFolderId)
        assertEquals(LibraryBackOutcome.Consumed, session.onBack(topMenuOpen = false))
        drain()
        assertNull(session.state.value.favoritesView.editorTarget)
        assertEquals(LibraryBackOutcome.Consumed, session.onBack(topMenuOpen = false))
        drain()
        assertNull(session.state.value.interaction.transferMode)
        assertEquals(LibraryBackOutcome.Consumed, session.onBack(topMenuOpen = false))
        drain()
        assertFalse(session.state.value.interaction.searching)
        assertFalse(session.state.value.interaction.batchMode)
        assertEquals("", session.state.value.search.draft)
        assertEquals(LibraryBackOutcome.Consumed, session.onBack(topMenuOpen = false))
        drain()
        assertNull(session.state.value.favoritesView.detailFolderId)
        assertEquals(LibraryBackOutcome.ExitPage, session.onBack(topMenuOpen = false))

        // 订阅合集详情优先级高于退页
        session.selectFavoriteTab(FavoriteViewTab.Subscriptions)
        session.openCollectedDetail(repo.season)
        drain()
        assertNotNull(session.state.value.collected.detail.activeItem)
        assertEquals(LibraryBackOutcome.Consumed, session.onBack(topMenuOpen = false))
        drain()
        assertNull(session.state.value.collected.detail.activeItem)
        assertEquals(LibraryBackOutcome.ExitPage, session.onBack(topMenuOpen = false))
        session.close()
    }

    @Test
    fun topBarProjectionTracksTabsDetailAndModes() = runBlocking {
        val repo = FakeSessionLibraryRepo()
        val (session, _, _) = createTestLibrarySession(this, repo = repo)
        session.start(loggedIn = true, fixedMode = null)
        drain()

        assertEquals(LibraryTopBarMode.Standard, session.state.value.topBar.mode)
        assertNull(session.state.value.topBar.titleOverride)

        session.selectFavoriteTab(FavoriteViewTab.Folders)
        drain()
        assertEquals(LibraryTopBarMode.FoldersOverview, session.state.value.topBar.mode)

        session.openFolderDetail(repo.defaultFolder)
        drain()
        assertEquals(LibraryTopBarMode.FolderDetail, session.state.value.topBar.mode)
        assertEquals("默认收藏夹", session.state.value.topBar.titleOverride)
        assertFalse(session.state.value.topBar.detailCanDelete)

        session.openFolderDetail(repo.customFolder)
        drain()
        assertEquals(LibraryTopBarMode.FolderDetail, session.state.value.topBar.mode)
        assertEquals("自建收藏夹", session.state.value.topBar.titleOverride)
        assertTrue(session.state.value.topBar.detailCanDelete)

        session.onPageChanged(1)
        drain()
        assertEquals(LibraryTopBarMode.Standard, session.state.value.topBar.mode)
        assertNull(session.state.value.topBar.titleOverride)
        session.close()
    }

    @Test
    fun deleteFolderGuardsDefaultAndCleansDetailEditorConfirmAndSync() = runBlocking {
        val repo = FakeSessionLibraryRepo()
        val (session, _, _) = createTestLibrarySession(this, repo = repo)
        val effects = mutableListOf<LibrarySessionEffect>()
        val collector = launch(Dispatchers.Unconfined) { session.effects.collect { effects += it } }
        session.start(loggedIn = true, fixedMode = 0)
        drain()

        session.requestDeleteFolder(repo.defaultFolder.id)
        assertNull(session.state.value.favoritesView.confirmDeleteFolderId)

        session.openFolderDetail(repo.customFolder)
        session.openEditFolder(repo.customFolder)
        session.requestDeleteFolder(repo.customFolder.id)
        drain()

        session.confirmDeleteFolder()
        drain()
        assertEquals(listOf(2L), repo.deletedFolderIds)
        assertNull(session.state.value.favoritesView.detailFolderId)
        assertNull(session.state.value.favoritesView.editorTarget)
        assertNull(session.state.value.favoritesView.confirmDeleteFolderId)
        assertTrue(effects.any { it is LibrarySessionEffect.ShowToast && it.message == "已删除收藏夹" })

        // syncWithFolders 清理外部移除的收藏夹残留状态
        repo.folderList = listOf(repo.defaultFolder, repo.customFolder)
        session.dataHolder.refreshFolderCounts()
        drain()
        session.openFolderDetail(repo.customFolder)
        session.openEditFolder(repo.customFolder)
        session.requestDeleteFolder(repo.customFolder.id)
        repo.folderList = listOf(repo.defaultFolder)
        session.dataHolder.refreshFolderCounts()
        drain()
        assertNull(session.state.value.favoritesView.detailFolderId)
        assertNull(session.state.value.favoritesView.editorTarget)
        assertNull(session.state.value.favoritesView.confirmDeleteFolderId)

        collector.cancel()
        session.close()
    }

    @Test
    fun batchDeletePartialFailureRestoresFailedSelectionAndRefreshesCounts() = runBlocking {
        val repo = FakeSessionLibraryRepo()
        repo.removeResult = { aid, _ -> Outcome.Success(aid == 1L) }
        val (session, _, _) = createTestLibrarySession(this, repo = repo)
        val effects = mutableListOf<LibrarySessionEffect>()
        val collector = launch(Dispatchers.Unconfined) { session.effects.collect { effects += it } }
        session.start(loggedIn = true, fixedMode = 0)
        drain()
        val initialFolderCalls = repo.foldersCalls

        session.toggleBatch()
        session.toggleSelected("BV1")
        session.toggleSelected("BV2")
        session.batchAction("delete")
        drain()

        assertTrue(session.state.value.interaction.batchMode)
        assertEquals(setOf("BV2"), session.state.value.interaction.selected)
        assertTrue(repo.foldersCalls > initialFolderCalls)
        assertTrue(effects.any { it is LibrarySessionEffect.ShowToast && it.message == "部分删除失败，请重试" })

        collector.cancel()
        session.close()
    }

    @Test
    fun transferCopiesFromCollectedDetailAndAutoTransfersAfterFolderCreation() = runBlocking {
        val repo = FakeSessionLibraryRepo()
        val (session, _, _) = createTestLibrarySession(this, repo = repo)
        session.start(loggedIn = true, fixedMode = 0)
        drain()

        session.selectFavoriteTab(FavoriteViewTab.Subscriptions)
        session.openCollectedDetail(repo.season)
        drain()
        session.sheetAction("copy", sampleVideo(99))
        session.transfer(kind = 2, target = repo.customFolder)
        drain()
        assertEquals(listOf(99L to 2L), repo.addedFavorites)
        assertTrue(repo.removedFavorites.isEmpty())

        // 普通移动并在传输面板新建收藏夹：若面板未关闭则顺手移入新夹
        session.closeCollectedDetail()
        session.selectFavoriteTab(FavoriteViewTab.Videos)
        drain()
        session.sheetAction("move", sampleVideo(1))
        val entered1 = CompletableDeferred<Unit>()
        val gate1 = CompletableDeferred<Unit>()
        repo.createEntered = entered1
        repo.createGate = gate1
        session.createFolder("新目标夹", isPublic = true, transferAfterKind = 1)
        entered1.await()
        drain()
        assertEquals(1, session.state.value.interaction.transferMode)
        gate1.complete(Unit)
        drain()
        assertTrue((1L to 50L) in repo.addedFavorites)
        assertTrue((1L to 1L) in repo.removedFavorites)

        // 若创建过程中用户已关闭传输面板，只创建不触发移动
        val entered2 = CompletableDeferred<Unit>()
        val gate2 = CompletableDeferred<Unit>()
        repo.createEntered = entered2
        repo.createGate = gate2
        session.sheetAction("move", sampleVideo(2))
        session.createFolder("不自动转入", isPublic = true, transferAfterKind = 1)
        entered2.await()
        session.dismissTransfer()
        gate2.complete(Unit)
        drain()
        assertFalse((2L to 51L) in repo.addedFavorites)
        session.close()
    }

    @Test
    fun queueLaunchAndNonVideoHistoryRoutingAndPlaylistGuardsWork() = runBlocking {
        val repo = FakeSessionLibraryRepo()
        var folder2Loads = 0
        repo.folderVideos = { fid, page ->
            when {
                fid == 1L && page == 1 -> Outcome.Success(listOf(sampleVideo(1)) to true)
                fid == 1L && page == 2 -> Outcome.Success(listOf(sampleVideo(11)) to false)
                fid == 2L -> { folder2Loads++; Outcome.Success(listOf(sampleVideo(3)) to true) }
                else -> Outcome.Success(emptyList<com.aritxonly.bdfun.core.model.video.VideoItem>() to false)
            }
        }
        repo.historyPage = HistoryPage(
            items = listOf(
                sampleHistory(10, bvid = "BV10", business = "archive"),
                sampleHistory(201, bvid = "live201", business = "live"),
                sampleHistory(301, bvid = "art301", business = "article", uri = "https://www.bilibili.com/read/cv301"),
                sampleHistory(401, bvid = "bad401", business = "opus"),
            ).mapIndexed { idx, item ->
                if (idx == 3) item.copy(source = item.source.copy(aid = 0L, uri = "")) else item
            },
            max = 0, viewAt = 0, business = "", hasMore = false,
        )
        val queue = FakePlaybackQueuePort()
        val (session, _, _) = createTestLibrarySession(this, repo = repo, queue = queue)
        val effects = mutableListOf<LibrarySessionEffect>()
        val collector = launch(Dispatchers.Unconfined) { session.effects.collect { effects += it } }
        session.start(loggedIn = true, fixedMode = null)
        drain()

        // 1. 当前加载在夹1时，总览点夹2预览不会走夹1的后台补全
        session.openPreviewVideo(repo.customFolder, listOf(sampleVideo(3)), sampleVideo(3))
        drain()
        assertEquals(0, queue.replacedBatches.size)
        assertEquals(0, folder2Loads)

        // 2. 夹1匹配时 completeFavoritePlaylist 补全队列并写本地合集
        session.prepareCollection(0, listOf(sampleVideo(1)), "BV1", "默认收藏夹")
        drain()
        assertEquals(1, queue.replacedBatches.size)
        assertEquals(listOf("BV1", "BV11"), queue.replacedBatches.single().second.map { it.bvid })

        // 3. 搜索打开非视频历史 vs 普通视频历史
        session.onPageChanged(1)
        session.openSearchVideo(sampleHistory(201, bvid = "live201", business = "live").toVideoItem())
        session.openSearchVideo(sampleHistory(301, bvid = "art301", business = "article", uri = "https://www.bilibili.com/read/cv301").toVideoItem())
        session.openSearchVideo(sampleHistory(401, bvid = "bad401", business = "opus").toVideoItem())
        session.openSearchVideo(sampleHistory(10, bvid = "BV10", business = "archive").toVideoItem())
        assertTrue(effects.any { it == LibrarySessionEffect.OpenLiveRoom(201L) })
        assertTrue(effects.any { it == LibrarySessionEffect.OpenExternalWeb("https://www.bilibili.com/read/cv301") })
        assertTrue(effects.any { it == LibrarySessionEffect.ShowToast("暂不支持打开该类型记录") })
        assertEquals(PlaybackQueueOrigin.History, queue.setCalls.last().origin)
        assertEquals(PlaybackQueueLaunchMode.HistorySingleItem, queue.setCalls.last().launchMode)

        collector.cancel()
        session.close()
    }

    @Test
    fun snapshotEffectsDeduplicateWatchLaterAndHistory() = runBlocking {
        val repo = FakeSessionLibraryRepo()
        val (session, _, _) = createTestLibrarySession(this, repo = repo)
        val effects = mutableListOf<LibrarySessionEffect>()
        val collector = launch(Dispatchers.Unconfined) { session.effects.collect { effects += it } }

        session.start(loggedIn = true, fixedMode = null)
        drain()
        assertEquals(1, effects.count { it is LibrarySessionEffect.WatchLaterLoaded })
        assertEquals(1, effects.count { it is LibrarySessionEffect.HistoryLoaded })

        // 再次加载相同列表时不重复发送快照同步事件
        session.dataHolder.loadWatchLater()
        session.dataHolder.loadHistory()
        drain()
        assertEquals(1, effects.count { it is LibrarySessionEffect.WatchLaterLoaded })
        assertEquals(1, effects.count { it is LibrarySessionEffect.HistoryLoaded })

        collector.cancel()
        session.close()
    }

    @Test
    fun closeAndOwnerInvalidationPreventFurtherLoadsAndMutations() = runBlocking {
        var active = true
        val repo = FakeSessionLibraryRepo()
        val (session, _, _) = createTestLibrarySession(this, repo = repo, ownerActive = { active })
        assertTrue(session.isActive)

        active = false
        assertFalse(session.isActive)
        val callsBefore = repo.foldersCalls
        session.start(loggedIn = true, fixedMode = null)
        session.dataHolder.loadFavorites()
        drain()
        assertEquals(callsBefore, repo.foldersCalls)

        active = true
        session.close()
        assertFalse(session.isActive)
        session.createFolder("已关闭后", isPublic = true)
        drain()
        assertEquals(2, repo.folderList.size)
    }
}

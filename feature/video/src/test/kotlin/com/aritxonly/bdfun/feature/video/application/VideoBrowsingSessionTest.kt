package com.aritxonly.bdfun.feature.video.application

import com.aritxonly.bdfun.core.model.video.VideoItem
import com.aritxonly.bdfun.core.testing.FakeClock
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VideoBrowsingSessionTest {
    @Test
    fun selectingEarlierVisitMovesItsExistingEntryToTheTop() {
        val clock = FakeClock(0L)
        val browsing = VideoBrowsingSession {
            clock.advanceBy(1L)
            clock()
        }
        browsing.start(video("A"))
        browsing.open(video("B"))
        browsing.open(video("C"))

        browsing.open(browsing.state.value.visits[1].video)

        assertEquals(listOf("A", "C", "B"), browsing.state.value.visits.map { it.key })
        assertEquals(4L, browsing.state.value.current?.visitedAtMs)
        assertTrue(browsing.goBack())
        assertEquals("C", browsing.currentKey)
        assertTrue(browsing.goBack())
        assertEquals("A", browsing.currentKey)
        assertFalse(browsing.goBack())
        assertEquals(3, browsing.state.value.visits.size)
    }

    @Test
    fun poppedVideoCanBeOpenedAgainAndSelectingCurrentVideoDoesNotDuplicateIt() {
        val browsing = VideoBrowsingSession(FakeClock(0L))
        browsing.start(video("A"))
        browsing.open(video("B"))
        browsing.goBack()
        browsing.open(video("B"))
        browsing.open(video("B"))
        assertEquals(listOf("A", "B"), browsing.state.value.backStack.map { it.key })
        assertEquals(listOf("A", "B"), browsing.state.value.visits.map { it.key })
        browsing.clear()
        browsing.start(video("B"))
        assertEquals(listOf("B"), browsing.state.value.visits.map { it.key })
        assertFalse(browsing.goBack())
    }

    @Test
    fun removingAnOlderVisitAlsoRemovesItFromBackNavigation() {
        val browsing = VideoBrowsingSession(FakeClock(0L))
        browsing.start(video("A"))
        browsing.open(video("B"))
        browsing.open(video("C"))
        assertFalse(browsing.removeVisit("C"))
        assertTrue(browsing.removeVisit("B"))
        assertEquals(listOf("A", "C"), browsing.state.value.visits.map { it.key })
        assertTrue(browsing.goBack())
        assertEquals("A", browsing.currentKey)
    }

    @Test
    fun returnAnchorOnlyBelongsToTheActualPreviousVideo() {
        val browsing = VideoBrowsingSession(FakeClock(0L))
        browsing.start(video("A"))
        val viewport = VideoViewportMetrics(rotation = 0, width = 400, height = 800)
        val anchor = VideoReturnAnchor("A", viewport, firstItem = 3, itemOffset = 12)
        browsing.restore(requireNotNull(browsing.snapshotAfterOpen(video("B"), returnAnchor = anchor)))
        assertEquals(anchor, browsing.snapshotAfterBack()?.restoredAnchor)
        val nextAnchor = anchor.copy(sourceKey = "B")
        browsing.restore(requireNotNull(browsing.snapshotAfterOpen(video("C"), returnAnchor = nextAnchor)))
        assertEquals(nextAnchor, browsing.snapshotAfterBack()?.restoredAnchor)
        assertTrue(browsing.removeVisit("B"))
        val returned = requireNotNull(browsing.snapshotAfterBack())
        assertEquals("A", returned.current?.key)
        assertNull(returned.restoredAnchor)
    }

    @Test
    fun recommendationReturnKeepsAnchorOnlyForAnimatedEntry() {
        val browsing = VideoBrowsingSession(FakeClock(0L))
        browsing.start(video("A"))
        val anchor = VideoReturnAnchor("A", VideoViewportMetrics(0, 400, 800), firstItem = 0, itemOffset = 0)
        browsing.restore(requireNotNull(browsing.snapshotAfterOpen(video("B"), true, anchor)))
        assertTrue(requireNotNull(browsing.state.value.current).forceAutoPlay)
        assertEquals(anchor, browsing.snapshotAfterBack()?.restoredAnchor)
        browsing.open(video("C"), true)
        assertNull(browsing.snapshotAfterBack()?.restoredAnchor)
    }

    @Test
    fun portraitPagingKeepsOneBackEntryAndAutoplays() {
        val browsing = VideoBrowsingSession(FakeClock(0L))
        browsing.start(video("A"), rootSeasonId = 43161L)
        browsing.open(video("B"))
        repeat(120) { browsing.replacePortrait(video("story$it")) }
        assertEquals(2, browsing.state.value.backStack.size)
        assertTrue(browsing.state.value.current!!.forceAutoPlay)
        assertEquals("A", browsing.snapshotAfterBack()?.current?.video?.bvid)
        assertEquals(43161L, browsing.snapshotAfterBack()?.rootSeasonId)
    }

    @Test
    fun portraitPaginationSkipsDuplicatesAndAdvancesCursor() = kotlinx.coroutines.runBlocking {
        val feed = PortraitFeedStateHolder { cursor ->
            val result = if (cursor == 0L) listOf(video("A")) else listOf(video("B"), video("B"))
            com.aritxonly.bdfun.core.common.Outcome.Success(
                com.aritxonly.bdfun.core.domain.PortraitBatch(result, cursor + 1),
            )
        }
        feed.start(video("A"))
        assertTrue(feed.append())
        assertEquals(listOf("A", "B"), feed.items.value.map { it.bvid })
        assertFalse(feed.append())
    }

    @Test
    fun isReturningToPlayerTruthTableAndRecreationRegression() {
        val fromHome = VideoBrowsingSession(FakeClock(0L))
        fromHome.start(video("A"), rootOpenedFromPlayer = false)
        assertFalse(fromHome.isReturningToPlayer)
        fromHome.open(video("B"))
        assertTrue(fromHome.isReturningToPlayer)

        // 进程重建且交接包已被消费后，只保留 rootOpenedFromPlayer，避免误拦截后台交接与小窗。
        val recreatedFromHome = VideoBrowsingSession(FakeClock(0L))
        recreatedFromHome.start(video("B"), rootOpenedFromPlayer = false)
        assertFalse(recreatedFromHome.isReturningToPlayer)

        val recreatedFromPlayer = VideoBrowsingSession(FakeClock(0L))
        recreatedFromPlayer.start(video("B"), rootOpenedFromPlayer = true)
        assertTrue(recreatedFromPlayer.isReturningToPlayer)

        val deadParent = FakeRetainedVideoParent(alive = false, currentKey = "A")
        recreatedFromHome.restoreFromHandoff(VideoBrowsingState(backStack = listOf(visit("B"))), deadParent)
        assertFalse(recreatedFromHome.isReturningToPlayer)

        val liveParent = FakeRetainedVideoParent(alive = true, currentKey = "A")
        recreatedFromHome.restoreFromHandoff(VideoBrowsingState(backStack = listOf(visit("B"))), liveParent)
        assertTrue(recreatedFromHome.isReturningToPlayer)
    }

    @Test
    fun navigateBackArbitratesExitNativeReturnReplacementAndFallback() {
        val rootSession = VideoBrowsingSession(FakeClock(0L))
        val rootPort = FakeTransitionPort()
        rootSession.start(video("A"), rootOpenedFromPlayer = false, rootSeasonId = 43161L)
        rootSession.navigateBack(rootPort)
        assertEquals(listOf("exitRootPage"), rootPort.events)

        val viewport = VideoViewportMetrics(rotation = 0, width = 1080, height = 2400)
        val anchor = VideoReturnAnchor("A", viewport, firstItem = 1, itemOffset = 0)
        val snapshot = VideoBrowsingState(
            visits = listOf(visit("A"), visit("B", anchor)),
            backStack = listOf(visit("A"), visit("B", anchor)),
            rootSeasonId = 43161L,
        )
        val nativeParent = FakeRetainedVideoParent(alive = true, currentKey = "A")
        val nativeSession = VideoBrowsingSession(FakeClock(0L))
        nativeSession.restoreFromHandoff(snapshot, nativeParent)
        val nativePort = FakeTransitionPort(viewport = viewport)
        nativeSession.navigateBack(nativePort)
        assertEquals(1, nativeParent.restoreCalls)
        assertTrue(nativePort.events.isEmpty())

        // 视口旋转后锚点不再匹配，必须退回替换启动而不是缩回错位父页。
        val rotatedParent = FakeRetainedVideoParent(alive = true, currentKey = "A")
        val rotatedSession = VideoBrowsingSession(FakeClock(0L))
        rotatedSession.restoreFromHandoff(snapshot, rotatedParent)
        val rotatedPort = FakeTransitionPort(viewport = VideoViewportMetrics(1, 2400, 1080))
        rotatedSession.navigateBack(rotatedPort)
        assertEquals(0, rotatedParent.restoreCalls)
        assertEquals(listOf("launchReplacement"), rotatedPort.events)
        assertEquals(43161L, rotatedPort.lastReplacement?.rootSeasonId)

        // 替换启动失败时原地降级切换，并解除 returning 重入锁。
        val fallbackSession = VideoBrowsingSession(FakeClock(0L))
        fallbackSession.restoreFromHandoff(snapshot, null)
        val fallbackPort = FakeTransitionPort(replacementSucceeds = false)
        fallbackSession.navigateBack(fallbackPort)
        assertEquals(listOf("launchReplacement", "pauseInPlace"), fallbackPort.events)
        assertEquals("A", fallbackSession.currentKey)
    }

    @Test
    fun reentrancyLocksBlockDoubleOpenAndStackSelectUntilResumedOrFallback() {
        val browsing = VideoBrowsingSession(FakeClock(0L))
        browsing.start(video("A"))
        val port = FakeTransitionPort()
        browsing.openRelatedWithTransition(video("B"), anchor = null, fromPlaybackEnd = false, port = port)
        browsing.openRelatedWithTransition(video("C"), anchor = null, fromPlaybackEnd = false, port = port)
        var dismissed = 0
        browsing.selectFromStack(video("C"), port) { dismissed += 1 }
        assertEquals(1, port.openCalls)
        assertEquals(0, dismissed)

        // 回到父页会回调 onHostResumed，释放前向转场锁。
        browsing.onHostResumed()
        browsing.selectFromStack(video("C"), port) { dismissed += 1 }
        browsing.selectFromStack(video("D"), port) { dismissed += 1 }
        assertEquals(2, port.openCalls)

        // 降级回调必须立刻解锁并收起浏览栈弹层，防止页面卡死在不可点击态。
        browsing.onHostResumed()
        val fallbackPort = FakeTransitionPort(invokeFallback = true)
        browsing.selectFromStack(video("D"), fallbackPort) { dismissed += 1 }
        assertEquals(1, dismissed)
        assertEquals("D", browsing.currentKey)
        browsing.openRelatedWithTransition(video("E"), anchor = null, fromPlaybackEnd = false, port = fallbackPort)
        assertEquals("E", browsing.currentKey)
    }

    @Test
    fun removingRetainedParentVisitImmediatelyDiscardsParentInRootAndMidStack() {
        val rootBrowsing = VideoBrowsingSession(FakeClock(0L))
        val rootParent = FakeRetainedVideoParent(alive = true, currentKey = "A")
        rootBrowsing.restoreFromHandoff(
            VideoBrowsingState(
                visits = listOf(visit("A"), visit("B")),
                backStack = listOf(visit("A"), visit("B")),
                rootOpenedFromPlayer = false,
            ),
            rootParent,
        )
        assertTrue(rootBrowsing.isReturningToPlayer)
        assertTrue(rootBrowsing.removeVisit("A"))
        assertEquals(1, rootParent.discardCalls)
        assertFalse(rootBrowsing.hasRetainedParent)
        assertFalse(rootBrowsing.isReturningToPlayer)

        // 中间栈删除保留父页对应的 B 后，父页必须立刻释放，但栈内仍有 A 故仍为 Returning To Player。
        val midBrowsing = VideoBrowsingSession(FakeClock(0L))
        val midParent = FakeRetainedVideoParent(alive = true, currentKey = "B")
        midBrowsing.restoreFromHandoff(
            VideoBrowsingState(
                visits = listOf(visit("A"), visit("B"), visit("C")),
                backStack = listOf(visit("A"), visit("B"), visit("C")),
                rootOpenedFromPlayer = false,
            ),
            midParent,
        )
        assertTrue(midBrowsing.removeVisit("B"))
        assertEquals(1, midParent.discardCalls)
        assertFalse(midBrowsing.hasRetainedParent)
        assertTrue(midBrowsing.isReturningToPlayer)
    }

    @Test
    fun destroyOnlyDiscardsRetainedParentWhenFinishingAndPortraitSwipeInvalidatesMatch() {
        val viewport = VideoViewportMetrics(0, 1080, 2400)
        val parent = FakeRetainedVideoParent(alive = true, currentKey = "A")
        val browsing = VideoBrowsingSession(FakeClock(0L))
        val anchor = VideoReturnAnchor("A", viewport, firstItem = 0, itemOffset = 0)
        browsing.restoreFromHandoff(
            VideoBrowsingState(
                visits = listOf(visit("A"), visit("B", anchor)),
                backStack = listOf(visit("A"), visit("B", anchor)),
            ),
            parent,
        )
        browsing.onHostDestroyed(isFinishing = false)
        assertEquals(0, parent.discardCalls)

        // 竖屏滑动换片后当前 key 与 retainedChildKey 不再匹配，返回时改走替换启动。
        browsing.replacePortrait(video("P1"))
        val port = FakeTransitionPort(viewport = viewport)
        browsing.navigateBack(port)
        assertEquals(0, parent.restoreCalls)
        assertEquals(listOf("launchReplacement"), port.events)

        browsing.onHostDestroyed(isFinishing = true)
        assertEquals(1, parent.discardCalls)
    }

    private fun video(bvid: String) = VideoItem(bvid, 0, bvid, "", "", "", 0, 0, 0, 0, 0)
    private fun visit(bvid: String, anchor: VideoReturnAnchor? = null) = VideoVisit(video(bvid), 0L, false, anchor)

    private class FakeRetainedVideoParent(
        var alive: Boolean,
        override val currentKey: String?,
    ) : RetainedVideoParentPort {
        var restoreCalls = 0
        var discardCalls = 0
        override val isAlive: Boolean get() = alive
        override fun restoreAndReveal(snapshot: VideoBrowsingState): Boolean {
            restoreCalls += 1
            return true
        }
        override fun discardSilently() {
            discardCalls += 1
            alive = false
        }
    }

    private class FakeTransitionPort(
        override val canRunTransition: Boolean = true,
        private val viewport: VideoViewportMetrics = VideoViewportMetrics(0, 1080, 2400),
        private val replacementSucceeds: Boolean = true,
        private val invokeFallback: Boolean = false,
    ) : VideoBrowsingTransitionPort {
        val events = mutableListOf<String>()
        var openCalls = 0
        var lastReplacement: VideoBrowsingState? = null
        override fun currentViewport(): VideoViewportMetrics = viewport
        override fun openBrowsingChild(
            snapshot: VideoBrowsingState,
            useNativeReturn: Boolean,
            fromPlaybackEnd: Boolean,
            onFallback: () -> Unit,
        ) {
            openCalls += 1
            if (invokeFallback) onFallback()
        }
        override fun launchReplacement(snapshot: VideoBrowsingState): Boolean {
            events += "launchReplacement"
            lastReplacement = snapshot
            return replacementSucceeds
        }
        override fun pauseForInPlaceSwitch() { events += "pauseInPlace" }
        override fun pauseBeforeTransition() { events += "pauseTransition" }
        override fun exitRootPage() { events += "exitRootPage" }
    }
}

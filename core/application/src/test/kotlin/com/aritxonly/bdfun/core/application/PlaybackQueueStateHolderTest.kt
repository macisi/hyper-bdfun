package com.aritxonly.bdfun.core.application

import com.aritxonly.bdfun.core.model.video.VideoItem
import org.junit.Assert.*
import org.junit.Test

class PlaybackQueueStateHolderTest {
    @Test fun stalePaginationCompletionDoesNotUnlockNewQueue() {
        val queue = PlaybackQueueStateHolder()
        queue.set(listOf(video("a")), "a")
        val old = queue.generation()
        queue.setLoadingMore(old, true)
        queue.set(listOf(video("b")), "b")
        val current = queue.generation()
        queue.setLoadingMore(current, true)
        queue.setLoadingMore(old, false)
        assertTrue(queue.state.value.loadingMore)
        queue.setLoadingMore(current, false)
        assertFalse(queue.state.value.loadingMore)
    }
    private fun video(id: String) = VideoItem(id, 1, id, "", "", "", 0, 0, 0, 0, 0)
    @Test fun pagedUpdateKeepsCurrentSelectionAndRejectsStaleGeneration() {
        val queue = PlaybackQueueStateHolder()
        queue.set(listOf(video("a"), video("b")), "a")
        val generation = queue.generation()
        queue.select("b")
        assertTrue(queue.replaceItems(generation, listOf(video("a"), video("b"), video("c"))))
        assertEquals("c", queue.next()?.bvid)
        queue.set(listOf(video("x")), "x")
        assertFalse(queue.replaceItems(generation, listOf(video("a"))))
        assertEquals("x", queue.state.value.items.single().bvid)
    }
    @Test fun disabledQueueDoesNotAutoAdvanceAndSelectionTracksCurrentVideo() {
        val queue = PlaybackQueueStateHolder()
        queue.set(listOf(video("a"), video("b"), video("c")), "a", "", autoContinue = false)
        assertFalse(queue.hasNext())
        assertNull(queue.next())
        queue.set(listOf(video("a"), video("b"), video("c")), "a")
        queue.select("b")
        assertEquals("c", queue.next()?.bvid)
    }
    @Test fun queueKeepsOrderAndDoesNotWrapAtEnd() {
        val queue = PlaybackQueueStateHolder()
        queue.set(listOf(video("a"), video("b"), video("c")), "a")
        assertEquals("b", queue.next()?.bvid)
        assertEquals("c", queue.next()?.bvid)
        assertNull(queue.next())
    }
    @Test fun missingAnchorCannotStartQueueFromWrongItem() {
        val queue = PlaybackQueueStateHolder()
        queue.set(listOf(video("a")), "missing")
        assertFalse(queue.hasNext())
        assertNull(queue.next())
    }
    @Test fun publishedQueueIsIndependentOfMutableCallerList() {
        val queue = PlaybackQueueStateHolder()
        val items = mutableListOf(video("a"), video("b"))
        queue.set(items, "a"); items.clear()
        assertEquals("b", queue.next()?.bvid)
        queue.clear()
        assertFalse(queue.contains("a"))
        assertFalse(queue.hasNext())
    }

    @Test fun moveRemovePlayAtShuffleAndLoopWorkTogether() {
        val queue = PlaybackQueueStateHolder()
        queue.set(listOf(video("a"), video("b"), video("c")), "a")
        assertTrue(queue.moveItem(from = 2, to = 0)) // [c, a, b], currentIndex = 1 ("a")
        assertEquals(listOf("c", "a", "b"), queue.state.value.items.map { it.bvid })
        assertEquals(1, queue.state.value.index)

        assertEquals("a", queue.playAt(1)?.bvid)
        assertEquals("b", queue.peekNext(loopList = false)?.bvid)
        assertEquals(1, queue.state.value.index) // peekNext 不改变当前游标

        assertEquals("b", queue.next(loopList = true)?.bvid)
        assertEquals("c", queue.next(loopList = true)?.bvid) // 列表循环回绕至队首
        assertEquals("b", queue.previous(loopList = true)?.bvid)

        assertTrue(queue.removeAt(1)) // 删掉 "a"，当前 "b" 前移到下标 1
        assertEquals(listOf("c", "b"), queue.state.value.items.map { it.bvid })
        assertEquals(1, queue.state.value.index)

        assertTrue(queue.toggleShuffle())
        assertEquals(2, queue.state.value.shuffledOrder.size)
        assertEquals(1, queue.state.value.shuffledOrder.first())
    }

    @Test fun originLaunchModeGenerationAndCommitTargetWork() {
        val queue = PlaybackQueueStateHolder()
        queue.set(
            list = listOf(video("a"), video("b"), video("c")),
            bvid = "a",
            collectionTitle = "历史记录",
            autoContinue = false,
            sourceLabel = "历史记录",
            origin = com.aritxonly.bdfun.core.domain.PlaybackQueueOrigin.History,
            launchMode = com.aritxonly.bdfun.core.domain.PlaybackQueueLaunchMode.HistorySingleItem,
        )
        val gen1 = queue.generation()
        assertEquals(com.aritxonly.bdfun.core.domain.PlaybackQueueOrigin.History, queue.state.value.origin)
        assertEquals(com.aritxonly.bdfun.core.domain.PlaybackQueueLaunchMode.HistorySingleItem, queue.state.value.launchMode)
        assertEquals(gen1, queue.state.value.generation)

        assertNull(queue.commitTargetIndex("missing", 1))
        assertEquals(0, queue.state.value.index)
        assertEquals("c", queue.commitTargetIndex("c", 2)?.bvid)
        assertEquals(2, queue.state.value.index)

        assertEquals("b", queue.selectByTrackKey(com.aritxonly.bdfun.core.domain.ListenTrackKey("b"))?.bvid)
        assertEquals(1, queue.state.value.index)
    }

    @Test fun commitTargetDistinguishesBvidWithCidParts() {
        val queue = PlaybackQueueStateHolder()
        val p1 = video("same").copy(extras = com.aritxonly.bdfun.core.model.video.VideoItemExtras(cid = 101L))
        val p2 = video("same").copy(extras = com.aritxonly.bdfun.core.model.video.VideoItemExtras(cid = 202L))
        queue.set(listOf(p1, p2), "same")
        assertEquals(0, queue.state.value.index)

        assertNull(queue.commitTarget(com.aritxonly.bdfun.core.domain.ListenTrackKey("same", 999L), preferredIndex = 0))
        assertEquals(0, queue.state.value.index)

        val committed = queue.commitTarget(com.aritxonly.bdfun.core.domain.ListenTrackKey("same", 202L), preferredIndex = 0)
        assertEquals(202L, committed?.cid)
        assertEquals(1, queue.state.value.index)
    }
}

package com.aritxonly.bdfun.core.application

import com.aritxonly.bdfun.core.domain.ListenCollectionLoadStatus
import com.aritxonly.bdfun.core.domain.ListenCurrentMedia
import com.aritxonly.bdfun.core.domain.ListenEffectiveScope
import com.aritxonly.bdfun.core.domain.ListenListSelection
import com.aritxonly.bdfun.core.domain.ListenModeInput
import com.aritxonly.bdfun.core.domain.ListenTrackKey
import com.aritxonly.bdfun.core.domain.PlaybackQueueLaunchMode
import com.aritxonly.bdfun.core.domain.PlaybackQueueOrigin
import com.aritxonly.bdfun.core.model.video.VideoEpisode
import com.aritxonly.bdfun.core.model.video.VideoItem
import com.aritxonly.bdfun.core.model.video.VideoPage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaQueueProjectionTest {

    private fun item(bvid: String) = VideoItem(bvid, 1L, "t-$bvid", "", "UP", "", 1L, 0, 0, 90, 0)
    private val episodes = listOf(
        VideoEpisode(bvid = "BV1", aid = 1L, cid = 11L, title = "Ep1", cover = "", duration = 90),
        VideoEpisode(bvid = "BV2", aid = 2L, cid = 22L, title = "Ep2", cover = "", duration = 90),
    )
    private val pages = listOf(VideoPage(11L, 1, "Ep1", 90), VideoPage(22L, 2, "Ep2", 90))

    @Test fun listenHistoryWithCollectionProjectsNativeCollectionByDefault() {
        val queue = PlaybackQueueState(
            items = listOf(item("BV1"), item("BV_HIST")),
            index = 0,
            autoContinue = true,
            sourceLabel = "历史记录",
            origin = PlaybackQueueOrigin.History,
            launchMode = PlaybackQueueLaunchMode.HistorySingleItem,
            generation = 3L,
        )
        val media = ListenCurrentMedia(
            bvid = "BV1", cid = 11L, parts = listOf(pages[0]), episodes = episodes,
            collectionId = "ugc:77", collectionTitle = "专辑", collectionStatus = ListenCollectionLoadStatus.ConfirmedCollection,
        )
        val projected = buildEffectiveMediaQueue(
            mode = ListenModeInput(audioOnly = true, loopMode = 2, autoPlayNext = true),
            media = media, pages = pages, queueState = queue, explicit = ListenListSelection.Auto,
        )
        assertEquals(ListenEffectiveScope.NativeCollection, projected.scope)
        assertFalse(projected.isCrossVideoQueue)
        assertEquals(listOf(ListenTrackKey("BV1", 11L), ListenTrackKey("BV2", 22L)), projected.targetKeys)

        val switchedToQueue = buildEffectiveMediaQueue(
            mode = ListenModeInput(audioOnly = true, loopMode = 2, autoPlayNext = true),
            media = media, pages = pages, queueState = queue, explicit = ListenListSelection.SourceQueue(3L),
        )
        assertEquals(ListenEffectiveScope.SourceQueue, switchedToQueue.scope)
        assertTrue(switchedToQueue.isCrossVideoQueue)
        assertEquals(listOf(ListenTrackKey("BV1", 0L), ListenTrackKey("BV_HIST", 0L)), switchedToQueue.targetKeys)
    }

    @Test fun legacyFourArgProjectionKeepsMultiPartPrecedenceInNormalVideo() {
        val queue = PlaybackQueueState(items = listOf(item("BV1"), item("BV2")), index = 0, autoContinue = true)
        val projected = buildEffectiveMediaQueue(pages = pages, currentCid = 11L, queueState = queue, currentBvid = "BV1")
        assertEquals(ListenEffectiveScope.CurrentVideoOnly, projected.scope)
        assertFalse(projected.isCrossVideoQueue)
        assertEquals(2, projected.entries.size)
    }
}

package com.aritxonly.bdfun.ui

import androidx.compose.runtime.mutableStateOf
import com.aritxonly.bdfun.core.application.PlaybackQueueState
import com.aritxonly.bdfun.core.application.toListenQueueInput
import com.aritxonly.bdfun.core.domain.ListenCollectionLoadStatus
import com.aritxonly.bdfun.core.domain.ListenListSelection
import com.aritxonly.bdfun.core.domain.ListenPlayMode
import com.aritxonly.bdfun.core.domain.ListenTrackDecision
import com.aritxonly.bdfun.core.domain.PlaybackQueueLaunchMode
import com.aritxonly.bdfun.core.domain.PlaybackQueueOrigin
import com.aritxonly.bdfun.core.domain.resolveListenNaturalEnd
import com.aritxonly.bdfun.core.model.video.VideoEpisode
import com.aritxonly.bdfun.core.model.video.VideoItem
import com.aritxonly.bdfun.core.model.video.VideoPage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ListenPlayModeStateTest {

    private fun uiHolder(
        autoPlayNext: Boolean = true,
        loopMode: Int = 0,
        audioOnly: Boolean = true,
    ) = VideoPlayerUiStateHolder(
        initialSpeed = 1f,
        initialAutoPlayNext = autoPlayNext,
        initialLoopMode = loopMode,
        initialFullscreen = false,
        halfMoreOpen = mutableStateOf(false),
        initialAudioOnly = audioOnly,
    )

    private fun dummyInfo(bvid: String = "BV1", cid: Long = 10L): FullscreenPlayerInfo = FullscreenPlayerInfo(
        video = FullscreenVideoInfo("标题", "UP", "", "", 0L, "", seasonTitle = "经典合集"),
        interaction = FullscreenInteractionInfo(
            liked = false, likeCount = 0, replyCount = 0, favorited = false,
            favoriteCount = 0, shareCount = 0, folders = emptyList(), folderIds = emptySet(), loggedIn = false,
        ),
        media = FullscreenMediaInfo(
            qualityLabel = "自动",
            pages = listOf(VideoPage(10L, 1, "P1", 60), VideoPage(11L, 2, "P2", 60)),
            partCount = 2,
            collectionStartIndex = -1,
            currentCid = cid,
            subtitles = emptyList(),
            selectedSubtitle = null,
            subtitleCues = emptyList(),
            comments = FullscreenCommentIdentity(1L, bvid, 7L),
            collectionMeta = FullscreenCollectionMeta(
                parts = listOf(VideoPage(10L, 1, "P1", 60), VideoPage(11L, 2, "P2", 60)),
                episodes = listOf(
                    VideoEpisode(bvid = "BV1", aid = 1L, cid = 10L, title = "Ep1", cover = "", duration = 60),
                    VideoEpisode(bvid = "BV2", aid = 2L, cid = 20L, title = "Ep2", cover = "", duration = 60),
                ),
                collectionId = "ugc:1",
                collectionTitle = "经典合集",
                collectionStatus = ListenCollectionLoadStatus.ConfirmedCollection,
            ),
        ),
    )

    @Test
    fun cyclingListenPlayModeKeepsVideoAutoPlayNextUntouched() {
        val ui = uiHolder(autoPlayNext = true, loopMode = 0, audioOnly = true)
        assertEquals(ListenPlayMode.Sequential, ui.currentListenPlayMode())

        assertEquals(ListenPlayMode.SinglePlay, ui.cycleListenPlayMode())
        assertTrue(ui.fsAudioSingleTrackPlay.value)
        assertTrue(ui.fsAutoPlayNext.value)

        assertEquals(ListenPlayMode.SingleLoop, ui.cycleListenPlayMode())
        assertFalse(ui.fsAudioSingleTrackPlay.value)
        assertEquals(1, ui.fsLoopMode.intValue)
        assertTrue(ui.fsAutoPlayNext.value)

        assertEquals(ListenPlayMode.ListLoop, ui.cycleListenPlayMode())
        assertEquals(2, ui.fsLoopMode.intValue)
        assertTrue(ui.fsAutoPlayNext.value)

        assertEquals(ListenPlayMode.Sequential, ui.cycleListenPlayMode())
        assertEquals(0, ui.fsLoopMode.intValue)
        assertTrue(ui.fsAutoPlayNext.value)
    }

    @Test
    fun singleTrackPlayIsScopedToAudioOnlyMode() {
        val ui = uiHolder(autoPlayNext = true, loopMode = 0, audioOnly = true)
        assertEquals(ListenPlayMode.SinglePlay, ui.cycleListenPlayMode())

        val info = dummyInfo()
        val queue = PlaybackQueueState(
            items = listOf(VideoItem("BV1", 1, "t1", "", "UP", "", 1, 0, 0, 60, 0),
                VideoItem("BV2", 2, "t2", "", "UP", "", 1, 0, 0, 60, 0)),
            index = 0, autoContinue = true,
        )
        assertEquals(
            ListenTrackDecision.Stop,
            resolveListenNaturalEnd(ui.toListenModeInput(), info.toListenCurrentMedia("BV1"), queue.toListenQueueInput()),
        )

        ui.fsAudioOnly.value = false
        assertEquals(
            ListenTrackDecision.PlayPart(VideoPage(11L, 2, "P2", 60)),
            resolveListenNaturalEnd(ui.toListenModeInput(), info.toListenCurrentMedia("BV1"), queue.toListenQueueInput()),
        )
    }

    @Test
    fun audioAutoPlayOverrideDoesNotOverwriteDisabledVideoAutoPlayNext() {
        val ui = uiHolder(autoPlayNext = false, loopMode = 0, audioOnly = true)
        assertEquals(ListenPlayMode.SinglePlay, ui.currentListenPlayMode())
        assertEquals(ListenPlayMode.SingleLoop, ui.cycleListenPlayMode())
        assertEquals(ListenPlayMode.ListLoop, ui.cycleListenPlayMode())
        assertFalse(ui.fsAutoPlayNext.value)

        val info = dummyInfo(cid = 11L)
        val historyQueue = PlaybackQueueState(
            items = listOf(VideoItem("BV1", 1, "t1", "", "UP", "", 1, 0, 0, 60, 0),
                VideoItem("BV_H", 2, "t2", "", "UP", "", 1, 0, 0, 60, 0)),
            index = 0, autoContinue = false, sourceLabel = "历史记录",
            origin = PlaybackQueueOrigin.History, launchMode = PlaybackQueueLaunchMode.HistorySingleItem,
        )
        assertEquals(
            "经典合集",
            resolveAudioScopeLabel(ui.toListenModeInput(), info, "BV1", historyQueue, ListenListSelection.Auto),
        )

        ui.fsAudioOnly.value = false
        assertNull(resolveAudioScopeLabel(ui.toListenModeInput(), info, "BV1", historyQueue, ListenListSelection.Auto))
        assertEquals(
            ListenTrackDecision.Stop,
            resolveListenNaturalEnd(ui.toListenModeInput(), info.toListenCurrentMedia("BV1"), historyQueue.toListenQueueInput()),
        )
    }
}

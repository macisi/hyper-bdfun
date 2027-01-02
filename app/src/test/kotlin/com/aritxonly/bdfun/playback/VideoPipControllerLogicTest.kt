package com.aritxonly.bdfun.playback

import com.aritxonly.bdfun.core.domain.playbackIntentIsPlaying
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VideoPipControllerLogicTest {
    @Test fun intentPlayingAndToggleFollowPlayWhenReadyAndEnded() {
        // 缓冲中但 playWhenReady=true：图标显示暂停，点击执行暂停
        assertTrue(playbackIntentIsPlaying(ended = false, playWhenReady = true))
        assertEquals(VideoPipToggleAction.Pause, resolveVideoPipToggleAction(ended = false, playWhenReady = true))

        // 已暂停：图标显示播放，点击执行继续播放
        assertFalse(playbackIntentIsPlaying(ended = false, playWhenReady = false))
        assertEquals(VideoPipToggleAction.Play, resolveVideoPipToggleAction(ended = false, playWhenReady = false))

        // 已播完（即使 playWhenReady 仍为 true）：图标显示播放，点击从头重播
        assertFalse(playbackIntentIsPlaying(ended = true, playWhenReady = true))
        assertEquals(VideoPipToggleAction.ReplayFromStart, resolveVideoPipToggleAction(ended = true, playWhenReady = true))
        assertEquals(VideoPipToggleAction.ReplayFromStart, resolveVideoPipToggleAction(ended = true, playWhenReady = false))
    }

    @Test fun actionDispatchOnlyMatchesOwnActivityToken() {
        val pageA = VideoPipActionIds.forInstance("page-a")
        val pageB = VideoPipActionIds.forInstance("page-b")
        var rewinds = 0
        var toggles = 0
        var forwards = 0
        dispatchVideoPipAction(pageA, null, { rewinds++ }, { toggles++ }, { forwards++ })
        dispatchVideoPipAction(pageA, pageB.togglePlay, { rewinds++ }, { toggles++ }, { forwards++ })
        dispatchVideoPipAction(pageA, pageA.rewind, { rewinds++ }, { toggles++ }, { forwards++ })
        dispatchVideoPipAction(pageA, pageA.togglePlay, { rewinds++ }, { toggles++ }, { forwards++ })
        dispatchVideoPipAction(pageA, pageA.forward, { rewinds++ }, { toggles++ }, { forwards++ })
        assertEquals(1, rewinds)
        assertEquals(1, toggles)
        assertEquals(1, forwards)
    }
}

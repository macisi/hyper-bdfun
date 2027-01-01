package com.aritxonly.bdfun.core.domain

import org.junit.Assert.*
import org.junit.Test

class RefreshRatePolicyTest {
    @Test fun touchAndDisabledSettingLeaveRateToSystem() {
        assertEquals(0f, targetPlaybackRefreshRate(true, 1499, true, true))
        assertEquals(0f, targetPlaybackRefreshRate(false, 9999, false, false))
    }

    @Test fun idleVideoAndPausedFullscreenMatchNormalizedVideoRate() {
        assertEquals(60f, targetPlaybackRefreshRate(true, 1500, true, false))
        assertEquals(60f, targetPlaybackRefreshRate(true, 1500, false, true))
        assertEquals(24f, targetPlaybackRefreshRate(true, 1500, true, true, videoFrameRate = 23.976f))
        assertEquals(30f, targetPlaybackRefreshRate(true, 1500, true, false, videoFrameRate = 29.97f))
    }

    @Test fun idleStaticPageKeepsOriginalOneHzRequest() {
        assertEquals(1f, targetPlaybackRefreshRate(true, 1500, false, false))
    }

    @Test fun normalizesCommonCinemaBroadcastAndHighFrameRates() {
        assertEquals(24f, normalizeVideoFrameRateHz(23.976f))
        assertEquals(24f, normalizeVideoFrameRateHz(23.986f))
        assertEquals(24f, normalizeVideoFrameRateHz(24f))
        assertEquals(25f, normalizeVideoFrameRateHz(25f))
        assertEquals(30f, normalizeVideoFrameRateHz(29.97f))
        assertEquals(30f, normalizeVideoFrameRateHz(30f))
        assertEquals(48f, normalizeVideoFrameRateHz(47.952f))
        assertEquals(48f, normalizeVideoFrameRateHz(48f))
        assertEquals(50f, normalizeVideoFrameRateHz(50f))
        assertEquals(60f, normalizeVideoFrameRateHz(59.94f))
        assertEquals(60f, normalizeVideoFrameRateHz(60f))
        assertEquals(90f, normalizeVideoFrameRateHz(89.91f))
        assertEquals(90f, normalizeVideoFrameRateHz(90f))
        assertEquals(120f, normalizeVideoFrameRateHz(119.88f))
        assertEquals(120f, normalizeVideoFrameRateHz(120f))
        assertEquals(120f, normalizeVideoFrameRateHz(144f))
    }

    @Test fun lowAndUnknownFrameRatesNormalizeWithoutJudderOrCrash() {
        assertEquals(24f, normalizeVideoFrameRateHz(12f))
        assertEquals(30f, normalizeVideoFrameRateHz(15f))
        assertEquals(48f, normalizeVideoFrameRateHz(36f))
        assertEquals(DEFAULT_VIDEO_REFRESH_HZ, normalizeVideoFrameRateHz(-1f))
        assertEquals(DEFAULT_VIDEO_REFRESH_HZ, normalizeVideoFrameRateHz(0f))
        assertEquals(DEFAULT_VIDEO_REFRESH_HZ, normalizeVideoFrameRateHz(Float.NaN))
        assertEquals(DEFAULT_VIDEO_REFRESH_HZ, normalizeVideoFrameRateHz(Float.POSITIVE_INFINITY))
    }

    @Test fun parsesMetadataFrameRateStrings() {
        assertEquals(60f, parseVideoFrameRate("60"), 0.001f)
        assertEquals(23.986f, parseVideoFrameRate("23.986"), 0.001f)
        assertEquals(23.976f, parseVideoFrameRate("24000/1001"), 0.001f)
        assertEquals(0f, parseVideoFrameRate(""), 0f)
        assertEquals(0f, parseVideoFrameRate("-1"), 0f)
        assertEquals(0f, parseVideoFrameRate("invalid"), 0f)
    }

    @Test fun fullscreenPlaybackMatchesRealVideoRateAndSetsFixedSourceWhenHighRefreshDanmakuIsOff() {
        assertEquals(60f, playerWindowRefreshRateHz(playing = true, interacting = false, fullscreen = true))
        val film = decidePlayerFrameRate(
            playing = true,
            interacting = false,
            fullscreen = true,
            videoFrameRate = 23.976f,
            highRefreshDanmaku = false,
        )
        assertEquals(PlayerFrameRateDecision(windowHz = 24f, surfaceFrameRateHz = 24f, fixedSourceSurface = true), film)

        val broadcast = decidePlayerFrameRate(
            playing = true,
            interacting = false,
            fullscreen = true,
            videoFrameRate = 50f,
            highRefreshDanmaku = false,
        )
        assertEquals(PlayerFrameRateDecision(windowHz = 50f, surfaceFrameRateHz = 50f, fixedSourceSurface = true), broadcast)
    }

    @Test fun highRefreshDanmakuMaintainsHighWindowRateAndClearsFixedSourceVoteOnHighRefreshPanels() {
        val decision120 = decidePlayerFrameRate(
            playing = true,
            interacting = false,
            fullscreen = true,
            videoFrameRate = 24f,
            highRefreshDanmaku = true,
            panelMaxRefreshHz = 120f,
        )
        assertEquals(PlayerFrameRateDecision(windowHz = 120f, surfaceFrameRateHz = 0f, fixedSourceSurface = false), decision120)

        val decision90 = decidePlayerFrameRate(
            playing = true,
            interacting = false,
            fullscreen = true,
            videoFrameRate = 30f,
            highRefreshDanmaku = true,
            panelMaxRefreshHz = 90f,
        )
        assertEquals(PlayerFrameRateDecision(windowHz = 90f, surfaceFrameRateHz = 0f, fixedSourceSurface = false), decision90)

        // 60Hz 面板不支持高刷时仍按视频真实帧率落档。
        val decision60Panel = decidePlayerFrameRate(
            playing = true,
            interacting = false,
            fullscreen = true,
            videoFrameRate = 24f,
            highRefreshDanmaku = true,
            panelMaxRefreshHz = 60f,
        )
        assertEquals(PlayerFrameRateDecision(windowHz = 24f, surfaceFrameRateHz = 24f, fixedSourceSurface = true), decision60Panel)
    }

    @Test fun fullscreenInteractionBoostsTo120AndClearsSurfaceFixedSourceEvenWhenPaused() {
        assertEquals(120f, playerWindowRefreshRateHz(playing = false, interacting = true, fullscreen = true))
        assertEquals(120f, playerWindowRefreshRateHz(playing = true, interacting = true, fullscreen = true, videoFrameRate = 24f))
        val interacting = decidePlayerFrameRate(
            playing = true,
            interacting = true,
            fullscreen = true,
            videoFrameRate = 24f,
            highRefreshDanmaku = false,
        )
        assertEquals(PlayerFrameRateDecision(windowHz = INTERACTION_REFRESH_HZ, surfaceFrameRateHz = 0f, fixedSourceSurface = false), interacting)
    }

    @Test fun fullscreenPausedAndIdleHandsTheRateBackToSystem() {
        assertEquals(0f, playerWindowRefreshRateHz(playing = false, interacting = false, fullscreen = true, videoFrameRate = 24f, highRefreshDanmaku = true))
    }

    /** 半屏详情页交互期间交还 0f 保证评论 120Hz 滚动；静止播放且收起控件后允许按视频帧率/60Hz 弹幕保底节能落档。 */
    @Test fun halfScreenDropsWhenIdleAndReleasesRateWhileInteracting() {
        assertEquals(
            PlayerFrameRateDecision(24f, 24f, true),
            decidePlayerFrameRate(playing = true, interacting = false, fullscreen = false, videoFrameRate = 24f),
        )
        assertEquals(
            PlayerFrameRateDecision(60f, 24f, true),
            decidePlayerFrameRate(
                playing = true,
                interacting = false,
                fullscreen = false,
                videoFrameRate = 24f,
                danmakuActive = true,
            ),
        )
        assertEquals(
            PlayerFrameRateDecision(120f, 0f, false),
            decidePlayerFrameRate(
                playing = true,
                interacting = false,
                fullscreen = false,
                videoFrameRate = 24f,
                danmakuActive = true,
                highRefreshDanmaku = true,
            ),
        )
        assertEquals(
            PlayerFrameRateDecision(0f, 0f, false),
            decidePlayerFrameRate(playing = true, interacting = true, fullscreen = false, videoFrameRate = 24f),
        )
        assertEquals(0f, playerWindowRefreshRateHz(playing = false, interacting = true, fullscreen = false))
    }

    @Test fun disabledOrTabletPolicyAlwaysHandsControlBackToSystem() {
        assertEquals(
            PlayerFrameRateDecision(0f, 0f, false),
            decidePlayerFrameRate(playing = true, interacting = false, fullscreen = true, videoFrameRate = 24f, enabled = false),
        )
        assertEquals(
            PlayerFrameRateDecision(0f, 0f, false),
            decidePlayerFrameRate(playing = true, interacting = false, fullscreen = true, videoFrameRate = 24f, allowLtpoVrr = false),
        )
    }

    @Test fun panelsAbove120HzPreserveNativeMaxRefreshDuringInteractionAndDanmaku() {
        assertEquals(
            PlayerFrameRateDecision(windowHz = 144f, surfaceFrameRateHz = 0f, fixedSourceSurface = false),
            decidePlayerFrameRate(playing = true, interacting = true, fullscreen = true, videoFrameRate = 60f, panelMaxRefreshHz = 144f),
        )
        assertEquals(
            PlayerFrameRateDecision(windowHz = 144f, surfaceFrameRateHz = 0f, fixedSourceSurface = false),
            decidePlayerFrameRate(playing = true, interacting = false, fullscreen = true, videoFrameRate = 24f, highRefreshDanmaku = true, panelMaxRefreshHz = 144f),
        )
    }
}

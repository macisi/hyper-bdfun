package com.aritxonly.bdfun.core.domain

import org.junit.Assert.*
import org.junit.Test

class VideoOrientationPolicyTest {
    @Test fun compactPhoneLandscapeEntersFullscreen() {
        assertEquals(true, fullscreenAfterVideoRotation(true, 393, true))
        assertEquals(true, fullscreenAfterVideoRotation(true, 594, true))
    }
    @Test fun tabletSizedDevicesKeepLandscapePageAndManualFullscreen() {
        assertNull(fullscreenAfterVideoRotation(true, 595, true))
        assertNull(fullscreenAfterVideoRotation(true, 600, true))
        assertNull(fullscreenAfterVideoRotation(true, 840, true))
    }
    @Test fun disabledRotationAndUnknownSizeDoNotForceFullscreen() {
        assertNull(fullscreenAfterVideoRotation(true, 393, false))
        assertNull(fullscreenAfterVideoRotation(true, 0, true))
    }
    @Test fun portraitLeavesFullscreenOnEitherDevice() {
        assertEquals(false, fullscreenAfterVideoRotation(false, 393, true))
        assertEquals(false, fullscreenAfterVideoRotation(false, 840, false))
    }

    @Test fun halfScreenCompactPhoneRotatingToLandscapeRequestsLandscape() {
        assertEquals(
            VideoPoseAction.RequestLandscape,
            poseActionForVideo(
                landscape = true, fullscreen = false, smallestWidthDp = 393,
                autoRotate = true, orientationLocked = false,
            ),
        )
        assertEquals(
            VideoPoseAction.RequestLandscape,
            poseActionForVideo(
                landscape = true, fullscreen = false, smallestWidthDp = 594,
                autoRotate = true, orientationLocked = false,
            ),
        )
    }

    @Test fun halfScreenPortraitPoseDoesNothing() {
        // 半屏本来就是锁竖屏，这里再请求竖屏只会和 idle 锁互相打架。
        assertNull(
            poseActionForVideo(
                landscape = false, fullscreen = false, smallestWidthDp = 393,
                autoRotate = true, orientationLocked = false,
            ),
        )
    }

    @Test fun tabletHalfScreenNeverStealsSystemRotation() {
        assertNull(
            poseActionForVideo(
                landscape = true, fullscreen = false, smallestWidthDp = 595,
                autoRotate = true, orientationLocked = false,
            ),
        )
        assertNull(
            poseActionForVideo(
                landscape = true, fullscreen = false, smallestWidthDp = 840,
                autoRotate = true, orientationLocked = false,
            ),
        )
        assertNull(
            poseActionForVideo(
                landscape = true, fullscreen = false, smallestWidthDp = 0,
                autoRotate = true, orientationLocked = false,
            ),
        )
    }

    @Test fun fullscreenFollowsPoseBothWays() {
        assertEquals(
            VideoPoseAction.RequestLandscape,
            poseActionForVideo(true, true, 840, true, false),
        )
        assertEquals(
            VideoPoseAction.RequestPortrait,
            poseActionForVideo(false, true, 393, true, false),
        )
    }

    @Test fun disabledOrLockedRotationDoesNothing() {
        assertNull(poseActionForVideo(true, true, 393, false, false))
        assertNull(poseActionForVideo(true, false, 393, true, true))
    }

    @Test fun portraitVideoHorizontalPoseEntersPortraitFullscreenDirectly() {
        assertEquals(
            VideoPoseAction.EnterPortraitFullscreen,
            poseActionForVideo(
                landscape = true, fullscreen = false, smallestWidthDp = 393,
                autoRotate = true, orientationLocked = false, portraitVideo = true,
            ),
        )
        assertNull(
            poseActionForVideo(
                landscape = false, fullscreen = true, smallestWidthDp = 393,
                autoRotate = true, orientationLocked = false, portraitVideo = true,
            ),
        )
    }

    @Test fun portraitVideoUsesLandscapeFullscreenWhenSettingDisabled() {
        assertTrue(shouldUsePortraitFullscreen(portraitVideo = true, portraitVideoFullscreenPortrait = true))
        assertFalse(shouldUsePortraitFullscreen(portraitVideo = true, portraitVideoFullscreenPortrait = false))
        assertTrue(shouldUsePortraitFullscreen(portraitVideo = true, portraitVideoFullscreenPortrait = false, storyMode = true))
        assertEquals(
            VideoPoseAction.RequestLandscape,
            poseActionForVideo(
                landscape = true, fullscreen = false, smallestWidthDp = 393,
                autoRotate = true, orientationLocked = false,
                portraitVideo = true, portraitVideoFullscreenPortrait = false,
            ),
        )
        assertEquals(
            VideoPoseAction.RequestPortrait,
            poseActionForVideo(
                landscape = false, fullscreen = true, smallestWidthDp = 393,
                autoRotate = true, orientationLocked = false,
                portraitVideo = true, portraitVideoFullscreenPortrait = false,
            ),
        )
    }

    @Test fun portraitFullscreenIgnoresPortraitConfigurationBounce() {
        assertNull(
            fullscreenAfterVideoRotation(
                landscape = false, smallestWidthDp = 393, autoRotate = true,
                autoFullscreen = false, portraitFullscreen = true,
            ),
        )
        assertEquals(
            false,
            fullscreenAfterVideoRotation(
                landscape = false, smallestWidthDp = 393, autoRotate = true,
                autoFullscreen = false, portraitFullscreen = false,
            ),
        )
    }
}

package com.aritxonly.bdfun.core.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AudioOnlySaverPolicyTest {
    @Test fun initialVideoAudioOnlyFollowsModeAndNetwork() {
        assertEquals(0, DEFAULT_AUDIO_ONLY_MODE)
        assertFalse(resolveInitialVideoAudioOnly(mode = 0, isCellular = false))
        assertFalse(resolveInitialVideoAudioOnly(mode = 0, isCellular = true))
        assertFalse(resolveInitialVideoAudioOnly(mode = 1, isCellular = false))
        assertTrue(resolveInitialVideoAudioOnly(mode = 1, isCellular = true))
        assertTrue(resolveInitialVideoAudioOnly(mode = 2, isCellular = false))
        assertTrue(resolveInitialVideoAudioOnly(mode = 2, isCellular = true))
        assertFalse(resolveInitialVideoAudioOnly(mode = 99, isCellular = true))
    }

    @Test fun effectiveVideoTrackEnabledRespectsUserAudioOnlyBackgroundAndPip() {
        assertTrue(resolveEffectiveVideoTrackEnabled(userAudioOnly = false, inBackground = false, inPip = false))
        assertFalse(resolveEffectiveVideoTrackEnabled(userAudioOnly = false, inBackground = true, inPip = false))
        assertTrue(resolveEffectiveVideoTrackEnabled(userAudioOnly = false, inBackground = true, inPip = true))
        assertTrue(resolveEffectiveVideoTrackEnabled(userAudioOnly = false, inBackground = false, inPip = true))
        assertFalse(resolveEffectiveVideoTrackEnabled(userAudioOnly = true, inBackground = false, inPip = false))
        assertFalse(resolveEffectiveVideoTrackEnabled(userAudioOnly = true, inBackground = true, inPip = false))
        assertFalse(resolveEffectiveVideoTrackEnabled(userAudioOnly = true, inBackground = true, inPip = true))
    }

    @Test fun liveFallbackQualityPrefersLowestNonOriginalPositiveQuality() {
        assertNull(resolveLiveFallbackQuality(emptyList()))
        assertNull(resolveLiveFallbackQuality(listOf(0 to "自动", -1 to "无效")))
        assertEquals(
            250,
            resolveLiveFallbackQuality(listOf(10000 to "原画", 400 to "蓝光", 250 to "超清")),
        )
        assertEquals(
            80,
            resolveLiveFallbackQuality(listOf(0 to "自动", 150 to "高清", 80 to "流畅", 10000 to "原画")),
        )
        assertEquals(
            10000,
            resolveLiveFallbackQuality(listOf(10000 to "原画")),
        )
    }
}

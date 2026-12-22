package com.aritxonly.bdfun

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MainActivityClipboardPolicyTest {

    @Test
    fun `rejects non-text mime types before reading primaryClip`() {
        assertFalse(
            shouldInspectClipboardDescription(
                hasTextMime = false,
                isSensitive = false,
                classificationComplete = false,
                urlConfidence = 1f,
            ),
        )
    }

    @Test
    fun `rejects sensitive clipboard entries such as passwords and otps`() {
        assertFalse(
            shouldInspectClipboardDescription(
                hasTextMime = true,
                isSensitive = true,
                classificationComplete = true,
                urlConfidence = 1f,
            ),
        )
    }

    @Test
    fun `skips completed classifications with zero url confidence`() {
        assertFalse(
            shouldInspectClipboardDescription(
                hasTextMime = true,
                isSensitive = false,
                classificationComplete = true,
                urlConfidence = 0f,
            ),
        )
    }

    @Test
    fun `allows url-classified text and uncompleted text classifications`() {
        assertTrue(
            shouldInspectClipboardDescription(
                hasTextMime = true,
                isSensitive = false,
                classificationComplete = true,
                urlConfidence = 0.85f,
            ),
        )
        assertTrue(
            shouldInspectClipboardDescription(
                hasTextMime = true,
                isSensitive = false,
                classificationComplete = false,
                urlConfidence = 0f,
            ),
        )
    }
}

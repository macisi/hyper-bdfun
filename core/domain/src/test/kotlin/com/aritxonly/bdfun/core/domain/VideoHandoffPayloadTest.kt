package com.aritxonly.bdfun.core.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VideoHandoffPayloadTest {
    @Test
    fun `isValid accepts non-blank bvid or positive aid`() {
        assertTrue(VideoHandoffPayload(bvid = "BV1xx411c7mD", aid = 0L, cid = 0L, positionMs = 0L, title = "").isValid())
        assertTrue(VideoHandoffPayload(bvid = "", aid = 12345L, cid = 0L, positionMs = 0L, title = "").isValid())
        assertFalse(VideoHandoffPayload(bvid = "   ", aid = 0L, cid = 0L, positionMs = 0L, title = "").isValid())
        assertFalse(VideoHandoffPayload(bvid = "", aid = -1L, cid = 0L, positionMs = 0L, title = "").isValid())
    }

    @Test
    fun `buildBiliHandoffFallbackUri formats bvid and av fallback with floored seconds`() {
        val bvPayload = VideoHandoffPayload(
            bvid = " BV1xx411c7mD ",
            aid = 170001L,
            cid = 0L,
            positionMs = 12_999L,
            title = "Test",
        )
        assertEquals(
            "https://www.bilibili.com/video/BV1xx411c7mD?t=12",
            bvPayload.buildBiliHandoffFallbackUri(),
        )

        val avPayload = VideoHandoffPayload(
            bvid = "",
            aid = 170001L,
            cid = 987654L,
            positionMs = 65_400L,
            title = "AV Test",
        )
        assertEquals(
            "https://www.bilibili.com/video/av170001?t=65&cid=987654",
            avPayload.buildBiliHandoffFallbackUri(),
        )
    }

    @Test
    fun `buildBiliHandoffFallbackUri clamps negative position to zero`() {
        val payload = VideoHandoffPayload(
            bvid = "BV1xx411c7mD",
            aid = 0L,
            cid = 0L,
            positionMs = -5000L,
            title = "",
        )
        assertEquals(
            "https://www.bilibili.com/video/BV1xx411c7mD?t=0",
            payload.buildBiliHandoffFallbackUri(),
        )
    }

    @Test
    fun `extractVideoHandoffPayload normalizes fields and rejects invalid input`() {
        assertNull(extractVideoHandoffPayload(bvid = "  ", aid = 0L, cid = 1L, positionMs = 100L, title = "x"))

        val extracted = extractVideoHandoffPayload(
            bvid = " BV1ab411c7mD ",
            aid = -10L,
            cid = -5L,
            positionMs = -200L,
            title = "  My Video  ",
        )
        assertNotNull(extracted)
        assertEquals(
            VideoHandoffPayload(
                bvid = "BV1ab411c7mD",
                aid = 0L,
                cid = 0L,
                positionMs = 0L,
                title = "My Video",
            ),
            extracted,
        )
    }
}

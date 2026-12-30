package com.aritxonly.bdfun.infra.bili

import com.aritxonly.bdfun.core.model.message.MessageCursor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BiliWireParamsTest {
    @Test fun dynamicUpRequestUsesHostMidAndNoCategoryOrFixedPage() {
        val params = dynamicFeedParams("up", "next", 42)
        assertEquals("42", params["host_mid"])
        assertEquals("next", params["offset"])
        assertFalse(params.containsKey("type"))
        assertFalse(params.containsKey("page"))
        assertTrue(params.getValue("features").contains("opusBigCover"))
        for (type in listOf("all", "video", "pgc", "article")) {
            assertEquals(type, dynamicFeedParams(type, "", null)["type"])
        }
    }

    @Test fun messageContinuationUsesBothCursorFieldsAndNoPageNumber() {
        val cursor = MessageCursor(123, 456)
        for ((type, field) in listOf("reply_time", "at_time", "like_time").withIndex()) {
            val params = messageFeedParams(type, cursor)
            assertEquals("123", params["id"])
            assertEquals("456", params[field])
            assertFalse(params.containsKey("pn"))
            assertFalse(messageFeedParams(type, null).containsKey("id"))
        }
    }

    @Test fun messageDeleteAndPinUseServiceEnums() {
        assertEquals(1, messageDeleteType(0))
        assertEquals(2, messageDeleteType(1))
        assertEquals(0, messageDeleteType(2))
        assertEquals("0", sessionPinOperation(true))
        assertEquals("1", sessionPinOperation(false))
    }

    @Test fun relationRequestMatchesBiliContractForEachListAndOrder() {
        val recent = relationListParams(42, false, 2, false)
        assertEquals(mapOf("vmid" to "42", "pn" to "2", "ps" to "20", "order" to "desc", "order_type" to ""), recent)
        assertEquals("attention", relationListParams(42, false, 1, true)["order_type"])
        assertFalse(relationListParams(42, true, 1, true).containsKey("order_type"))
    }

    @Test fun cleanBiliHtmlDecodesValidEntitiesAndKeepsInvalidCodePointsVerbatim() {
        assertEquals("A & 😀 B", cleanBiliHtml("<em>&#65;</em> &amp; &#x1F600; B"))
        assertEquals("&#99999999; &#x110000; &#-1;", cleanBiliHtml("&#99999999; &#x110000; &#-1;"))
    }
}

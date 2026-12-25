package com.aritxonly.bdfun.infra.bili

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

class PgcDashTest {
    @Test fun readsNestedVideoAndFallsBackOnMissingPayload() {
        val root = JSONObject("""{"code":0,"data":{"video_info":{"dash":{"duration":123}}}}""")
        assertEquals(123, pgcDashPayload(root)!!.getJSONObject("dash").getInt("duration"))
        assertNull(pgcDashPayload(JSONObject("""{"code":0,"data":{}}""")))
    }

    @Test fun explicitDenialDoesNotFallBack() {
        for (code in listOf(-352, -412, -403, -101)) {
            val error = assertThrows(BiliException::class.java) { pgcDashPayload(JSONObject().put("code", code)) }
            assertEquals(code, error.code)
        }
    }
}

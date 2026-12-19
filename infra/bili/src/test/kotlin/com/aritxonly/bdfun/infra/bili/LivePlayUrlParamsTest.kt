package com.aritxonly.bdfun.infra.bili

import org.junit.Assert.*
import org.junit.Test

class LivePlayUrlParamsTest {
    @Test fun defaultAudioOnlyOmitsOnlyAudioParam() {
        val params = buildLivePlayUrlParams(roomId = 22637261L, qn = 10000)
        assertEquals("22637261", params["room_id"])
        assertEquals("10000", params["qn"])
        assertFalse(params.containsKey("only_audio"))
    }

    @Test fun audioOnlyEnabledAddsOnlyAudioFlag() {
        val params = buildLivePlayUrlParams(roomId = 22637261L, qn = 150, audioOnly = true)
        assertEquals("22637261", params["room_id"])
        assertEquals("150", params["qn"])
        assertEquals("1", params["only_audio"])
    }
}

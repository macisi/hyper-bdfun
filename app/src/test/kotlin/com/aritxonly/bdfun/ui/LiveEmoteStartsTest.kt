package com.aritxonly.bdfun.ui

import org.junit.Assert.*
import org.junit.Test

class LiveEmoteStartsTest {
    @Test fun ordinaryWordsCannotTriggerRoomPictures() {
        val tokens = roomTokens(mapOf("笑" to "a", "[笑]" to "b", "小猪" to "c", "[]" to "d"))
        assertEquals(mapOf("[笑]" to "b", "[小猪]" to "c"), tokens)
        assertFalse(tokens.keys.any { "小猪笑了".contains(it) })
    }

    @Test fun plainMessagesSkipTheBitmapQueueWithoutExcludingEmotes() {
        val starts = liveEmoteStarts(mapOf("笑脸" to "a", "[爱心]" to "b", "🎵" to "c", "空" to ""))
        assertFalse("普通文字".any { it in starts })
        for (message in listOf("开头笑脸", "[笑脸]", "[爱心]", "音乐🎵")) {
            assertTrue(message.any { it in starts })
        }
        assertTrue(liveEmoteStarts(emptyMap()).isEmpty())
    }
}

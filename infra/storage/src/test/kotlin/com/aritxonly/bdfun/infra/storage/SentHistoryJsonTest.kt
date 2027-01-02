package com.aritxonly.bdfun.infra.storage

import com.aritxonly.bdfun.core.model.user.SentRecord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SentHistoryJsonTest {
    @Test fun legacyJsonWithoutAnchorFieldsStillLoads() {
        val raw = """[{"id":1,"kind":"comment","text":"旧评论","bvid":"BV1","title":"旧视频","videoTimeMs":0,"sentAt":5}]"""

        assertEquals(
            listOf(SentRecord(1, "comment", "旧评论", "BV1", "旧视频", 0, 5)),
            decodeSentHistory(raw),
        )
    }

    @Test fun commentAnchorRoundTripsAndDanmakuStaysPlain() {
        val records = listOf(
            SentRecord(2, "comment", "回复", "BV2", "视频", 0, 10, rpid = 222, root = 111),
            SentRecord(3, "danmaku", "弹幕", "BV2", "视频", 9000, 11),
        )

        val encoded = encodeSentHistory(records)
        assertTrue(encoded.contains("\"rpid\":222"))
        assertTrue(encoded.contains("\"root\":111"))
        assertEquals(records, decodeSentHistory(encoded))
    }

    @Test fun malformedJsonAndNonObjectEntriesAreIgnored() {
        assertEquals(emptyList<SentRecord>(), decodeSentHistory(null))
        assertEquals(emptyList<SentRecord>(), decodeSentHistory("{broken"))
        assertEquals(
            listOf(SentRecord(4, "comment", "保留", "BV4", "视频", 0, 12)),
            decodeSentHistory("""[null,42,{"id":4,"kind":"comment","text":"保留","bvid":"BV4","title":"视频","videoTimeMs":0,"sentAt":12}]"""),
        )
    }
}

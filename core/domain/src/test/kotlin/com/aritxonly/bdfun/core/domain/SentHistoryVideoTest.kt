package com.aritxonly.bdfun.core.domain

import com.aritxonly.bdfun.core.model.user.SentRecord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SentHistoryVideoTest {
    @Test fun commentRecordCarriesRootAndTargetWhileDanmakuDoesNot() {
        val nested = sentRecordVideoItem(
            SentRecord(1, "comment", "回复", "BV1", "标题", 0, 10, rpid = 222, root = 111),
        )!!
        val danmaku = sentRecordVideoItem(
            SentRecord(2, "danmaku", "弹幕", "BV1", "标题", 9000, 11, rpid = 333),
        )!!

        assertEquals(111L, nested.extras.commentRootRpid)
        assertEquals(222L, nested.extras.commentTargetRpid)
        assertEquals(0L, danmaku.extras.commentRootRpid)
        assertEquals(0L, danmaku.extras.commentTargetRpid)
        assertEquals(9000L, danmaku.startPositionMs)
        assertNull(sentRecordVideoItem(SentRecord(3, "comment", "x", " ", "标题", 0, 12)))
    }
}

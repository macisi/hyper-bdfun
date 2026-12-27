package com.aritxonly.bdfun.infra.bili.mapper

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class LiveInteractionMapperTest {
    @Test fun ranksUseRowsEvenIfCountIsZero() {
        val daily = mapLiveAudience(JSONObject("""{"count":0,"item":[{"rank":3,"name":"A","score":10}]}"""))
        assertEquals(3, daily.viewers.single().rank)
        val online = mapLiveAudience(JSONObject("""{"onlineNumText":"42","OnlineRankItem":[
            {"userRank":"2","name":"B","uid":123,"is_mystery":1},{"name":""}]}"""))
        assertEquals("42", online.online)
        assertEquals(2, online.viewers.single().rank)
        assertEquals(0L, online.viewers.single().uid)
    }

    @Test fun giftPanelUsesRoomOrderAndOmitsMissingDefinitions() {
        val rows = mapLiveGifts(JSONObject("""{
            "gift_data":{"room_gift_list":{"gold_list":[{"gift_id":2},{"gift_id":3},{"gift_id":1}]}},
            "gift_config":{"base_config":{"list":[{"id":1,"name":"A"},
                {"id":2,"name":"B","price":100,"coin_type":"gold"}]}}
        }"""))
        assertEquals(listOf("B","A"), rows.map { it.name })
        assertEquals("1 电池", rows.first().price)
    }

    @Test fun historyHasSeparateIdsAndRoomUsesCanonicalNumber() {
        val messages = mapLiveHistory(JSONObject("""{"room":[{"nickname":"A","text":"hello"},{"text":""}]}"""))
        assertTrue(messages.single().id < 0)
        val room = mapLiveRoomInfo(JSONObject("""{"code":0,"data":{"room_info":{"room_id":22},
            "like_info_v3":{"total_likes":"15"}}}"""), 1)!!
        assertEquals(22L, room.roomId)
        assertEquals(15L, room.likes)
    }
}

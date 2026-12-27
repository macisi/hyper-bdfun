package com.aritxonly.bdfun.infra.bili.mapper

import com.aritxonly.bdfun.core.model.live.*
import org.json.JSONObject

internal fun mapLiveAudience(data: JSONObject): LiveAudience {
    val rows = data.optJSONArray("OnlineRankItem") ?: data.optJSONArray("item")
    val viewers = rows.objects().mapIndexedNotNull { index, row ->
        val name = row.optString("name").takeIf { it.isNotBlank() && it != "null" } ?: return@mapIndexedNotNull null
        val rank = row.optInt("userRank", row.optInt("rank")).takeIf { it > 0 } ?: (index + 1)
        val uid = if (row.optInt("is_mystery") == 1) 0L else row.optLong("uid")
        LiveViewer(uid, name, normalizeLiveUrl(row.optString("face")), row.optString("score"), rank)
    }
    return LiveAudience(viewers, data.optString("onlineNumText"))
}

internal fun mapLiveHistory(data: JSONObject) = data.optJSONArray("room").objects().mapIndexedNotNull { index, row ->
    val text = row.optString("text").takeIf { it.isNotBlank() } ?: return@mapIndexedNotNull null
    val medal = row.optJSONArray("medal")
    // 历史行只进聊天列表，负数 ID 不会被实时弹幕引擎重新投放。
    LiveChatMessage(-1L - index, LiveChatKind.DANMAKU, row.optString("nickname"), text,
        wealthLevel = row.optInt("wealth_level"),
        meta = LiveChatMeta(
            medalName = medal?.optString(1),
            medalLevel = medal?.optInt(0) ?: 0,
        ))
}

internal fun mapLiveGifts(data: JSONObject): List<LiveGift> {
    val definitions = data.optJSONObject("gift_config")?.optJSONObject("base_config")
        ?.optJSONArray("list").objects().associateBy { it.optLong("id") }
    return data.optJSONObject("gift_data")?.optJSONObject("room_gift_list")
        ?.optJSONArray("gold_list").objects().mapNotNull { row ->
            val gift = definitions[row.optLong("gift_id")] ?: return@mapNotNull null
            val name = gift.optString("name").takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val price = gift.optLong("price")
            val hidden = row.optJSONObject("gift_scene")?.optBoolean("hide_price") == true
            val label = if (hidden || price <= 0 || gift.optString("coin_type") != "gold") ""
                else "${price.toBigDecimal().movePointLeft(2).stripTrailingZeros().toPlainString()} 电池"
            LiveGift(name, normalizeLiveUrl(gift.optString("img_basic")), label)
        }
}

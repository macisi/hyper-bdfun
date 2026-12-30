package com.aritxonly.bdfun.infra.bili

import com.aritxonly.bdfun.core.common.normalizeHttpsUrl
import com.aritxonly.bdfun.core.domain.ChatPreferenceAction
import com.aritxonly.bdfun.core.domain.MessageManagementRepository
import com.aritxonly.bdfun.core.model.message.ImSetting
import com.aritxonly.bdfun.core.model.message.MessageContactsPage
import com.aritxonly.bdfun.core.model.message.MessageLikeDetail
import com.aritxonly.bdfun.core.model.message.MessageLikePerson
import com.aritxonly.bdfun.infra.bili.mapper.mapRelationPage
import com.aritxonly.bdfun.infra.bili.message.BiliImClient
import com.aritxonly.bdfun.infra.bili.message.imObjects
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

internal class BiliMessageManagementRepository(
    private val api: BiliApiContext,
    private val im: BiliImClient = api.imClient,
) : MessageManagementRepository {
    override suspend fun contacts(group: Int, query: String, page: Int) = biliOutcome(BiliErrorPolicy.Structured) {
        val mid = api.mid
        if (!api.isLoggedIn || mid <= 0L) throw BiliException(-101, "请先登录")
        val result = if (group < 2 && query.isBlank()) {
            api.relationUsers(mid, group == 1, page)
        } else {
            val data = api.dataRequest(
                if (group == 2) "/x/relation/blacks" else "/x/relation/followings/search",
                mapOf(
                    "vmid" to mid.toString(), "pn" to page.toString(), "ps" to "20", "name" to query,
                    "order" to "desc", "order_type" to "attention", "gaia_source" to "main_web", "web_location" to "333.999",
                ),
                signed = true,
            )
            mapRelationPage(data, null, { true }, page)
        }
        MessageContactsPage(result.items.map { MessageLikePerson(it.mid, it.name, it.face, 0) }, result.nextPage != null)
    }

    override suspend fun chatPreferences(mid: Long) =
        biliOutcome(BiliErrorPolicy.Structured) { im.chatPreferences(mid) }

    override suspend fun setChatPreference(mid: Long, action: ChatPreferenceAction, enabled: Boolean) =
        biliOutcome(BiliErrorPolicy.Structured) { im.setChatPreference(mid, action, enabled) }

    override suspend fun likes(id: String, page: Int, lastMid: Long) = biliOutcome(BiliErrorPolicy.Structured) {
        withContext(Dispatchers.IO) {
            val data = api.dataRequest(
                "/x/msgfeed/like_detail",
                mapOf(
                    "card_id" to id, "pn" to page.toString(), "last_mid" to lastMid.toString(),
                    "platform" to "web", "build" to "0", "mobi_app" to "web", "web_location" to "333.40164",
                ),
            )
            mapLikeDetail(data)
        }
    }

    override suspend fun settings(type: Int) =
        biliOutcome(BiliErrorPolicy.Structured) { im.settings(type) }

    override suspend fun setSetting(setting: ImSetting, enabled: Boolean?, choice: Int?) =
        biliOutcome(BiliErrorPolicy.Structured) { im.setSetting(setting, enabled, choice) }

    override suspend fun keywords() =
        biliOutcome(BiliErrorPolicy.Structured) { im.keywords() }

    override suspend fun addKeyword(keyword: String) =
        biliOutcome(BiliErrorPolicy.Structured) { im.addKeyword(keyword) }

    override suspend fun deleteKeyword(keyword: String) =
        biliOutcome(BiliErrorPolicy.Structured) { im.deleteKeyword(keyword) }
}

internal fun mapLikeDetail(data: JSONObject): MessageLikeDetail {
    val card = data.optJSONObject("card")
    val title = listOf(card?.optString("business").orEmpty(), card?.optString("title").orEmpty())
        .filter { it.isNotBlank() }
        .joinToString(": ")
    return MessageLikeDetail(
        title,
        data.optJSONArray("items").imObjects().mapNotNull { value ->
            val user = value.optJSONObject("user") ?: return@mapNotNull null
            MessageLikePerson(
                user.optLong("mid"),
                user.optString("nickname"),
                normalizeHttpsUrl(user.optString("avatar")),
                value.optLong("like_time"),
            )
        },
    )
}

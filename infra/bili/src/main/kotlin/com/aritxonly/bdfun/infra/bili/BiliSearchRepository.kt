package com.aritxonly.bdfun.infra.bili

import com.aritxonly.bdfun.core.domain.SearchRepository
import com.aritxonly.bdfun.core.domain.SearchRequest
import com.aritxonly.bdfun.core.model.user.SearchUser

internal class BiliSearchRepository(private val api: BiliApiContext) : SearchRepository {
    override suspend fun hotKeywords() = biliOutcome(BiliErrorPolicy.RawMessage, "搜索失败") { api.hotKeywords() }
    override suspend fun discoveryKeywords() = biliOutcome(BiliErrorPolicy.RawMessage, "搜索失败") { api.searchDiscovery() }
    override suspend fun suggestions(query: String) = biliOutcome(BiliErrorPolicy.RawMessage, "搜索失败") { api.searchSuggest(query) }
    override suspend fun mentionUsers(keyword: String) = biliOutcome(BiliErrorPolicy.RawMessage, "搜索失败") { api.mentionUsers(keyword) }
    override suspend fun users(keyword: String, page: Int) = biliOutcome(BiliErrorPolicy.RawMessage, "搜索失败") {
        val users = api.searchUsers(keyword, page)
        if (!api.isLoggedIn || users.isEmpty()) users else withRelations(users)
    }

    private suspend fun withRelations(users: List<SearchUser>): List<SearchUser> {
        val ids = users.map { it.mid }.distinct().joinToString(",")
        val data = kotlinx.coroutines.withTimeoutOrNull(1200) {
            cancellableCatching {
                api.dataRequest("/x/relation/relations", mapOf("fids" to ids))
            }.getOrNull()
        } ?: return users
        return users.map { user ->
            val attr = data.optJSONObject(user.mid.toString())?.optInt("attribute")
            if (attr == null) user else user.copy(followed = attr == 2 || attr == 6)
        }
    }
    override suspend fun popularUsers(keyword: String) = biliOutcome(BiliErrorPolicy.RawMessage, "搜索失败") {
        val users = api.searchPopularUsers(keyword).distinctBy { it.mid }.take(3)
        if (!api.isLoggedIn || users.isEmpty()) users else withRelations(users)
    }
    override suspend fun liveRooms(keyword: String, page: Int) = biliOutcome(BiliErrorPolicy.RawMessage, "搜索失败") {
        val data = api.dataRequest("/x/web-interface/wbi/search/type", mapOf(
            "search_type" to "live_room", "keyword" to keyword, "page" to page.toString(),
            "page_size" to "20", "platform" to "pc", "web_location" to "1430654",
        ), signed = true)
        val rows = data.optJSONArray("result")
        buildList {
            for (index in 0 until (rows?.length() ?: 0)) {
                val row = rows?.optJSONObject(index) ?: continue
                val room = row.optLong("roomid")
                if (room <= 0) continue
                add(com.aritxonly.bdfun.core.model.live.LiveCard(
                    roomId = room, title = cleanBiliHtml(row.optString("title")),
                    uname = cleanBiliHtml(row.optString("uname")), cover = biliImage(row.optString("cover")),
                    areaName = cleanBiliHtml(row.optString("cate_name")),
                    watchedText = row.optJSONObject("watched_show")?.optString("text_large").orEmpty()
                        .ifBlank { row.optLong("online").takeIf { it > 0 }?.let { "人气 $it" }.orEmpty() },
                ))
            }
        }.distinctBy { it.roomId }
    }
    override suspend fun videos(request: SearchRequest) = biliOutcome(BiliErrorPolicy.RawMessage, "搜索失败") {
        api.search(request.keyword, page = request.page, order = request.order, duration = request.duration,
            pubtimeBegin = request.pubtimeBegin, pubtimeEnd = request.pubtimeEnd)
    }
    override suspend fun pgc(keyword: String, bangumi: Boolean, page: Int) =
        biliOutcome(BiliErrorPolicy.RawMessage, "搜索失败") { api.searchPgc(keyword, bangumi, page) }
}

package com.aritxonly.bdfun.infra.bili

import com.aritxonly.bdfun.core.common.AppError
import com.aritxonly.bdfun.core.common.Outcome
import com.aritxonly.bdfun.core.domain.SearchRepository
import com.aritxonly.bdfun.core.domain.SearchRequest
import kotlinx.coroutines.CancellationException
import com.aritxonly.bdfun.core.model.user.SearchUser

class BiliSearchRepository(private val backend: BiliBackend) : SearchRepository {
    override suspend fun hotKeywords() = searchOutcome { backend.hotKeywords() }
    override suspend fun discoveryKeywords() = searchOutcome { backend.searchDiscovery() }
    override suspend fun suggestions(query: String) = searchOutcome { backend.searchSuggest(query) }
    suspend fun mentionUsers(keyword: String) = searchOutcome { backend.mentionUsers(keyword) }
    override suspend fun users(keyword: String, page: Int) = searchOutcome {
        val users = backend.searchUsers(keyword, page)
        if (!backend.isLoggedIn || users.isEmpty()) users else withRelations(users)
    }

    private suspend fun withRelations(users: List<SearchUser>): List<SearchUser> {
        val ids = users.map { it.mid }.distinct().joinToString(",")
        val data = kotlinx.coroutines.withTimeoutOrNull(1200) {
            cancellableCatching {
                backend.api.dataRequest("/x/relation/relations", mapOf("fids" to ids))
            }.getOrNull()
        } ?: return users
        return users.map { user ->
            val attr = data.optJSONObject(user.mid.toString())?.optInt("attribute")
            if (attr == null) user else user.copy(followed = attr == 2 || attr == 6)
        }
    }
    override suspend fun popularUsers(keyword: String) = searchOutcome {
        val users = backend.searchPopularUsers(keyword).distinctBy { it.mid }.take(3)
        if (!backend.isLoggedIn || users.isEmpty()) users else withRelations(users)
    }
    override suspend fun liveRooms(keyword: String, page: Int) = searchOutcome {
        val data = backend.api.dataRequest("/x/web-interface/wbi/search/type", mapOf(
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
    override suspend fun videos(request: SearchRequest) = searchOutcome {
        backend.search(request.keyword, page = request.page, order = request.order, duration = request.duration,
            pubtimeBegin = request.pubtimeBegin, pubtimeEnd = request.pubtimeEnd)
    }
    override suspend fun pgc(keyword: String, bangumi: Boolean, page: Int) =
        searchOutcome { backend.searchPgc(keyword, bangumi, page) }
}

/** 搜索页原样展示异常 message；领域化后仍保留服务器原文和缺失时的原兜底。 */
internal suspend fun <T> searchOutcome(block: suspend () -> T): Outcome<T> = try {
    Outcome.Success(block())
} catch (cancel: CancellationException) {
    throw cancel
} catch (failure: Throwable) {
    Outcome.Failure(AppError.Unknown(failure.message ?: "搜索失败"))
}

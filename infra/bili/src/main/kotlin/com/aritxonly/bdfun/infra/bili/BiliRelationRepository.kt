package com.aritxonly.bdfun.infra.bili

import com.aritxonly.bdfun.core.domain.RelationRepository

internal class BiliRelationRepository(private val api: BiliApiContext) : RelationRepository {
    override suspend fun users(mid: Long, fans: Boolean, page: Int, frequent: Boolean) =
        biliOutcome(BiliErrorPolicy.RawMessage, "加载失败，请重试") { api.relationUsers(mid, fans, page, frequent) }
    override suspend fun followings() =
        biliOutcome(BiliErrorPolicy.RawMessage, "加载失败，请重试") { api.followings() }
    override suspend fun searchFollowings(mid: Long, keyword: String, page: Int) =
        biliOutcome(BiliErrorPolicy.RawMessage, "搜索失败，请重试") {
            val data = api.dataRequest("/x/relation/followings/search", mapOf(
                "vmid" to mid.toString(), "pn" to page.toString(), "ps" to "20", "name" to keyword,
                "order" to "desc", "order_type" to "attention", "gaia_source" to "main_web", "web_location" to "333.999",
            ), signed = true)
            com.aritxonly.bdfun.infra.bili.mapper.mapRelationPage(data, null, { true }, page)
        }
    override suspend fun attribute(mid: Long) =
        biliOutcome(BiliErrorPolicy.RawMessage, "操作失败，请重试") { api.relation(mid) }
    override suspend fun attributes(mids: List<Long>) =
        biliOutcome(BiliErrorPolicy.RawMessage, "操作失败，请重试") { api.relations(mids) }
    override suspend fun follow(mid: Long, followed: Boolean) =
        biliOutcome(BiliErrorPolicy.RawMessage, "操作失败，请重试") {
            api.followUser(mid, followed); Unit
        }
}

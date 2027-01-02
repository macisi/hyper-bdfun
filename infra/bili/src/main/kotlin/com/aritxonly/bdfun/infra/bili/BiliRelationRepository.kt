package com.aritxonly.bdfun.infra.bili

import com.aritxonly.bdfun.core.domain.RelationRepository
import com.aritxonly.bdfun.core.model.user.FollowingGroup
import com.aritxonly.bdfun.infra.bili.mapper.mapFollowingGroups
import com.aritxonly.bdfun.infra.bili.mapper.mapGroupMembers
import org.json.JSONArray

internal class BiliRelationRepository(private val api: BiliApiContext) : RelationRepository {
    private suspend fun groupRows(path: String, params: Map<String, String>): JSONArray {
        val root = api.rawRequest(path, params)
        val code = root.getInt("code")
        if (code != 0) throw BiliException(code, apiMessage(code, root.optString("message")))
        return if (root.isNull("data")) JSONArray() else root.getJSONArray("data")
    }

    override suspend fun followingGroups() =
        biliOutcome(BiliErrorPolicy.RawMessage, "分组加载失败") {
            mapFollowingGroups(groupRows("/x/relation/tags", emptyMap()))
        }

    override suspend fun groupMembers(mid: Long, group: FollowingGroup, page: Int, frequent: Boolean) =
        biliOutcome(BiliErrorPolicy.RawMessage, "分组成员加载失败") {
            val rows = groupRows("/x/relation/tag", mapOf(
                "mid" to mid.toString(), "tagid" to group.id.toString(), "pn" to page.toString(),
                "ps" to "20", "order_type" to if (frequent) "attention" else "",
            ))
            mapGroupMembers(rows, group.count, page)
        }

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

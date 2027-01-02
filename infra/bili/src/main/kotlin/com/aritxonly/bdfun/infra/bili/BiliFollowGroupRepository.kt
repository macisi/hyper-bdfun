package com.aritxonly.bdfun.infra.bili

import com.aritxonly.bdfun.core.domain.FollowGroupRepository
import com.aritxonly.bdfun.core.domain.FollowSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

internal fun followSettings(data: JSONObject): FollowSettings {
    val tags = if (data.isNull("tag")) null else data.getJSONArray("tag")
    val ids = buildSet {
        if (tags != null) for (i in 0 until tags.length()) {
            val id = tags.getLong(i)
            if (id != 0L) add(id)
        }
    }
    return FollowSettings(data.optInt("special") == 1 || -10L in ids, ids)
}

internal fun groupIdsField(ids: Set<Long>) = ids.filter { it != 0L }.joinToString(",").ifEmpty { "0" }

internal class BiliFollowGroupRepository(private val api: BiliApiContext) : FollowGroupRepository {
    private val device = "?x-bili-device-req-json=" + encodeBiliParameter(
        """{"platform":"web","device":"pc","spmid":"333.1387"}""",
    )

    override suspend fun settings(mid: Long) = biliOutcome(BiliErrorPolicy.RawMessage, "关注信息加载失败") {
        followSettings(api.dataRequest("/x/relation", mapOf("fid" to mid.toString())))
    }

    override suspend fun groups() = BiliRelationRepository(api).followingGroups()

    private suspend fun submit(path: String, vararg fields: Pair<String, String>) = withContext(Dispatchers.IO) {
        check(api.isLoggedIn && api.csrf.isNotBlank()) { "请先登录" }
        api.postRequest(path, mapOf(*fields, "csrf" to api.csrf), tolerateEmptyBody = false)
    }

    override suspend fun setSpecial(mid: Long, enabled: Boolean) = biliOutcome(BiliErrorPolicy.RawMessage, "特别关注设置失败") {
        val action = if (enabled) "add" else "del"
        submit("/x/relation/tag/special/$action", "fid" to mid.toString())
        Unit
    }

    override suspend fun setGroups(mid: Long, ids: Set<Long>) = biliOutcome(BiliErrorPolicy.RawMessage, "分组保存失败") {
        submit("/x/relation/tags/addUsers$device", "fids" to mid.toString(), "tagids" to groupIdsField(ids))
        Unit
    }

    override suspend fun deleteGroup(id: Long) = biliOutcome(BiliErrorPolicy.RawMessage, "删除分组失败") {
        require(id > 0L) { "系统分组不可删除" }
        submit("/x/relation/tag/del$device", "tagid" to id.toString())
        Unit
    }

    override suspend fun createGroup(name: String) = biliOutcome(BiliErrorPolicy.RawMessage, "新建分组失败") {
        submit("/x/relation/tag/create$device", "tag" to name.trim()).getLong("tagid")
    }
}

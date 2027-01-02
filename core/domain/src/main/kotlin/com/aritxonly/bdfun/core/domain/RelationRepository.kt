package com.aritxonly.bdfun.core.domain

import com.aritxonly.bdfun.core.common.Outcome
import com.aritxonly.bdfun.core.model.user.FollowingGroup
import com.aritxonly.bdfun.core.model.user.RelationPage

interface RelationRepository {
    suspend fun followingGroups(): Outcome<List<FollowingGroup>> = Outcome.Success(emptyList())
    suspend fun groupMembers(mid: Long, group: FollowingGroup, page: Int, frequent: Boolean): Outcome<RelationPage> =
        Outcome.Failure(com.aritxonly.bdfun.core.common.AppError.Unknown("不支持分组查看"))
    suspend fun users(mid: Long, fans: Boolean, page: Int, frequent: Boolean): Outcome<RelationPage>
    suspend fun followings(): Outcome<List<com.aritxonly.bdfun.core.model.user.FollowedUser>> =
        Outcome.Success(emptyList())
    suspend fun searchFollowings(mid: Long, keyword: String, page: Int): Outcome<RelationPage> =
        Outcome.Failure(com.aritxonly.bdfun.core.common.AppError.Unknown("不支持搜索"))
    suspend fun attribute(mid: Long): Outcome<Int?>

    /**
     * 批量关系：一次取回多个 mid 的关注状态，缺失的 mid 不出现在结果里。
     * 默认实现逐个查询，只为不接线批量接口的实现兜底；真实实现应覆盖成一次请求。
     */
    suspend fun attributes(mids: List<Long>): Outcome<Map<Long, Int>> {
        val resolved = mutableMapOf<Long, Int>()
        for (mid in mids) when (val result = attribute(mid)) {
            is Outcome.Success -> result.value?.let { resolved[mid] = it }
            is Outcome.Failure -> return result
        }
        return Outcome.Success(resolved)
    }
    suspend fun follow(mid: Long, followed: Boolean): Outcome<Unit>
}

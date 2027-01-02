package com.aritxonly.bdfun.core.domain

import com.aritxonly.bdfun.core.common.Outcome
import com.aritxonly.bdfun.core.model.user.FollowingGroup

data class FollowSettings(val special: Boolean, val groupIds: Set<Long>)

/** 关注设置与自定义分组；关注动作本身由 RelationRepository 负责。 */
interface FollowGroupRepository {
    suspend fun settings(mid: Long): Outcome<FollowSettings>
    suspend fun groups(): Outcome<List<FollowingGroup>>
    suspend fun setSpecial(mid: Long, enabled: Boolean): Outcome<Unit>
    suspend fun setGroups(mid: Long, ids: Set<Long>): Outcome<Unit>
    suspend fun deleteGroup(id: Long): Outcome<Unit>
    suspend fun createGroup(name: String): Outcome<Long>
}

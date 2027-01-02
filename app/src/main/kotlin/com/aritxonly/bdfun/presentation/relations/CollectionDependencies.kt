package com.aritxonly.bdfun.ui

import androidx.compose.runtime.staticCompositionLocalOf
import com.aritxonly.bdfun.core.domain.FollowGroupRepository
import com.aritxonly.bdfun.feature.relations.application.FollowActions

internal class CollectionDependencies(
    val groups: FollowGroupRepository,
    val followActions: FollowActions,
)

internal val LocalCollectionDependencies =
    staticCompositionLocalOf<CollectionDependencies> { error("关注分组依赖尚未装配") }

package com.aritxonly.bdfun.di

import com.aritxonly.bdfun.feature.relations.application.FollowMenuCoordinator
import com.aritxonly.bdfun.infra.bili.BiliData
import com.aritxonly.bdfun.ui.CollectionDependencies

internal fun createCollectionDependencies(bili: BiliData) = CollectionDependencies(
    groups = bili.followGroups,
    followActions = FollowMenuCoordinator(bili.followResults),
)

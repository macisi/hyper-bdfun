package com.aritxonly.bdfun.di

import com.aritxonly.bdfun.core.application.LocalVideoCollectionStateHolder
import com.aritxonly.bdfun.core.application.MineLayoutStateHolder
import com.aritxonly.bdfun.core.application.PlaybackQueueStateHolder
import com.aritxonly.bdfun.core.model.pgc.PgcFollowType
import com.aritxonly.bdfun.core.model.user.SentRecord
import com.aritxonly.bdfun.core.model.user.UserProfile
import com.aritxonly.bdfun.feature.library.application.LibraryCollectedStateHolder
import com.aritxonly.bdfun.feature.library.application.LibraryInteractionStateHolder
import com.aritxonly.bdfun.feature.library.application.LibraryStateHolder
import com.aritxonly.bdfun.feature.mine.application.MinePreviewStateHolder
import com.aritxonly.bdfun.feature.mine.application.MineProfileStore
import com.aritxonly.bdfun.feature.mine.application.MineStateHolder
import com.aritxonly.bdfun.feature.pgc.application.PgcFollowStateHolder
import com.aritxonly.bdfun.infra.bili.BiliBackend
import com.aritxonly.bdfun.infra.bili.BiliLibraryRepository
import com.aritxonly.bdfun.infra.bili.BiliMineRepository
import com.aritxonly.bdfun.infra.bili.BiliPgcFollowRepository
import com.aritxonly.bdfun.ui.LibraryDependencies
import com.aritxonly.bdfun.ui.MineDependencies
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map

/** 媒体库、「我的」与追番追剧装配辅助，避免主容器突破 400 行红线。 */
internal fun createMineDependencies(
    api: BiliBackend,
    mineRepository: BiliMineRepository,
    mineProfileStore: MineProfileStore,
    recent: StateFlow<List<SentRecord>>,
    mineLayout: MineLayoutStateHolder,
    playbackQueue: PlaybackQueueStateHolder,
    currentIdentity: () -> com.aritxonly.bdfun.core.application.SessionIdentity,
    isActive: () -> Boolean,
): MineDependencies = MineDependencies(
    createData = { profile: UserProfile? ->
        val identity = currentIdentity()
        MineStateHolder(profile, mineRepository, mineProfileStore) {
            currentIdentity() == identity && identity.mid == profile?.mid
        }
    },
    recent = recent,
    layout = mineLayout,
    createPreview = { profile ->
        val identity = currentIdentity()
        MinePreviewStateHolder(
            repository = BiliLibraryRepository(api),
            currentOwner = { isActive() && currentIdentity() == identity && identity.mid == profile?.mid },
            pgcFollowRepository = BiliPgcFollowRepository(api),
        )
    },
    playbackQueue = playbackQueue,
)

internal fun createLibraryDependencies(
    api: BiliBackend,
    settings: com.aritxonly.bdfun.data.SettingsStore,
    playbackQueue: PlaybackQueueStateHolder,
    localVideoCollection: LocalVideoCollectionStateHolder,
    currentIdentity: () -> Any?,
): LibraryDependencies = LibraryDependencies(
    createData = {
        val identity = currentIdentity()
        LibraryStateHolder(BiliLibraryRepository(api)) { currentIdentity() == identity }
    },
    createInteraction = { scope: CoroutineScope, historyScope: String ->
        LibraryInteractionStateHolder(
            settings.repository.general,
            settings.state.map { Unit },
            scope,
            historyScope,
        )
    },
    playbackQueue = playbackQueue,
    localCollection = localVideoCollection,
    createCollected = {
        val identity = currentIdentity()
        LibraryCollectedStateHolder(BiliLibraryRepository(api)) { currentIdentity() == identity }
    },
)

internal fun createPgcFollowStateHolder(
    api: BiliBackend,
    initialType: PgcFollowType,
    currentIdentity: () -> Any?,
): PgcFollowStateHolder {
    val identity = currentIdentity()
    return PgcFollowStateHolder(
        repository = BiliPgcFollowRepository(api),
        currentOwner = { currentIdentity() == identity },
        initialType = initialType,
    )
}

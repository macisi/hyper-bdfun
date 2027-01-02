package com.aritxonly.bdfun.di

import com.aritxonly.bdfun.core.application.LocalVideoCollectionStateHolder
import com.aritxonly.bdfun.core.application.MineLayoutStateHolder
import com.aritxonly.bdfun.core.application.PlaybackQueueStateHolder
import com.aritxonly.bdfun.core.common.Outcome
import com.aritxonly.bdfun.core.domain.LibraryRepository
import com.aritxonly.bdfun.core.domain.MineCollectionRepository
import com.aritxonly.bdfun.core.domain.MineRepository
import com.aritxonly.bdfun.core.domain.PgcFollowRepository
import com.aritxonly.bdfun.core.model.pgc.PgcFollowStatus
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
import com.aritxonly.bdfun.ui.LibraryDependencies
import com.aritxonly.bdfun.ui.MineDependencies
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map

/** 媒体库、「我的」与追番追剧装配辅助，避免主容器突破 400 行红线。 */
internal fun createMineDependencies(
    mineRepository: MineRepository,
    libraryRepository: LibraryRepository,
    mineCollectionRepository: MineCollectionRepository,
    pgcFollowRepository: PgcFollowRepository,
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
        val mid = profile?.mid?.takeIf { it > 0L }
        MinePreviewStateHolder(
            repository = libraryRepository,
            recentLikes = { mid?.let { mineCollectionRepository.recentLikes(it, 1) } ?: Outcome.Success(emptyList()) },
            currentOwner = { isActive() && currentIdentity() == identity && identity.mid == profile?.mid },
        )
    },
    playbackQueue = playbackQueue,
    subscriptions = mineCollectionRepository::subscriptions,
    firstSeasonVideo = mineCollectionRepository::firstSeasonVideo,
    following = { page ->
        when (val res = pgcFollowRepository.followingPage(PgcFollowType.Bangumi, PgcFollowStatus.All, page, 20)) {
            is Outcome.Success -> Outcome.Success(res.value.items to res.value.hasMore)
            is Outcome.Failure -> res
        }
    },
    recentLikes = mineCollectionRepository::recentLikes,
)

internal fun createLibraryDependencies(
    libraryRepository: LibraryRepository,
    settings: com.aritxonly.bdfun.data.SettingsStore,
    playbackQueue: PlaybackQueueStateHolder,
    localVideoCollection: LocalVideoCollectionStateHolder,
    currentIdentity: () -> Any?,
): LibraryDependencies = LibraryDependencies(
    createData = {
        val identity = currentIdentity()
        LibraryStateHolder(libraryRepository) { currentIdentity() == identity }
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
        LibraryCollectedStateHolder(libraryRepository) { currentIdentity() == identity }
    },
)

internal fun createPgcFollowStateHolder(
    pgcFollowRepository: PgcFollowRepository,
    initialType: PgcFollowType,
    currentIdentity: () -> Any?,
): PgcFollowStateHolder {
    val identity = currentIdentity()
    return PgcFollowStateHolder(
        repository = pgcFollowRepository,
        currentOwner = { currentIdentity() == identity },
        initialType = initialType,
    )
}

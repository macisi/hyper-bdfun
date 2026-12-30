package com.aritxonly.bdfun.widget

import android.content.Context
import com.aritxonly.bdfun.AppGraph
import com.aritxonly.bdfun.core.common.Outcome
import com.aritxonly.bdfun.core.model.user.FollowedUser
import com.aritxonly.bdfun.core.model.user.SearchUser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 桌面小组件显式刷新仓库。
 *
 * 严格遵循零后台轮询约束：仅在用户主动点击小组件刷新按钮，或在配置页选择特别关注 UP 主时发起请求。
 */
internal object WidgetDataRepository {
    suspend fun refreshLiveFollowers(context: Context): Boolean = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext
        AppGraph.ensure(appContext)
        val followers = (AppGraph.liveDiscoverRepository.followers() as? Outcome.Success)?.value
            ?: return@withContext false
        runCatching {
            WidgetSnapshotSync.onLiveFollowersUpdated(appContext, followers)
        }.isSuccess
    }

    suspend fun refreshWatchLaterAndHistory(context: Context): Boolean = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext
        AppGraph.ensure(appContext)
        var updated = false
        (AppGraph.libraryRepository.watchLater() as? Outcome.Success)?.let { result ->
            runCatching {
                WidgetSnapshotSync.onWatchLaterLoaded(appContext, result.value)
                updated = true
            }
        }
        (AppGraph.libraryRepository.history(0L, 0L, "") as? Outcome.Success)?.let { result ->
            runCatching {
                WidgetSnapshotSync.onHistoryLoaded(appContext, result.value.items)
                updated = true
            }
        }
        updated
    }

    suspend fun refreshSpecialUp(
        context: Context,
        mid: Long,
        fallbackName: String = "",
    ): SpecialUpSnapshot? = withContext(Dispatchers.IO) {
        if (mid <= 0L) return@withContext null
        val appContext = context.applicationContext
        AppGraph.ensure(appContext)
        val info = (AppGraph.spaceRepository.profile(mid) as? Outcome.Success)?.value
            ?: return@withContext null
        runCatching {
            val videos = info.videos.ifEmpty {
                (AppGraph.spaceRepository.videos(mid, 1) as? Outcome.Success)?.value.orEmpty()
            }
            val latest = videos.firstOrNull()
            val liveMatch = WidgetSnapshotStore.readLiveFollowers(appContext).first
                .firstOrNull { it.mid == mid }
            val existing = WidgetSnapshotStore.readSpecialUpSnapshot(appContext, mid)
            val liveRoomId = liveMatch?.roomId ?: info.liveRoomId
            val snapshot = SpecialUpSnapshot(
                mid = mid,
                name = info.profile.name.ifBlank { existing?.name ?: fallbackName.ifBlank { "UID $mid" } },
                latestBvid = latest?.bvid.orEmpty().ifBlank { existing?.latestBvid.orEmpty() },
                latestAid = latest?.aid ?: (existing?.latestAid ?: 0L),
                latestTitle = latest?.title.orEmpty().ifBlank { existing?.latestTitle.orEmpty() },
                latestPubDate = latest?.pubdate ?: (existing?.latestPubDate ?: 0L),
                seenBvid = existing?.seenBvid.orEmpty(),
                liveRoomId = liveRoomId,
                liveTitle = liveMatch?.title.orEmpty(),
                updatedAtMs = System.currentTimeMillis(),
                faceUrl = info.profile.face.ifBlank { existing?.faceUrl.orEmpty() },
                latestCoverUrl = latest?.cover.orEmpty().ifBlank { existing?.latestCoverUrl.orEmpty() },
            )
            WidgetSnapshotStore.writeSpecialUpSnapshot(appContext, snapshot)
            WidgetImageCache.prefetchAvatar(appContext, snapshot.faceUrl)
            WidgetImageCache.prefetchCover(appContext, snapshot.latestCoverUrl)
            snapshot
        }.getOrNull()
    }

    suspend fun loadFollowings(context: Context): List<FollowedUser> = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext
        AppGraph.ensure(appContext)
        (AppGraph.relationRepository.followings() as? Outcome.Success)?.value.orEmpty()
    }

    suspend fun searchUsers(context: Context, keyword: String): List<SearchUser> = withContext(Dispatchers.IO) {
        val q = keyword.trim()
        if (q.isBlank()) return@withContext emptyList()
        val appContext = context.applicationContext
        AppGraph.ensure(appContext)
        (AppGraph.searchRepository.users(q, 1) as? Outcome.Success)?.value.orEmpty()
    }
}

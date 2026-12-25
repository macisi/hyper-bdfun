package com.aritxonly.bdfun.widget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import com.aritxonly.bdfun.core.model.feed.FeedLiveUser
import com.aritxonly.bdfun.core.model.library.HistoryItem
import com.aritxonly.bdfun.core.model.live.LiveFollower
import com.aritxonly.bdfun.core.model.user.SpaceInfo
import com.aritxonly.bdfun.core.model.video.VideoItem
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * 零流量被动快照同步：应用内浏览直播、媒体库或 UP 主空间时顺带刷新桌面小组件缓存。
 * 绝不自行发起任何定时轮询。
 */
internal object WidgetSnapshotSync {
    fun onLiveFollowersUpdated(context: Context, followers: List<LiveFollower>) {
        val appContext = context.applicationContext
        val entries = followers.filter { it.roomId > 0L }.take(6).map {
            LiveFollowerWidgetEntry(roomId = it.roomId, mid = it.mid, name = it.name, title = it.title)
        }
        val now = System.currentTimeMillis()
        WidgetSnapshotStore.writeLiveFollowers(appContext, entries, now)
        syncSpecialUpsLiveStatus(appContext, entries, now)
        LiveFollowersWidgetProvider.pushUpdates(appContext)
        publishWidgetPreviewsAsync(appContext)
    }

    fun onFeedLiveUsersUpdated(context: Context, users: List<FeedLiveUser>) {
        val appContext = context.applicationContext
        val entries = users.filter { it.roomId > 0L }.take(6).map {
            LiveFollowerWidgetEntry(roomId = it.roomId, mid = it.mid, name = it.name, title = it.title)
        }
        val now = System.currentTimeMillis()
        WidgetSnapshotStore.writeLiveFollowers(appContext, entries, now)
        syncSpecialUpsLiveStatus(appContext, entries, now)
        LiveFollowersWidgetProvider.pushUpdates(appContext)
        publishWidgetPreviewsAsync(appContext)
    }

    fun onWatchLaterLoaded(context: Context, items: List<HistoryItem>) {
        val appContext = context.applicationContext
        val entries = items.filter { it.bvid.isNotBlank() || it.aid > 0L }.take(5).map {
            ResumeWidgetEntry(
                bvid = it.bvid,
                aid = it.aid,
                title = it.title,
                author = it.author,
                progressSec = it.progress,
                durationSec = it.duration,
                isWatchLater = true,
            )
        }
        WidgetSnapshotStore.writeWatchLater(appContext, entries)
        WatchLaterWidgetProvider.pushUpdates(appContext)
        publishWidgetPreviewsAsync(appContext)
    }

    fun onHistoryLoaded(context: Context, items: List<HistoryItem>) {
        val appContext = context.applicationContext
        val entries = items.filter { it.bvid.isNotBlank() || it.aid > 0L }.take(5).map {
            ResumeWidgetEntry(
                bvid = it.bvid,
                aid = it.aid,
                title = it.title,
                author = it.author,
                progressSec = it.progress,
                durationSec = it.duration,
                isWatchLater = false,
            )
        }
        WidgetSnapshotStore.writeHistory(appContext, entries)
        WatchLaterWidgetProvider.pushUpdates(appContext)
        publishWidgetPreviewsAsync(appContext)
    }

    fun onSpaceLoaded(context: Context, info: SpaceInfo, extraVideos: List<VideoItem> = emptyList()) {
        val appContext = context.applicationContext
        val mid = info.profile.mid
        if (mid <= 0L) return
        if (mid !in WidgetSnapshotStore.listConfiguredSpecialUpMids(appContext)) return
        val existing = WidgetSnapshotStore.readSpecialUpSnapshot(appContext, mid)
        val latest = info.videos.firstOrNull() ?: extraVideos.firstOrNull()
        val latestBvid = latest?.bvid.orEmpty().ifBlank { existing?.latestBvid.orEmpty() }
        val liveMatch = WidgetSnapshotStore.readLiveFollowers(appContext).first.firstOrNull { it.mid == mid }
        val snapshot = SpecialUpSnapshot(
            mid = mid,
            name = info.profile.name.ifBlank { existing?.name.orEmpty() },
            latestBvid = latestBvid,
            latestAid = latest?.aid ?: (existing?.latestAid ?: 0L),
            latestTitle = latest?.title.orEmpty().ifBlank { existing?.latestTitle.orEmpty() },
            latestPubDate = latest?.pubdate ?: (existing?.latestPubDate ?: 0L),
            seenBvid = latestBvid.ifBlank { existing?.seenBvid.orEmpty() },
            liveRoomId = liveMatch?.roomId ?: info.liveRoomId,
            liveTitle = liveMatch?.title.orEmpty(),
            updatedAtMs = System.currentTimeMillis(),
            faceUrl = info.profile.face.ifBlank { existing?.faceUrl.orEmpty() },
            latestCoverUrl = latest?.cover.orEmpty().ifBlank { existing?.latestCoverUrl.orEmpty() },
        )
        WidgetSnapshotStore.writeSpecialUpSnapshot(appContext, snapshot)
        SpecialUpWidgetProvider.pushUpdates(appContext)
        publishWidgetPreviewsAsync(appContext)
        val missingAvatar = !WidgetImageCache.hasCachedAvatar(appContext, snapshot.faceUrl)
        val missingCover = !WidgetImageCache.hasCachedCover(appContext, snapshot.latestCoverUrl)
        if ((missingAvatar && snapshot.faceUrl.isNotBlank()) || (missingCover && snapshot.latestCoverUrl.isNotBlank())) {
            CoroutineScope(Dispatchers.IO).launch {
                val updatedAvatar = if (missingAvatar) WidgetImageCache.prefetchAvatar(appContext, snapshot.faceUrl) else false
                val updatedCover = if (missingCover) WidgetImageCache.prefetchCover(appContext, snapshot.latestCoverUrl) else false
                if (updatedAvatar || updatedCover) {
                    SpecialUpWidgetProvider.pushUpdates(appContext)
                }
            }
        }
    }

    private fun syncSpecialUpsLiveStatus(
        appContext: Context,
        liveEntries: List<LiveFollowerWidgetEntry>,
        now: Long,
    ) {
        val configuredMids = WidgetSnapshotStore.listConfiguredSpecialUpMids(appContext)
        if (configuredMids.isEmpty()) return
        val byMid = liveEntries.associateBy { it.mid }
        var changed = false
        for (mid in configuredMids) {
            val match = byMid[mid]
            val existing = WidgetSnapshotStore.readSpecialUpSnapshot(appContext, mid) ?: continue
            val newRoomId = match?.roomId ?: 0L
            val newLiveTitle = match?.title.orEmpty()
            if (existing.liveRoomId != newRoomId || existing.liveTitle != newLiveTitle) {
                WidgetSnapshotStore.writeSpecialUpSnapshot(
                    appContext,
                    existing.copy(liveRoomId = newRoomId, liveTitle = newLiveTitle, updatedAtMs = now),
                )
                changed = true
            }
        }
        if (changed) SpecialUpWidgetProvider.pushUpdates(appContext)
    }

    fun hasWidgets(context: Context, providerClass: Class<*>): Boolean {
        val manager = AppWidgetManager.getInstance(context) ?: return false
        return manager.getAppWidgetIds(ComponentName(context, providerClass)).isNotEmpty()
    }
}

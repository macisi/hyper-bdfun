package com.aritxonly.bdfun.ui

import com.aritxonly.bdfun.core.common.Outcome
import com.aritxonly.bdfun.core.domain.sentRecordVideoItem
import com.aritxonly.bdfun.core.model.library.FavoriteFolder
import com.aritxonly.bdfun.core.model.pgc.BangumiCard
import com.aritxonly.bdfun.core.model.user.SentRecord
import com.aritxonly.bdfun.core.model.user.UserProfile
import com.aritxonly.bdfun.core.model.video.VideoItem
import com.aritxonly.bdfun.feature.mine.application.MinePreviewStateHolder
import com.aritxonly.bdfun.feature.mine.application.MineStateHolder
import kotlinx.coroutines.flow.StateFlow

internal data class MineScreenRequest(
    val profile: UserProfile?,
    val showSentHistory: Boolean,
    val sessionRevision: Long = 0,
    /** 登录态资料仍在刷新：我的页显示加载态，避免先闪游客卡再切换。 */
    val sessionLoading: Boolean = false,
    /** 已登录（cookie 还在）但资料未回来；游客不能显示加载态。 */
    val loggedIn: Boolean = false,
    /** 冷启动/恢复登录资料失败且尚未解析完成：允许用户点击重试，避免永久卡在加载中。 */
    val sessionRestoreFailed: Boolean = false,
    /** 当前是否停留在「我的」页，用于在冷启动失败后进入该页时自动补拉一次资料。 */
    val visibleInShell: Boolean = true,
)

internal class MineDependencies(
    val createData: (UserProfile?) -> MineStateHolder,
    val recent: StateFlow<List<SentRecord>>,
    val layout: com.aritxonly.bdfun.core.application.MineLayoutStateHolder,
    val createPreview: (UserProfile?) -> MinePreviewStateHolder,
    /** 预览卡里的视频也要先进播放队列，否则播完没有下一集可连。 */
    val playbackQueue: com.aritxonly.bdfun.core.application.PlaybackQueueStateHolder,
    val subscriptions: suspend (Long, Int) -> Outcome<Pair<List<FavoriteFolder>, Boolean>>,
    val firstSeasonVideo: suspend (Long) -> Outcome<VideoItem?>,
    val following: suspend (Int) -> Outcome<Pair<List<BangumiCard>, Boolean>>,
    val recentLikes: suspend (Long, Int) -> Outcome<List<VideoItem>>,
)

internal class MineNavigation(
    val onLogin: () -> Unit,
    val onOpenSettings: () -> Unit,
    val onOpenLibrary: () -> Unit,
    val onOpenHistory: () -> Unit,
    val onOpenWatchLater: () -> Unit,
    val onOpenCache: () -> Unit,
    val onOpenSentHistory: () -> Unit,
    val onOpenSpace: (Long) -> Unit,
    val onOpenRelation: (Long, Boolean) -> Unit,
    val onOpenVideo: (VideoItem) -> Unit,
    val onOpenPgcFollow: (Int) -> Unit = {},
    val onRetrySession: () -> Unit = {},
) {
    fun openRecord(record: SentRecord) {
        sentRecordVideoItem(record)?.let(onOpenVideo)
    }
}

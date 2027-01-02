package com.aritxonly.bdfun.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import com.aritxonly.bdfun.core.model.video.PlayInfo
import com.aritxonly.bdfun.core.model.video.Quality
import com.aritxonly.bdfun.core.model.video.SubtitleTrack
import com.aritxonly.bdfun.core.model.video.VideoItem
import com.aritxonly.bdfun.core.model.video.VideoPage
import com.aritxonly.bdfun.feature.video.application.VideoDetailSession
import com.aritxonly.bdfun.feature.video.application.addWatchLater
import com.aritxonly.bdfun.feature.video.application.applyFolders
import com.aritxonly.bdfun.feature.video.application.cacheAll
import com.aritxonly.bdfun.feature.video.application.cacheVideo
import com.aritxonly.bdfun.feature.video.application.coin
import com.aritxonly.bdfun.feature.video.application.continuePlaybackTo
import com.aritxonly.bdfun.feature.video.application.createAndFavorite
import com.aritxonly.bdfun.feature.video.application.createFolder
import com.aritxonly.bdfun.feature.video.application.ensureFavoritesLoaded
import com.aritxonly.bdfun.feature.video.application.followFromDanmaku
import com.aritxonly.bdfun.feature.video.application.nextEpisode
import com.aritxonly.bdfun.feature.video.application.refreshPlayInfo
import com.aritxonly.bdfun.feature.video.application.reloadCurrentDetail
import com.aritxonly.bdfun.feature.video.application.requestCoin
import com.aritxonly.bdfun.feature.video.application.selectSubtitle
import com.aritxonly.bdfun.feature.video.application.shareVideo
import com.aritxonly.bdfun.feature.video.application.switchPage
import com.aritxonly.bdfun.feature.video.application.switchQuality
import com.aritxonly.bdfun.feature.video.application.toggleDislike
import com.aritxonly.bdfun.feature.video.application.toggleFavorite
import com.aritxonly.bdfun.feature.video.application.toggleFolder
import com.aritxonly.bdfun.feature.video.application.toggleFollow
import com.aritxonly.bdfun.feature.video.application.toggleLike
import com.aritxonly.bdfun.feature.video.application.toggleMemberFollow
import com.aritxonly.bdfun.feature.video.application.toggleSeasonFavorite
import com.aritxonly.bdfun.feature.video.application.tripleAction

/** 视频详情视图动作薄壳：把页面按钮与播放条回调委派给 [VideoDetailSession]，仅保留宿主导航退出。 */
class VideoDetailViewActions(
    private val host: VideoDetailActionHost,
    private val session: VideoDetailSession,
    private val video: VideoItem,
    private val ui: VideoDetailUiStateHolder,
    private val openedFromVideoPage: Boolean,
    private val onBack: () -> Unit,
    private val log: ((String, String) -> Unit)? = null,
) {
    val allowTwoCoins: Boolean get() = session.state.value.allowTwoCoins

    fun ensureFavoritesLoaded() = session.ensureFavoritesLoaded()
    fun addWatchLater() = session.addWatchLater()
    fun followFromDanmaku() = session.followFromDanmaku()
    fun toggleFollow() = session.toggleFollow()
    fun toggleMemberFollow(mid: Long) = session.toggleMemberFollow(mid)
    fun toggleSeasonFavorite() = session.toggleSeasonFavorite()
    fun toggleLike() = session.toggleLike()
    fun toggleDislike() = session.toggleDislike()
    fun giveCoin() = session.requestCoin()

    fun doCoin(count: Int, alsoLike: Boolean = false) {
        ui.coinSheet.value = false
        session.coin(count, alsoLike)
    }

    fun toggleFavorite() = session.toggleFavorite()
    fun tripleAction() = session.tripleAction()
    fun toggleFolder(folderId: Long) = session.toggleFolder(folderId)
    fun applyFolders(folderIds: Set<Long>) = session.applyFolders(folderIds)
    fun createFolder(title: String, isPublic: Boolean) = session.createFolder(title, isPublic)
    fun createAndFavorite(title: String, isPublic: Boolean) = session.createAndFavorite(title, isPublic)
    fun switchQuality(id: Int) = session.switchQuality(id, host.progressMs)
    suspend fun refreshPlayInfo(): Pair<PlayInfo, () -> Unit>? = session.refreshPlayInfo()
    fun switchPage(page: VideoPage) = session.switchPage(page)
    fun continuePlaybackTo(page: VideoPage) = session.continuePlaybackTo(page)
    fun reloadCurrentDetail() = session.reloadCurrentDetail()
    fun selectSubtitle(track: SubtitleTrack?) = session.selectSubtitle(track)
    fun cacheVideo(quality: Quality) = session.cacheVideo(quality)
    fun cacheAll(quality: Quality) = session.cacheAll(quality)
    fun nextEpisode() = session.nextEpisode()
    fun shareVideo() = session.shareVideo()

    /** 退出播放器：由宿主 PlayerPageLifecycle 统一裁决交棒/画中画/暂停与收尾。 */
    fun leaveVideo() {
        log?.invoke(
            "VIDEO_EXIT",
            "uiLeaveVideo bvid=${video.bvid} openedFromVideoPage=$openedFromVideoPage " +
                "continueOnExit=${host.settings.continueAfterVideoExit}",
        )
        onBack()
    }

    /** 收起态的回首页键：交给宿主按退出策略统一决定停播/进小窗/交棒并清回推荐页。 */
    fun openHome() {
        log?.invoke(
            "VIDEO_EXIT",
            "uiOpenHome bvid=${video.bvid} continueOnExit=${host.settings.continueAfterVideoExit}",
        )
        host.openHome()
    }
}

@Composable
fun rememberVideoDetailActions(
    request: VideoScreenRequest,
    holders: VideoScreenStateHolders,
    onBack: () -> Unit,
    host: VideoDetailActionHost,
): VideoDetailViewActions {
    val latestOnBack by rememberUpdatedState(onBack)
    val log = LocalVideoExitLogger.current
    return remember(request.video.bvid, request.openedFromVideoPage, holders.session, host, log) {
        VideoDetailViewActions(
            host = host,
            session = holders.session,
            video = request.video,
            ui = holders.ui,
            openedFromVideoPage = request.openedFromVideoPage,
            onBack = { latestOnBack() },
            log = log,
        )
    }
}

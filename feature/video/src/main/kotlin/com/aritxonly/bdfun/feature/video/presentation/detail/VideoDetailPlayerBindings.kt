package com.aritxonly.bdfun.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import com.aritxonly.bdfun.core.model.video.VideoDetail

class VideoDetailPlayerActionBindings(
    private val detail: VideoDetail?,
    private val ui: VideoDetailUiStateHolder,
    private val actions: VideoDetailViewActions,
    private val events: VideoScreenEvents,
) {
    private var playing by ui.playing
    private var fullscreen by ui.fullscreen

    fun create(
        onAuthor: () -> Unit = {},
        onRelated: (com.aritxonly.bdfun.core.model.video.VideoItem) -> Boolean,
    ): VideoPlayerActions = VideoPlayerActions(
        transport = VideoTransportActions(
            onPlayStateChanged = { playing = it },
            onPageSelected = { actions.switchPage(it) },
            onContinueToPage = { actions.continuePlaybackTo(it) },
            onSubtitleSelected = { actions.selectSubtitle(it) },
            onQualitySelected = { actions.switchQuality(it) },
            onCacheVideo = { actions.cacheVideo(it) },
            onCacheAll = { actions.cacheAll(it) },
            onRefreshPlayInfo = { actions.refreshPlayInfo() },
            onReloadDetail = { actions.reloadCurrentDetail() },
        ),
        interaction = VideoInteractionActions(
            onLikeClick = { actions.toggleLike() },
            onDislikeClick = { actions.toggleDislike() },
            onCommentClick = {
                val d = detail
                if (d != null) {
                    fullscreen = false
                    events.onOpenComments(d)
                }
            },
            onShareClick = { actions.shareVideo() },
            onOpenSpaceClick = { actions.toggleFollow() },
            onCommandFollow = { actions.followFromDanmaku() },
            onCommandCoin = { actions.giveCoin() },
            onCommandFavorite = { actions.toggleFavorite() },
            onToggleFolder = { actions.toggleFolder(it) },
            onCreateFolder = { title, isPublic -> actions.createAndFavorite(title, isPublic) },
            onRequestFavorites = { actions.ensureFavoritesLoaded() },
            onAddWatchLater = { actions.addWatchLater() },
        ),
        navigation = VideoNavigationActions(
            onToggleFullscreen = { fullscreen = !fullscreen },
            onBackClick = {
                when {
                    fullscreen -> fullscreen = false
                    else -> actions.leaveVideo()
                }
            },
            onHomeClick = { actions.openHome() },
            onRelatedClick = onRelated,
            onAuthorClick = onAuthor,
            onEnterFullscreen = { fullscreen = true },
            onExitFullscreen = { fullscreen = false },
        ),
    )
}

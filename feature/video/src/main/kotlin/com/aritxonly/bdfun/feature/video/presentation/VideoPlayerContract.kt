package com.aritxonly.bdfun.ui

import com.aritxonly.bdfun.core.model.video.*

data class VideoMediaInput(
    val bvid: String, val info: PlayInfo?, val quality: Quality?, val autoQuality: Boolean,
    val cover: String, val title: String, val author: String, val danmaku: List<DanmakuItem>,
    /** [danmaku] 的归属 cid；渲染层只接受与当前播放 cid 一致的列表。 */
    val danmakuCid: Long = 0L,
    /** 可缓存的总集数（多 P / 合集单集）；≤1 时不显示“缓存全部”。 */
    val cacheEpisodeCount: Int = 0,
    val detail: VideoDetail? = null,
    val requestedQualityId: Int = if (autoQuality) 0 else quality?.id ?: 0,
)
data class VideoPlayerPresentation(
    val fullscreenInfo: FullscreenPlayerInfo, val fullscreen: Boolean,
    val resumePositionMs: Long, val immersiveStatusBar: Boolean, val pictureInPicture: Boolean,
    val autoFullscreen: Boolean = false, val autoExitFullscreen: Boolean = false,
    val autoRotate: Boolean = true,
    val portraitVideoFullscreenPortrait: Boolean = true,
    val autoPlay: Boolean = true,
    val related: List<VideoItem> = emptyList(),
    val freeform: HyperFreeformWindowState = HyperFreeformWindowState(),
)
class VideoTransportActions(
    val onPlayStateChanged: (Boolean) -> Unit, val onPageSelected: (VideoPage) -> Unit,
    /** 播完自动续播切页：本次目标分 P 的播放源准备完成后必须起播一次。 */
    val onContinueToPage: (VideoPage) -> Unit = onPageSelected,
    val onSubtitleSelected: (SubtitleTrack?) -> Unit, val onQualitySelected: (Int) -> Unit,
    val onCacheVideo: (Quality) -> Unit,
    /** 选集缓存：一次把当前视频的全部分 P / 合集单集加入队列。 */
    val onCacheAll: (Quality) -> Unit = {},
    /** 两阶段无感续期：拉取最新播放地址并在切源生效后提交状态。 */
    val onRefreshPlayInfo: (suspend () -> Pair<PlayInfo, () -> Unit>?)? = null,
    /** 重新拉取当前视频详情（合集状态未确认/失败重试）。 */
    val onReloadDetail: () -> Unit = {},
)
class VideoInteractionActions(
    val onLikeClick: () -> Unit, val onDislikeClick: () -> Unit, val onCommentClick: () -> Unit,
    val onShareClick: () -> Unit, val onOpenSpaceClick: () -> Unit,
    val onCommandFollow: () -> Unit = {}, val onCommandCoin: () -> Unit = {}, val onCommandFavorite: () -> Unit = {},
    val onToggleFolder: (Long) -> Unit, val onRequestFavorites: () -> Unit, val onAddWatchLater: () -> Unit,
    val onCreateFolder: (title: String, isPublic: Boolean) -> Unit = { _, _ -> },
)
class VideoNavigationActions(
    val onToggleFullscreen: () -> Unit, val onBackClick: () -> Unit, val onHomeClick: () -> Unit,
    val onRelatedClick: (VideoItem) -> Boolean = { false },
    val onAuthorClick: () -> Unit = {},
    val onEnterFullscreen: () -> Unit = {},
    val onExitFullscreen: () -> Unit = {},
)
class VideoPlayerActions(
    val transport: VideoTransportActions, val interaction: VideoInteractionActions, val navigation: VideoNavigationActions,
)

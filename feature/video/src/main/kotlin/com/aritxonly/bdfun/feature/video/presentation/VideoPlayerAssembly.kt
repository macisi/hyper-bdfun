package com.aritxonly.bdfun.ui

import com.aritxonly.bdfun.core.domain.collectionStartIndex
import com.aritxonly.bdfun.core.domain.listenCurrentMediaFromDetail
import com.aritxonly.bdfun.core.domain.videoPlaybackPages
import com.aritxonly.bdfun.ui.FullscreenVideoInfo
import com.aritxonly.bdfun.ui.FullscreenVideoStats
import com.aritxonly.bdfun.ui.FullscreenMediaInfo
import com.aritxonly.bdfun.ui.FullscreenInteractionInfo
import com.aritxonly.bdfun.core.model.video.*
import com.aritxonly.bdfun.feature.video.application.*

data class VideoPlayerContent(
    val video: VideoItem, val detail: VideoDetail?, val playInfo: PlayInfo?, val quality: Quality?,
    val danmaku: List<DanmakuItem>, val selection: VideoPlaybackSelection,
    val interaction: VideoInteractionState, val metadata: VideoMetadataState, val loggedIn: Boolean,
    val danmakuCid: Long = 0L,
    val detailLoading: Boolean = false,
    val detailError: Boolean = false,
)
data class VideoPlayerFlags(
    val fullscreen: Boolean, val immersiveStatusBar: Boolean, val pictureInPicture: Boolean,
    val autoFullscreen: Boolean = false, val autoExitFullscreen: Boolean = false,
    val freeform: HyperFreeformWindowState = HyperFreeformWindowState(),
    val autoRotate: Boolean = true,
    val portraitVideoFullscreenPortrait: Boolean = true,
)
data class VideoPlayerAssembly(val media: VideoMediaInput, val presentation: VideoPlayerPresentation)

/** 将应用状态投影为现有播放器入参，不改变封面/标题回退与自动清晰度文案。 */
fun assembleVideoPlayer(content: VideoPlayerContent, flags: VideoPlayerFlags): VideoPlayerAssembly {
    val detail = content.detail
    val video = content.video
    val media = VideoMediaInput(content.selection.bvid, content.playInfo, content.quality, content.selection.autoQuality,
        detail?.cover ?: video.cover, detail?.title ?: video.title, detail?.ownerName ?: video.ownerName, content.danmaku,
        danmakuCid = content.danmakuCid, detail = detail, requestedQualityId = content.selection.quality,
        // 多 P 按分 P 数；番剧 / UGC 合集按单集数。
        cacheEpisodeCount = detail?.let { if (it.pages.size > 1) it.pages.size else it.episodes.size } ?: 0)
    return VideoPlayerAssembly(media, VideoPlayerPresentation(
        fullscreenInfo = fullscreenPlayerInfo(content, media.requestedQualityLabel()), fullscreen = flags.fullscreen,
        resumePositionMs = content.selection.resumePositionMs, immersiveStatusBar = flags.immersiveStatusBar,
        pictureInPicture = flags.pictureInPicture,
        autoFullscreen = flags.autoFullscreen, autoExitFullscreen = flags.autoExitFullscreen,
        autoRotate = flags.autoRotate,
        portraitVideoFullscreenPortrait = flags.portraitVideoFullscreenPortrait,
        freeform = flags.freeform,
    ))
}

private fun fullscreenPlayerInfo(content: VideoPlayerContent, qualityLabel: String): FullscreenPlayerInfo {
    val detail = content.detail
    val video = content.video
    val state = content.interaction
    val metadata = content.metadata
    return FullscreenPlayerInfo(
        chapters = metadata.chapters.takeIf { metadata.chapterCid == content.selection.cid }.orEmpty(),
        video = FullscreenVideoInfo(
            title = detail?.title ?: video.title,
            author = detail?.ownerName ?: video.ownerName,
            authorFace = detail?.ownerFace ?: video.ownerFace,
            onlineText = metadata.onlineText,
            onlineCount = metadata.onlineCount,
            cover = detail?.cover ?: video.cover,
            seasonTitle = detail?.seasonTitle.orEmpty(),
            stats = FullscreenVideoStats(
                views = detail?.play ?: video.play,
                pubdate = detail?.pubdate ?: video.pubdate,
                danmakuCount = detail?.danmaku ?: video.danmaku,
            ),
            authorSummary = videoAuthorSummary(metadata.followers, metadata.videos, detail),
            authorFollowers = metadata.followers,
            authorVideos = metadata.videos,
            authorMid = detail?.ownerMid?.takeIf { it > 0L } ?: video.ownerMid,
        ),
        interaction = FullscreenInteractionInfo(
            coins = state.coinCount,
            coined = state.coined,
            followed = state.followed,
            liked = state.liked,
            likeCount = state.likeCount,
            replyCount = detail?.reply ?: 0L,
            favorited = state.favorited,
            favoriteCount = state.favoriteCount,
            shareCount = state.shareCount,
            loggedIn = content.loggedIn,
            favorites = FullscreenFavoriteInfo(
                folders = state.folders,
                folderIds = state.folderIds,
                loading = state.favoritesLoading,
                pendingFolder = state.pendingFolder,
                creatingFolder = state.creatingFolder,
                lastCreatedFolderId = state.lastCreatedFolderId,
            ),
        ),
        media = FullscreenMediaInfo(
            qualityLabel = qualityLabel,
            pages = detail?.let(::videoPlaybackPages).orEmpty(),
            partCount = detail?.pages?.size ?: 0,
            collectionStartIndex = detail?.let(::collectionStartIndex) ?: -1,
            currentCid = content.selection.cid,
            subtitles = metadata.subtitles,
            selectedSubtitle = metadata.selectedSubtitle,
            subtitleCues = metadata.subtitleCues,
            danmakuItems = content.danmaku,
            // 评论身份跟详情页评论 tab 同源：PGC 用当前集 aid，UGC 用稿件 aid。
            comments = FullscreenCommentIdentity(
                aid = detail?.aid ?: 0L,
                bvid = detail?.bvid ?: content.selection.bvid,
                upMid = if (detail?.isPgc == true) 0L else detail?.ownerMid ?: 0L,
            ),
            collectionMeta = listenCurrentMediaFromDetail(
                detail = detail,
                bvid = content.selection.bvid,
                cid = content.selection.cid,
                loading = content.detailLoading,
                failed = content.detailError,
            ).let { media ->
                FullscreenCollectionMeta(
                    parts = media.parts,
                    episodes = media.episodes,
                    collectionId = media.collectionId,
                    collectionTitle = media.collectionTitle,
                    collectionStatus = media.collectionStatus,
                )
            },
        ),
    )
}

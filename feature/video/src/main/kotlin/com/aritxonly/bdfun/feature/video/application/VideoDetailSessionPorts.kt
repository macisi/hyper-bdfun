package com.aritxonly.bdfun.feature.video.application

import com.aritxonly.bdfun.core.domain.AutomaticVideoQualitySelector
import com.aritxonly.bdfun.core.domain.DanmakuReportReason
import com.aritxonly.bdfun.core.domain.DanmakuSendAppearance
import com.aritxonly.bdfun.core.domain.SentHistoryRepository
import com.aritxonly.bdfun.core.model.cache.CachedVideo
import com.aritxonly.bdfun.core.model.video.PlayInfo
import com.aritxonly.bdfun.core.model.video.Quality
import com.aritxonly.bdfun.core.model.video.SubtitleCue
import com.aritxonly.bdfun.core.model.video.VideoDetail
import com.aritxonly.bdfun.core.model.video.VideoItem
import com.aritxonly.bdfun.core.model.video.VideoPage
import kotlinx.coroutines.delay

/** 离线缓存与入队端口：隔离平台下载队列，使视频详情会话保持纯 Kotlin 可测。 */
interface VideoOfflineCachePort {
    /** 查找指定视频与分 P 的已缓存可播条目。 */
    fun findPlayable(bvid: String, cid: Long): CachedVideo?

    /** 由缓存条目生成本地播放源信息。 */
    fun playInfo(item: CachedVideo): PlayInfo

    /** 由缓存条目生成离线详情模型。 */
    fun detail(item: CachedVideo): VideoDetail

    /** 将指定清晰度音视频轨加入离线下载队列。 */
    fun enqueue(
        detail: VideoDetail,
        quality: Quality,
        cid: Long,
        audioUrl: String?,
        durationSec: Int,
        rawAudioUrl: String? = null,
    ): Boolean
}

/** 视频详情页启动参数。 */
data class VideoDetailLaunchRequest(
    val video: VideoItem,
    val defaultQuality: Int = 80,
    val epId: Long = 0L,
    val seasonId: Long = 0L,
    val initialSeekMs: Long = 0L,
)

/** 视频详情会话读取的设置快照。 */
data class VideoDetailSessionSettings(
    val resumePlayback: Boolean = true,
    val codecPreference: String = "",
    val cdnService: String = "",
    val subtitlesEnabled: Boolean = false,
    val continueAfterVideoExit: Boolean = false,
)

/** 视频详情会话跨边界依赖包。 */
data class VideoDetailSessionDependencies(
    val readCache: VideoReadCacheScope,
    val progressResume: (bvid: String, cid: Long) -> Long,
    val downloads: () -> VideoOfflineCachePort,
    val sentHistory: () -> SentHistoryRepository,
    val automaticQuality: AutomaticVideoQualitySelector,
    val defaultVideoQuality: () -> Int,
    val settings: () -> VideoDetailSessionSettings,
    val isLoggedIn: () -> Boolean,
    val log: (String, String) -> Unit = { _, _ -> },
    val metaReadyDelay: suspend (Long) -> Unit = { delay(it) },
)

/** 视频详情会话对外暴露的统一只读快照；已内建过期分 P 与自动清晰度锁定修正。 */
data class VideoDetailSessionState(
    val video: VideoItem,
    val read: VideoDetailReadState = VideoDetailReadState(),
    val selection: VideoPlaybackSelection = VideoPlaybackSelection(video.bvid, video.cid, 80),
    val interaction: VideoInteractionState = VideoInteractionState(),
    val metadata: VideoMetadataState = VideoMetadataState(),
    val quality: Quality? = null,
    val loggedIn: Boolean = false,
    val metaReady: Boolean = false,
    val failedSwitchPage: VideoPage? = null,
) {
    /** 当前稿件是否允许投两枚硬币（非转载即允许）。 */
    val allowTwoCoins: Boolean get() = read.detail?.copyright != 2

    /** 竖屏信息流当前项是否加载失败。 */
    val portraitLoadFailed: Boolean get() = read.error != null || read.playError != null
}

/** 视频详情会话向 UI 宿主发出的一次性副作用事件。 */
sealed interface VideoDetailSessionEffect {
    /** 展示轻提示。 */
    data class ShowToast(val message: String) : VideoDetailSessionEffect

    /** 打开投币面板。 */
    data object OpenCoinSheet : VideoDetailSessionEffect

    /** 打开收藏夹面板。 */
    data object OpenFavSheet : VideoDetailSessionEffect

    /** 收起收藏夹面板。 */
    data object CloseFavSheet : VideoDetailSessionEffect

    /** 切换分集/分 P 成功后通知播放器清零当前位置。 */
    data object ResetPlaybackProgress : VideoDetailSessionEffect

    /** 触发系统分享面板。 */
    data class Share(val text: String, val aid: Long, val epId: Long) : VideoDetailSessionEffect
}

/** 弹幕发送请求参数。 */
data class VideoDanmakuSendRequest(
    val cid: Long,
    val text: String,
    val mode: Int,
    val fontSize: Int,
    val color: Int,
    val appearance: DanmakuSendAppearance,
    val progressMs: Long,
)

/** 弹幕举报请求参数。 */
data class VideoDanmakuReportRequest(
    val cid: Long,
    val dmid: Long,
    val reason: DanmakuReportReason,
    val content: String,
)

/** AI 摘要面板所需字幕导出结果。 */
data class VideoExportSubtitles(
    val cues: List<SubtitleCue>,
    val language: String,
)

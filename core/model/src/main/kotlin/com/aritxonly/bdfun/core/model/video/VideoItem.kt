package com.aritxonly.bdfun.core.model.video

data class VideoItem(
    val bvid: String,
    val aid: Long,
    val title: String,
    val cover: String,
    val ownerName: String,
    val ownerFace: String,
    val ownerMid: Long,
    val play: Long,
    val danmaku: Long,
    val duration: Int,
    val pubdate: Long,
    val extras: VideoItemExtras = VideoItemExtras(),
) {
    val cid get() = extras.cid
    val reason get() = extras.reason
    val isFollowed get() = extras.isFollowed
    val startPositionMs get() = extras.startPositionMs
    val categoryName get() = extras.categoryName
    val recommendationTrackId get() = extras.recommendationTrackId
    val appRecommendation get() = extras.appRecommendation
    val recommendationEpisodeId get() = extras.recommendationEpisodeId
    val dislikeReasons get() = extras.dislikeReasons
    val isCharge get() = extras.isCharge
    val videoWidth get() = extras.videoDimension.width
    val videoHeight get() = extras.videoDimension.height
}

/** 视频起始定位（显式跳转 / 预览交接 / 评论定位）。 */
data class VideoStartPosition(
    val ms: Long = 0L,
    val isExplicit: Boolean = false,
    /** 进入视频后要定位的根评论 rpid（楼中楼为所属楼，一级评论为自身）；0 表示不定位。 */
    val commentRootRpid: Long = 0L,
    /** 进入视频后要定位的目标评论 rpid；0 表示不定位。 */
    val commentTargetRpid: Long = 0L,
)

/** 空间投稿卡片携带的观看进度与末条标记。 */
data class VideoSubmission(
    val progress: Float? = null,
    val isLast: Boolean = false,
)

/** 列表来源/跳转与推荐扩展；不改变各字段的存储键与默认值。 */
data class VideoItemExtras(
    val cid: Long = 0L,
    val reason: String = "",
    val isFollowed: Boolean = false,
    /** 从「我的评论与弹幕」等入口跳转，以及预览交接时的起始定位。 */
    val startPosition: VideoStartPosition = VideoStartPosition(),
    val categoryName: String = "",
    val recommendationTrackId: String = "",
    val appRecommendation: Boolean = false,
    val dislikeReasons: List<RecommendationReason> = emptyList(),
    /** 包月充电专属视频：列表封面显示黄色「充电」标识。 */
    val isCharge: Boolean = false,
    /** 首页 App 推荐的番剧卡片以剧集 ID 打开。 */
    val recommendationEpisodeId: Long = 0L,
    /** 列表接口下发的画面宽高（已按 rotate 归一化）；缺失为 0，进详情页可先按它排竖屏布局。 */
    val videoDimension: VideoDimension = VideoDimension(),
    /** 个人主页投稿页进度与最后一条游标标记。 */
    val submission: VideoSubmission = VideoSubmission(),
) {
    val startPositionMs: Long get() = startPosition.ms
    val startPositionIsExplicit: Boolean get() = startPosition.isExplicit
    val commentRootRpid: Long get() = startPosition.commentRootRpid
    val commentTargetRpid: Long get() = startPosition.commentTargetRpid
    val submissionProgress: Float? get() = submission.progress
    val lastSubmission: Boolean get() = submission.isLast
}

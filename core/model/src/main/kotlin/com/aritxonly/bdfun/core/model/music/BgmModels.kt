package com.aritxonly.bdfun.core.model.music

import com.aritxonly.bdfun.core.model.video.VideoItem
import com.aritxonly.bdfun.core.model.video.VideoItemExtras

/** 视频内识别出的多首 BGM 条目（`/x/copyright-music-publicity/bgm/multiple/music`）。 */
data class BgmTrackSummary(
    val musicId: String,
    val title: String,
    val artist: String = "",
    val coverUrl: String = "",
)

/** 近 30 日热度趋势单点（`hot_song_heat.song_heat`）。 */
data class BgmHeatPoint(
    val dateSeconds: Long,
    val heat: Long,
)

/** 音乐互动与榜单统计。 */
data class BgmStats(
    val wishCount: Long = 0L,
    val wishListen: Boolean = false,
    val shareCount: Long = 0L,
    val listenPv: Long = 0L,
    val hotScore: Long = 0L,
    val relationCount: Long = 0L,
    val musicRank: String = "",
    val recreationRank: String = "",
)

/** 音乐关联官方 MV 视频定位。 */
data class BgmMvRef(
    val bvid: String = "",
    val aid: Long = 0L,
    val cid: Long = 0L,
)

/** 音乐评论区定位（来自 `bgm/detail.music_comment`）。 */
data class BgmCommentRef(
    val enabled: Boolean = false,
    val count: Long = 0L,
    val oid: Long = 0L,
    val type: Int = 0,
)

/** 音乐互动开关（来自 `bgm/detail.flow_attr`）。 */
data class BgmFlowAttr(
    val allowComment: Boolean = true,
    val allowShare: Boolean = true,
)

/** 音乐详情元数据（`/x/copyright-music-publicity/bgm/detail`）。 */
data class BgmDetail(
    val musicId: String,
    val title: String,
    val artist: String = "",
    val album: String = "",
    val coverUrl: String = "",
    val bgColorHex: String = "",
    val publishDate: String = "",
    val stats: BgmStats = BgmStats(),
    val mv: BgmMvRef = BgmMvRef(),
    val heatTrend: List<BgmHeatPoint> = emptyList(),
    val comment: BgmCommentRef = BgmCommentRef(),
    val flowAttr: BgmFlowAttr = BgmFlowAttr(),
) {
    val wishCount get() = stats.wishCount
    val wishListen get() = stats.wishListen
    val shareCount get() = stats.shareCount
    val listenPv get() = stats.listenPv
    val hotScore get() = stats.hotScore
    val relationCount get() = stats.relationCount
    val musicRank get() = stats.musicRank
    val recreationRank get() = stats.recreationRank
    val mvBvid get() = mv.bvid
    val mvAid get() = mv.aid
    val mvCid get() = mv.cid
}

/** 同款音乐推荐视频卡片（`/x/copyright-music-publicity/bgm/recommend_list`）。 */
data class BgmRecommendVideo(
    val aid: Long,
    val bvid: String,
    val cid: Long = 0L,
    val title: String,
    val cover: String,
    val ownerMid: Long = 0L,
    val ownerName: String = "",
    val play: Long = 0L,
    val danmaku: Long = 0L,
    val duration: Int = 0,
    val badgeLabel: String = "",
    val coverMark: String = "",
) {
    fun toVideoItem(): VideoItem = VideoItem(
        bvid = bvid,
        aid = aid,
        title = title,
        cover = cover,
        ownerName = ownerName,
        ownerFace = "",
        ownerMid = ownerMid,
        play = play,
        danmaku = danmaku,
        duration = duration,
        pubdate = 0L,
        extras = VideoItemExtras(cid = cid),
    )
}

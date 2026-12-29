package com.aritxonly.bdfun.core.model.library

private val NON_VIDEO_HISTORY_BUSINESSES = setOf("live", "article", "article-list", "opus")

data class HistoryItem(
    val bvid: String,
    val title: String,
    val cover: String,
    val author: String,
    val viewedAt: Long,
    val progress: Int,
    val duration: Int,
    val metrics: HistoryVideoMetrics = HistoryVideoMetrics(),
    /** 来源标识；新增历史字段放进这里，避免主构造器继续膨胀。 */
    val source: HistoryItemSource = HistoryItemSource(),
) {
    val play get() = metrics.play
    val danmaku get() = metrics.danmaku
    val isCharge get() = metrics.isCharge
    val aid get() = source.aid
    val cid get() = source.cid
    val business get() = source.business
    val epId get() = source.epId
    val historyKid get() = source.historyKid
    val ownerMid get() = source.ownerMid
    val uri get() = source.uri
    val badge get() = source.badge
    val liveStatus get() = source.liveStatus
    val isVideoPlayable: Boolean
        get() = business.lowercase() !in NON_VIDEO_HISTORY_BUSINESSES &&
            (bvid.startsWith("BV", ignoreCase = true) || epId > 0L)
    val isArchiveVideo: Boolean
        get() = bvid.startsWith("BV", ignoreCase = true) && epId <= 0L &&
            (business.isBlank() || business.equals("archive", ignoreCase = true))
}

data class HistoryItemSource(
    /** 稿件 aid：批量删除历史 / 稍后再看时要用；历史游标接口放在 history.oid 里。 */
    val aid: Long = 0,
    val cid: Long = 0,
    /** 历史接口的 history.business：archive / article / live / pgc 等，用于分类。 */
    val business: String = "",
    /** PGC 历史返回的 history.epid；普通稿件为 0。 */
    val epId: Long = 0,
    /** 历史记录顶层 kid；剧集可能与 history.oid 不同。 */
    val historyKid: Long = 0,
    /** 作者 mid：用于从历史/稍后再看列表直达 UP 主页。 */
    val ownerMid: Long = 0,
    /** 非视频历史条目（专栏/图文等）的跳转链接。 */
    val uri: String = "",
    /** 接口返回的顶层角标文案（如「直播中」「未开播」「专栏」「番剧」）。 */
    val badge: String = "",
    /** 直播历史状态：1=直播中，0=未开播，-1=非直播/未知。 */
    val liveStatus: Int = -1,
)

data class HistoryVideoMetrics(val play: Int = 0, val danmaku: Int = 0, val isCharge: Boolean = false)

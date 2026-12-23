package com.aritxonly.bdfun.core.model.video

/** B 站官方 AI 视频总结的细分条目（`part_outline`）。 */
data class VideoAiSummaryPart(
    val content: String,
    val timestampSec: Long,
)

/** B 站官方 AI 视频总结大纲节点（`outline`）。 */
data class VideoAiSummarySection(
    val title: String,
    val timestampSec: Long,
    val parts: List<VideoAiSummaryPart> = emptyList(),
)

/** `/x/web-interface/view/conclusion/get` 解析结果。 */
data class VideoAiSummary(
    val summary: String = "",
    val sections: List<VideoAiSummarySection> = emptyList(),
    val available: Boolean = false,
)

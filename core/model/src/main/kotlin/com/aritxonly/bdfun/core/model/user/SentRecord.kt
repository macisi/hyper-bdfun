package com.aritxonly.bdfun.core.model.user

data class SentRecord(
    val id: Long,
    /** "comment" 或 "danmaku" */
    val kind: String,
    val text: String,
    val bvid: String,
    val title: String,
    /** 弹幕在视频里的时间点（毫秒）；评论为 0。 */
    val videoTimeMs: Long,
    /** 发送时间（毫秒时间戳）。 */
    val sentAt: Long,
    /** 评论的 rpid；弹幕与旧记录为 0，点击旧记录时无法精确定位。 */
    val rpid: Long = 0L,
    /** 楼中楼回复所属根评论 rpid；一级评论为 0。 */
    val root: Long = 0L,
) {
    /** 跳转定位用的根评论：楼中楼用 root，一级评论用自身 rpid。 */
    val commentRootRpid: Long get() = if (kind == "comment") root.takeIf { it > 0L } ?: rpid else 0L
    /** 跳转定位用的目标评论 rpid。 */
    val commentTargetRpid: Long get() = if (kind == "comment") rpid else 0L
}

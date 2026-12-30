package com.aritxonly.bdfun.feature.comment.application

import com.aritxonly.bdfun.core.model.comment.CommentExtras
import com.aritxonly.bdfun.core.model.comment.CommentItem
import com.aritxonly.bdfun.core.model.comment.CommentMention
import com.aritxonly.bdfun.core.model.user.UserProfile

/**
 * 本地乐观评论/回复的唯一构造点。
 *
 * 主评论区和楼中楼在发送成功后都要先显示一条本地条目；字段一旦两边各写一份，
 * 迟早会出现头像、父级或 rpid 兜底规则不一致，所以统一放在这里。
 */
internal fun localCommentItem(
    rpid: Long,
    text: String,
    profile: UserProfile?,
    oid: Long,
    root: Long,
    parent: Long,
    nowMs: Long,
    /** 回复楼里某人时，本地条目也要带上提及，否则刚发出去的 @ 点不开。 */
    mentions: List<CommentMention> = emptyList(),
    /** 发送时已上传的附图载荷；本地条目不带图的话，要手动刷新才看得到刚发的图（issue #353）。 */
    picturesPayload: String? = null,
): CommentItem = CommentItem(
    rpid = if (rpid > 0) rpid else nowMs,
    uname = profile?.name ?: "我",
    avatar = profile?.face.orEmpty(),
    message = text,
    like = 0,
    ctime = nowMs / 1000,
    level = profile?.level ?: 0,
    replyCount = 0,
    isUp = false,
    isTop = false,
    extras = CommentExtras(
        mid = profile?.mid ?: 0L,
        oid = oid,
        root = root,
        parent = parent,
        mentions = mentions,
        pictures = localCommentPictures(picturesPayload),
    ),
)

/**
 * 从发送载荷里取回附图地址，供本地乐观条目直接显示。
 *
 * 载荷是上传入口编码的 JSON 数组（每项含 img_src）；这里只提取地址，
 * 解析失败就当无图，绝不能因为本地投影把已发送成功的评论弄丢。
 */
internal fun localCommentPictures(picturesPayload: String?): List<String> {
    if (picturesPayload.isNullOrBlank()) return emptyList()
    return Regex(""""(?:img_src|url)"\s*:\s*"((?:\\.|[^"\\])*)"""")
        .findAll(picturesPayload)
        .map { it.groupValues[1].replace("\\/", "/").replace("\\u0026", "&") }
        .filter { it.isNotBlank() }
        .distinct()
        .toList()
}

/** 本地回复追加在已有预览之后，重复 rpid 只显示一次。 */
internal fun mergePreviewReplies(
    server: List<CommentItem>,
    local: List<CommentItem>,
): List<CommentItem> = (server + local).distinctBy { it.rpid }

/**
 * 楼中楼展示顺序：服务端回复保持原顺序，本地刚发出的回复插到它回复的那条下面。
 * 回复根评论时父级不在回复列表里，追加到列表末尾。
 */
internal fun mergeThreadReplies(
    server: List<CommentItem>,
    local: List<CommentItem>,
    deleted: Set<Long>,
): List<CommentItem> {
    if (local.isEmpty()) return if (deleted.isEmpty()) server else server.filterNot { it.rpid in deleted }
    val localIds = local.mapTo(HashSet()) { it.rpid }
    val merged = server.filterNot { it.rpid in deleted || it.rpid in localIds }.toMutableList()
    local.filterNot { it.rpid in deleted }.forEach { reply ->
        if (merged.any { it.rpid == reply.rpid }) return@forEach
        val parentIndex = merged.indexOfFirst { it.rpid == reply.parent }
        if (parentIndex >= 0) merged.add(parentIndex + 1, reply) else merged.add(reply)
    }
    return merged
}

/** 接口按时间返回，热度仅对目前加载的回复按点赞数排序。 */
internal fun orderThreadReplies(server: List<CommentItem>, sortHot: Boolean): List<CommentItem> =
    if (sortHot) server.sortedByDescending { it.like } else server

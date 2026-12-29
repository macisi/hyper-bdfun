package com.aritxonly.bdfun.infra.bili.mapper

import com.aritxonly.bdfun.core.model.user.*
import com.aritxonly.bdfun.core.model.video.*
import com.aritxonly.bdfun.core.model.feed.*
import com.aritxonly.bdfun.infra.bili.biliImage as image
import com.aritxonly.bdfun.infra.bili.biliAvatar as avatar
import com.aritxonly.bdfun.infra.bili.parseBiliDurationText as parseDurationText
import org.json.JSONObject

internal fun mapAppSubmissions(data: JSONObject, mid: Long): List<VideoItem> {
    val rows = data.optJSONArray("item")
    if (rows == null) {
        check(data.optInt("count", -1) == 0) { "投稿列表未返回" }
        return emptyList()
    }
    return rows.objects().mapIndexedNotNull { index, item ->
        val aid = item.l("param")
        val bvid = item.s("bvid").ifBlank { com.aritxonly.bdfun.infra.bili.biliAidToBvid(aid) }
        if (aid <= 0 || bvid.isBlank()) return@mapIndexedNotNull null
        val duration = item.optInt("duration")
        val fraction = item.optJSONObject("history")?.let { history ->
            val position = history.optLong("progress", 0)
            val total = history.optLong("duration").takeIf { it > 0 } ?: duration.toLong()
            when {
                position == -1L -> 1f
                position > 0 && total > 0 -> (position.toFloat() / total).coerceIn(0f, 1f)
                else -> null
            }
        }
        VideoItem(
            bvid, aid, item.s("title"), image(item.s("cover"), 480), item.s("author"), "",
            mid, item.l("play"), item.l("danmaku"), duration, item.l("ctime"),
            VideoItemExtras(
                cid = item.l("first_cid"),
                isCharge = item.hasChargeBadge(),
                submission = VideoSubmission(fraction, index == rows.length() - 1 && !data.optBoolean("has_next", true)),
            ),
        )
    }
}

internal fun mapSpaceVideo(item: JSONObject, cleanHtml: (String) -> String): VideoItem? {
    val bvid = item.s("bvid")
    if (bvid.isBlank()) return null
    return VideoItem(
        bvid = bvid,
        aid = item.l("aid"),
        title = cleanHtml(item.s("title")),
        cover = image(item.s("pic"), 480),
        ownerName = item.s("author"),
        ownerFace = "",
        ownerMid = item.l("mid"),
        play = item.l("play"),
        danmaku = item.l("video_review"),
        duration = parseDurationText(item.s("length")),
        pubdate = item.l("created"),
        extras = VideoItemExtras(
            cid = item.l("cid"),
            isCharge = item.hasChargeBadge(),
        ),
    )
}


internal fun mapSpaceVideos(data: JSONObject, parseVideo: (JSONObject) -> VideoItem?): List<VideoItem> =
    data.optJSONObject("list")?.optJSONArray("vlist").objects().mapNotNull(parseVideo)

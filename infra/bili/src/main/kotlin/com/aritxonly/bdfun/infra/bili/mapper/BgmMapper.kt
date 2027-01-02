package com.aritxonly.bdfun.infra.bili.mapper

import com.aritxonly.bdfun.core.model.music.BgmCommentRef
import com.aritxonly.bdfun.core.model.music.BgmDetail
import com.aritxonly.bdfun.core.model.music.BgmFlowAttr
import com.aritxonly.bdfun.core.model.music.BgmHeatPoint
import com.aritxonly.bdfun.core.model.music.BgmMvRef
import com.aritxonly.bdfun.core.model.music.BgmRecommendVideo
import com.aritxonly.bdfun.core.model.music.BgmStats
import com.aritxonly.bdfun.core.model.music.BgmTrackSummary
import com.aritxonly.bdfun.infra.bili.biliAidToBvid
import com.aritxonly.bdfun.infra.bili.biliAvatar
import com.aritxonly.bdfun.infra.bili.biliImage
import org.json.JSONArray
import org.json.JSONObject

/** 解析 `/x/copyright-music-publicity/bgm/multiple/music` 的 `data.list`。 */
internal fun mapBgmTrackList(data: JSONObject?): List<BgmTrackSummary> {
    val array = data?.optJSONArray("list") ?: return emptyList()
    return buildList {
        for (i in 0 until array.length()) {
            val item = array.optJSONObject(i) ?: continue
            val musicId = item.s("music_id").trim()
            if (musicId.isEmpty()) continue
            val title = item.s("music_title").trim().ifBlank { musicId }
            add(
                BgmTrackSummary(
                    musicId = musicId,
                    title = title,
                    artist = item.s("actor").trim(),
                    coverUrl = biliAvatar(item.s("cover_url"), 240),
                ),
            )
        }
    }
}

/** 解析 `/x/copyright-music-publicity/bgm/detail` 的 `data`。 */
internal fun mapBgmDetail(musicId: String, data: JSONObject?): BgmDetail {
    if (data == null) return BgmDetail(musicId = musicId, title = musicId)
    val heatObj = data.optJSONObject("hot_song_heat")
    val heatPoints = mapBgmHeatTrend(heatObj?.optJSONArray("song_heat"))
    val hotScore = data.optLong("music_hot", 0L).takeIf { it > 0L }
        ?: heatObj?.optLong("last_heat", 0L) ?: 0L
    val artist = data.s("origin_artist").trim()
        .ifBlank { data.s("origin_artist_list").trim() }
        .ifBlank { joinArtistNames(data.optJSONArray("artists_list")) }
    val rawCover = data.s("mv_cover").ifBlank { data.s("cover_url") }.ifBlank { data.s("album_cover") }
    val mvAid = data.optLong("mv_aid", 0L)
    val mvBvid = data.s("mv_bvid").trim().ifBlank { if (mvAid > 0L) biliAidToBvid(mvAid) else "" }
    return BgmDetail(
        musicId = musicId,
        title = data.s("music_title").trim().ifBlank { musicId },
        artist = artist,
        album = data.s("album").trim(),
        coverUrl = biliAvatar(rawCover, 360),
        bgColorHex = data.s("bg_color").trim(),
        publishDate = data.s("music_publish").trim(),
        stats = BgmStats(
            wishCount = data.optLong("wish_count", 0L).coerceAtLeast(0L),
            wishListen = data.optBoolean("wish_listen", false),
            shareCount = data.optLong("music_shares", 0L).coerceAtLeast(0L),
            listenPv = data.optLong("listen_pv", 0L).coerceAtLeast(0L),
            hotScore = hotScore.coerceAtLeast(0L),
            relationCount = data.optLong("music_relation", 0L).coerceAtLeast(0L),
            musicRank = data.s("music_rank").trim(),
            recreationRank = data.s("recreation_rank").trim(),
        ),
        mv = BgmMvRef(bvid = mvBvid, aid = mvAid, cid = data.optLong("mv_cid", 0L)),
        heatTrend = heatPoints,
        comment = mapBgmCommentRef(data.optJSONObject("music_comment")),
        flowAttr = data.optJSONObject("flow_attr").let { attr ->
            BgmFlowAttr(
                allowComment = attr?.optBoolean("no_comment", false) != true,
                allowShare = attr?.optBoolean("no_share", false) != true,
            )
        },
    )
}

private fun mapBgmCommentRef(obj: JSONObject?): BgmCommentRef {
    if (obj == null) return BgmCommentRef()
    val oid = obj.optLong("oid", 0L)
    val type = obj.optInt("page_type", 0)
    val enabled = obj.optInt("state", 0) == 1 && oid > 0L && type > 0
    return BgmCommentRef(
        enabled = enabled,
        count = obj.optLong("nums", 0L).coerceAtLeast(0L),
        oid = oid,
        type = type,
    )
}

private fun joinArtistNames(array: JSONArray?): String {
    if (array == null) return ""
    return buildList {
        for (i in 0 until array.length()) {
            val name = array.optJSONObject(i)?.s("name")?.trim().orEmpty()
            if (name.isNotEmpty() && name !in this) add(name)
        }
    }.joinToString(" / ")
}

private fun mapBgmHeatTrend(array: JSONArray?): List<BgmHeatPoint> {
    if (array == null) return emptyList()
    return buildList {
        for (i in 0 until array.length()) {
            val item = array.optJSONObject(i) ?: continue
            val date = item.optLong("date", 0L)
            if (date <= 0L) continue
            add(BgmHeatPoint(dateSeconds = date, heat = item.optLong("heat", 0L).coerceAtLeast(0L)))
        }
    }.sortedBy { it.dateSeconds }
}

/** 解析 `/x/copyright-music-publicity/bgm/recommend_list` 的 `data.list`。 */
internal fun mapBgmRecommendVideos(data: JSONObject?): List<BgmRecommendVideo> {
    val array = data?.optJSONArray("list") ?: return emptyList()
    return buildList {
        for (i in 0 until array.length()) {
            val item = array.optJSONObject(i) ?: continue
            val aid = item.optLong("aid", 0L)
            val bvid = item.s("bvid").trim().ifBlank { if (aid > 0L) biliAidToBvid(aid) else "" }
            if (bvid.isEmpty()) continue
            val badge = item.s("label").trim().ifBlank {
                item.optJSONArray("label_list")?.optJSONObject(0)?.s("name")?.trim().orEmpty()
            }
            val coverMark = item.optJSONObject("cover_mark")?.s("name")?.trim().orEmpty()
            add(
                BgmRecommendVideo(
                    aid = aid,
                    bvid = bvid,
                    cid = item.optLong("cid", 0L),
                    title = item.s("title").trim(),
                    cover = biliImage(item.s("cover"), 672),
                    ownerMid = item.optLong("mid", 0L),
                    ownerName = item.s("up_nick_name").trim(),
                    play = item.optLong("play", 0L).coerceAtLeast(0L),
                    danmaku = item.optLong("danmu", 0L).coerceAtLeast(0L),
                    duration = item.optInt("duration", 0).coerceAtLeast(0),
                    badgeLabel = badge,
                    coverMark = coverMark,
                ),
            )
        }
    }
}

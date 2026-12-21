package com.aritxonly.bdfun.widget

import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

internal data class LiveFollowerWidgetEntry(
    val roomId: Long,
    val mid: Long,
    val name: String,
    val title: String,
)

internal data class ResumeWidgetEntry(
    val bvid: String,
    val aid: Long,
    val title: String,
    val author: String,
    val progressSec: Int,
    val durationSec: Int,
    val isWatchLater: Boolean,
)

internal data class SpecialUpWidgetConfig(
    val widgetId: Int,
    val mid: Long,
    val name: String,
    val face: String = "",
)

internal data class SpecialUpSnapshot(
    val mid: Long,
    val name: String,
    val latestBvid: String = "",
    val latestAid: Long = 0L,
    val latestTitle: String = "",
    val latestPubDate: Long = 0L,
    val seenBvid: String = "",
    val liveRoomId: Long = 0L,
    val liveTitle: String = "",
    val updatedAtMs: Long = 0L,
    val faceUrl: String = "",
    val latestCoverUrl: String = "",
) {
    val hasUnreadUpdate: Boolean
        get() = latestBvid.isNotBlank() && latestBvid != seenBvid

    val isLive: Boolean
        get() = liveRoomId > 0L
}

internal object WidgetModelCodec {
    fun encodeLiveEntries(items: List<LiveFollowerWidgetEntry>): String {
        val array = JSONArray()
        items.forEach { item ->
            array.put(
                JSONObject().apply {
                    put("roomId", item.roomId)
                    put("mid", item.mid)
                    put("name", item.name)
                    put("title", item.title)
                },
            )
        }
        return array.toString()
    }

    fun decodeLiveEntries(raw: String?): List<LiveFollowerWidgetEntry> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            buildList(array.length()) {
                for (i in 0 until array.length()) {
                    val obj = array.optJSONObject(i) ?: continue
                    val roomId = obj.optLong("roomId", 0L)
                    if (roomId <= 0L) continue
                    add(
                        LiveFollowerWidgetEntry(
                            roomId = roomId,
                            mid = obj.optLong("mid", 0L),
                            name = obj.optString("name", ""),
                            title = obj.optString("title", ""),
                        ),
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    fun encodeResumeEntries(items: List<ResumeWidgetEntry>): String {
        val array = JSONArray()
        items.forEach { item ->
            array.put(
                JSONObject().apply {
                    put("bvid", item.bvid)
                    put("aid", item.aid)
                    put("title", item.title)
                    put("author", item.author)
                    put("progressSec", item.progressSec)
                    put("durationSec", item.durationSec)
                    put("isWatchLater", item.isWatchLater)
                },
            )
        }
        return array.toString()
    }

    fun decodeResumeEntries(raw: String?): List<ResumeWidgetEntry> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            buildList(array.length()) {
                for (i in 0 until array.length()) {
                    val obj = array.optJSONObject(i) ?: continue
                    val bvid = obj.optString("bvid", "")
                    val aid = obj.optLong("aid", 0L)
                    if (bvid.isBlank() && aid <= 0L) continue
                    add(
                        ResumeWidgetEntry(
                            bvid = bvid,
                            aid = aid,
                            title = obj.optString("title", ""),
                            author = obj.optString("author", ""),
                            progressSec = obj.optInt("progressSec", 0),
                            durationSec = obj.optInt("durationSec", 0),
                            isWatchLater = obj.optBoolean("isWatchLater", false),
                        ),
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    fun encodeSpecialUpConfig(config: SpecialUpWidgetConfig): String =
        JSONObject().apply {
            put("widgetId", config.widgetId)
            put("mid", config.mid)
            put("name", config.name)
            put("face", config.face)
        }.toString()

    fun decodeSpecialUpConfig(raw: String?): SpecialUpWidgetConfig? {
        if (raw.isNullOrBlank()) return null
        return runCatching {
            val obj = JSONObject(raw)
            val mid = obj.optLong("mid", 0L)
            if (mid <= 0L) return null
            SpecialUpWidgetConfig(
                widgetId = obj.optInt("widgetId", 0),
                mid = mid,
                name = obj.optString("name", ""),
                face = obj.optString("face", ""),
            )
        }.getOrNull()
    }

    fun encodeSpecialUpSnapshot(snapshot: SpecialUpSnapshot): String =
        JSONObject().apply {
            put("mid", snapshot.mid)
            put("name", snapshot.name)
            put("latestBvid", snapshot.latestBvid)
            put("latestAid", snapshot.latestAid)
            put("latestTitle", snapshot.latestTitle)
            put("latestPubDate", snapshot.latestPubDate)
            put("seenBvid", snapshot.seenBvid)
            put("liveRoomId", snapshot.liveRoomId)
            put("liveTitle", snapshot.liveTitle)
            put("updatedAtMs", snapshot.updatedAtMs)
            put("faceUrl", snapshot.faceUrl)
            put("latestCoverUrl", snapshot.latestCoverUrl)
        }.toString()

    fun decodeSpecialUpSnapshot(raw: String?): SpecialUpSnapshot? {
        if (raw.isNullOrBlank()) return null
        return runCatching {
            val obj = JSONObject(raw)
            val mid = obj.optLong("mid", 0L)
            if (mid <= 0L) return null
            SpecialUpSnapshot(
                mid = mid,
                name = obj.optString("name", ""),
                latestBvid = obj.optString("latestBvid", ""),
                latestAid = obj.optLong("latestAid", 0L),
                latestTitle = obj.optString("latestTitle", ""),
                latestPubDate = obj.optLong("latestPubDate", 0L),
                seenBvid = obj.optString("seenBvid", ""),
                liveRoomId = obj.optLong("liveRoomId", 0L),
                liveTitle = obj.optString("liveTitle", ""),
                updatedAtMs = obj.optLong("updatedAtMs", 0L),
                faceUrl = obj.optString("faceUrl", ""),
                latestCoverUrl = obj.optString("latestCoverUrl", ""),
            )
        }.getOrNull()
    }
}

internal fun formatWidgetTime(epochMs: Long): String {
    if (epochMs <= 0L) return "未刷新"
    return SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(epochMs))
}

internal fun formatResumeSubtitle(entry: ResumeWidgetEntry): String {
    val author = entry.author.ifBlank { "UP 主" }
    if (entry.isWatchLater && entry.progressSec <= 0) return "$author · 稍后再看"
    if (entry.progressSec <= 0) return author
    val min = entry.progressSec / 60
    val sec = entry.progressSec % 60
    val tag = if (entry.isWatchLater) "稍后再看 · 已看" else "已看"
    return "$author · $tag %02d:%02d".format(Locale.US, min, sec)
}

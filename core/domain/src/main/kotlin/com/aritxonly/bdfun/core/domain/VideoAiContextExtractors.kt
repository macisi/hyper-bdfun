package com.aritxonly.bdfun.core.domain

import com.aritxonly.bdfun.core.model.comment.CommentItem
import com.aritxonly.bdfun.core.model.video.DanmakuItem
import com.aritxonly.bdfun.core.model.video.SubtitleCue
import com.aritxonly.bdfun.core.model.video.VideoAiSummary
import com.aritxonly.bdfun.core.model.video.VideoChapter
import com.aritxonly.bdfun.core.model.video.VideoDetail
import java.time.Instant

private const val MAX_ASSIST_JSON_CHARS = 3_500

data class DanmakuPeak(
    val timestampMs: Long,
    val totalCount: Int,
    val samples: List<String>,
)

fun compressSubtitleCues(
    cues: List<SubtitleCue>,
    chapters: List<VideoChapter> = emptyList(),
    anchorIntervalSec: Int = 30,
): String {
    val cleaned = cues.mapNotNull { cue ->
        val normalized = normalizeAiLine(cue.text)
        if (normalized.isEmpty()) null else cue.copy(text = normalized)
    }.sortedBy { it.fromMs }
    if (cleaned.isEmpty()) return ""
    val sortedChapters = chapters.filter { it.endMs > it.startMs }.sortedBy { it.startMs }
    if (sortedChapters.isNotEmpty()) {
        return compressCuesWithChapters(cleaned, sortedChapters, anchorIntervalSec.coerceAtLeast(10))
    }
    return compressCueGroup(cleaned, anchorIntervalSec.coerceAtLeast(10))
}

private fun compressCuesWithChapters(
    cues: List<SubtitleCue>,
    chapters: List<VideoChapter>,
    anchorIntervalSec: Int,
): String {
    val used = BooleanArray(cues.size)
    val sections = buildList {
        chapters.forEach { chapter ->
            val group = cues.withIndex().filter { (idx, cue) ->
                !used[idx] && cue.fromMs >= chapter.startMs && cue.fromMs < chapter.endMs
            }
            if (group.isNotEmpty()) {
                group.forEach { used[it.index] = true }
                val header = "### [${formatAiTimestampMs(chapter.startMs)}] ${chapter.title}"
                add("$header\n${compressCueGroup(group.map { it.value }, anchorIntervalSec)}")
            }
        }
        val remaining = cues.withIndex().filter { !used[it.index] }.map { it.value }
        if (remaining.isNotEmpty()) {
            if (isNotEmpty()) add("### 补充片段\n${compressCueGroup(remaining, anchorIntervalSec)}")
            else add(compressCueGroup(remaining, anchorIntervalSec))
        }
    }
    return sections.joinToString("\n\n")
}

private fun compressCueGroup(cues: List<SubtitleCue>, anchorIntervalSec: Int): String {
    val intervalMs = anchorIntervalSec * 1000L
    val lines = ArrayList<String>()
    var chunkAnchorMs = -1L
    val buffer = StringBuilder()
    fun flush() {
        if (buffer.isNotEmpty() && chunkAnchorMs >= 0L) {
            lines.add("[${formatAiTimestampMs(chunkAnchorMs)}] ${buffer.toString().trim()}")
            buffer.clear()
        }
    }
    for (cue in cues) {
        val elapsed = cue.fromMs - chunkAnchorMs
        if (chunkAnchorMs < 0L || elapsed >= intervalMs || buffer.length + cue.text.length >= 250) {
            flush()
            chunkAnchorMs = cue.fromMs
        }
        if (buffer.isNotEmpty()) buffer.append(' ')
        buffer.append(cue.text)
    }
    flush()
    return lines.joinToString("\n")
}

fun extractTopCommentsForAi(comments: List<CommentItem>, maxCount: Int = 6): List<CommentItem> {
    if (comments.isEmpty() || maxCount <= 0) return emptyList()
    return comments.asSequence()
        .map { it to normalizeAiLine(it.message) }
        .filter { (item, text) ->
            item.isTop || item.isUp || (text.length >= 6 && !isLowInfoPhrase(text))
        }
        .sortedWith(
            compareByDescending<Pair<CommentItem, String>> { it.first.isTop }
                .thenByDescending { it.first.isUp }
                .thenByDescending { it.first.like },
        )
        .distinctBy { it.second }
        .take(maxCount)
        .map { (item, text) ->
            item.copy(message = if (text.length > 280) text.take(279) + "…" else text)
        }
        .toList()
}

fun extractDanmakuPeaks(
    danmaku: List<DanmakuItem>,
    bucketSec: Int = 15,
    maxPeaks: Int = 4,
): List<DanmakuPeak> {
    if (danmaku.isEmpty() || maxPeaks <= 0) return emptyList()
    val bucketMs = bucketSec.coerceAtLeast(5) * 1000L
    return danmaku.groupBy { (it.timeMs.coerceAtLeast(0L) / bucketMs) }
        .entries
        .mapNotNull { (bucket, items) ->
            if (items.size < 3) return@mapNotNull null
            val samples = items.asSequence()
                .map { normalizeAiLine(it.text) }
                .filter { it.length >= 4 && !isLowInfoPhrase(it) }
                .groupingBy { it }
                .eachCount()
                .entries
                .sortedByDescending { it.value }
                .take(3)
                .map { it.key }
            if (samples.isEmpty()) return@mapNotNull null
            DanmakuPeak(
                timestampMs = bucket * bucketMs,
                totalCount = items.size,
                samples = samples,
            )
        }
        .sortedByDescending { it.totalCount }
        .take(maxPeaks)
        .sortedBy { it.timestampMs }
}

fun buildVideoAssistStructuredData(
    detail: VideoDetail,
    positionMs: Long,
    chapters: List<VideoChapter> = emptyList(),
    aiSummary: VideoAiSummary? = null,
): String {
    val bvid = detail.bvid.trim()
    val url = if (bvid.isNotEmpty()) "https://www.bilibili.com/video/$bvid" else ""
    val chapterPreview = chapters.sortedBy { it.startMs }.take(8).joinToString(",") { ch ->
        """{"@type":"Clip","name":"${escapeJson(ch.title)}","startOffset":${(ch.startMs / 1000L).coerceAtLeast(0L)}}"""
    }
    val summaryText = aiSummary?.takeIf { it.available }?.summary.orEmpty()
        .ifBlank { detail.desc }
        .replace('\n', ' ')
        .trim()
        .take(500)
    val json = buildString {
        append("""{"@context":"https://schema.org","@type":"VideoObject",""")
        append(""""name":"${escapeJson(detail.title)}",""")
        append(""""author":{"@type":"Person","name":"${escapeJson(detail.ownerName)}"},""")
        if (url.isNotEmpty()) append(""""url":"${escapeJson(url)}",""")
        if (detail.tname.isNotBlank()) append(""""genre":"${escapeJson(detail.tname)}",""")
        if (detail.pubdate > 0L) append(""""uploadDate":"${PUBLISH_DATE_FORMATTER.format(Instant.ofEpochSecond(detail.pubdate))}",""")
        append(""""duration":"PT${detail.duration.coerceAtLeast(0)}S",""")
        append(""""startOffset":${(positionMs.coerceAtLeast(0L) / 1000L)}""")
        if (summaryText.isNotBlank()) append(""","abstract":"${escapeJson(summaryText)}"""")
        if (chapterPreview.isNotEmpty()) append(""","hasPart":[$chapterPreview]""")
        append("}")
    }
    return if (json.length <= MAX_ASSIST_JSON_CHARS) json else {
        """{"@context":"https://schema.org","@type":"VideoObject","name":"${escapeJson(detail.title.take(120))}","url":"${escapeJson(url)}","startOffset":${(positionMs.coerceAtLeast(0L) / 1000L)}}"""
    }
}

private fun normalizeAiLine(raw: String): String =
    raw.replace(Regex("""\s+"""), " ").trim()

private fun isLowInfoPhrase(text: String): Boolean {
    val stripped = text.lowercase().replace(Regex("""[\s!！?？~～.。,，、]+"""), "")
    if (stripped.isEmpty()) return true
    if (stripped.all { it == '哈' || it == '6' || it == 'w' || it == 'a' }) return true
    return stripped in setOf("前方高能", "高能预警", "awsl", "哈哈哈", "2333", "打卡", "来了", "前排", "好耶")
}

private fun escapeJson(value: String): String = buildString(value.length + 8) {
    value.forEach { ch ->
        when (ch) {
            '\\' -> append("\\\\")
            '"' -> append("\\\"")
            '\n' -> append("\\n")
            '\r' -> append("\\r")
            '\t' -> append("\\t")
            else -> if (ch.code < 0x20) append("\\u%04x".format(ch.code)) else append(ch)
        }
    }
}

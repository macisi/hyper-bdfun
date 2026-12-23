package com.aritxonly.bdfun.core.domain

import com.aritxonly.bdfun.core.common.formatDuration
import com.aritxonly.bdfun.core.model.comment.CommentItem
import com.aritxonly.bdfun.core.model.video.DanmakuItem
import com.aritxonly.bdfun.core.model.video.SubtitleCue
import com.aritxonly.bdfun.core.model.video.VideoAiSummary
import com.aritxonly.bdfun.core.model.video.VideoChapter
import com.aritxonly.bdfun.core.model.video.VideoDetail
import com.aritxonly.bdfun.core.model.video.VideoTag
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

internal val PUBLISH_DATE_FORMATTER: DateTimeFormatter =
    DateTimeFormatter.ofPattern("yyyy-MM-dd").withZone(ZoneOffset.ofHours(8))

data class VideoAiContextOptions(
    val includeComments: Boolean = true,
    val includeDanmakuPeaks: Boolean = false,
    val includeCurrentProgress: Boolean = true,
    val includePromptHeader: Boolean = true,
    val maxChars: Int = 10_000,
)

data class VideoAiContextInput(
    val detail: VideoDetail,
    val currentCid: Long,
    val positionMs: Long = 0L,
    val tags: List<VideoTag> = emptyList(),
    val chapters: List<VideoChapter> = emptyList(),
    val aiSummary: VideoAiSummary? = null,
    val subtitles: List<SubtitleCue> = emptyList(),
    val subtitleLanguage: String = "",
    val topComments: List<CommentItem> = emptyList(),
    val danmaku: List<DanmakuItem> = emptyList(),
)

data class VideoAiContextBundle(
    val plainText: String,
    val markdown: String,
    val fileName: String,
    val subtitleCount: Int,
    val commentCount: Int,
    val danmakuPeakCount: Int,
    val truncated: Boolean,
)

fun formatAiTimestampMs(ms: Long): String =
    formatAiTimestampSec((ms.coerceAtLeast(0L) / 1000L).toInt().toLong())

fun formatAiTimestampSec(sec: Long): String {
    val safe = sec.coerceAtLeast(0L)
    val h = safe / 3600L
    val m = (safe % 3600L) / 60L
    val s = safe % 60L
    return if (h > 0L) "%d:%02d:%02d".format(h, m, s) else "%02d:%02d".format(m, s)
}

fun buildVideoAiContext(
    input: VideoAiContextInput,
    options: VideoAiContextOptions = VideoAiContextOptions(),
): VideoAiContextBundle {
    val selectedComments = if (options.includeComments) extractTopCommentsForAi(input.topComments) else emptyList()
    val peaks = if (options.includeDanmakuPeaks) extractDanmakuPeaks(input.danmaku) else emptyList()
    val compressedTranscript = compressSubtitleCues(input.subtitles, input.chapters)
    val metaHeader = buildMetadataMarkdown(input, options)
    val supplement = buildSupplementMarkdown(input, selectedComments, peaks)
    val transcriptSection = buildTranscriptMarkdown(input, compressedTranscript)
    val fullBody = listOf(metaHeader, supplement, transcriptSection)
        .filter { it.isNotBlank() }
        .joinToString("\n\n")
    val safeName = sanitizeAiFileStem(input.detail.bvid.ifBlank { "video_${input.detail.aid}" })
    val promptPrefix = if (options.includePromptHeader) {
        "请结合以下 B 站视频信息、官方大纲、观众补充与带时间戳字幕，总结核心观点、关键结论，并标出最值得观看的时间节点：\n\n"
    } else ""
    val (plainBody, truncated) = fitPlainTextToBudget(
        metaHeader = metaHeader,
        supplement = supplement,
        transcript = compressedTranscript,
        input = input,
        maxBodyChars = (options.maxChars - promptPrefix.length).coerceAtLeast(1_200),
    )
    return VideoAiContextBundle(
        plainText = promptPrefix + plainBody,
        markdown = fullBody,
        fileName = "${safeName}_ai_context.md",
        subtitleCount = input.subtitles.size,
        commentCount = selectedComments.size,
        danmakuPeakCount = peaks.size,
        truncated = truncated,
    )
}

private fun buildMetadataMarkdown(input: VideoAiContextInput, options: VideoAiContextOptions): String {
    val d = input.detail
    val bvid = d.bvid.trim()
    val lines = ArrayList<String>()
    lines.add("# ${d.title}")
    val copyrightLabel = when (d.copyright) {
        1 -> "原创"
        2 -> "转载"
        else -> "未知"
    }
    val dateText = if (d.pubdate > 0L) PUBLISH_DATE_FORMATTER.format(Instant.ofEpochSecond(d.pubdate)) else "未知"
    val sign = d.ownerSign.replace('\n', ' ').trim().take(80)
    val upText = if (sign.isNotBlank()) "${d.ownerName}（$sign）" else d.ownerName
    lines.add("- **UP 主**：$upText")
    lines.add("- **信息**：$copyrightLabel · ${d.tname.ifBlank { "未分区" }} · $dateText · 时长 ${formatDuration(d.duration)}")
    if (bvid.isNotEmpty()) lines.add("- **原链接**：https://www.bilibili.com/video/$bvid")
    appendPartOrSeasonLine(d, input.currentCid, lines)
    if (input.tags.isNotEmpty()) {
        val tagText = input.tags.take(12).joinToString("、") { tag ->
            when (tag.type) {
                "bgm" -> "♫ ${tag.name.removePrefix("发现")}"
                "topic" -> "#${tag.name}"
                else -> tag.name
            }
        }
        lines.add("- **标签**：$tagText")
    }
    if (options.includeCurrentProgress) {
        val chapterName = input.chapters.firstOrNull { input.positionMs in it.startMs..it.endMs }?.title
        val progressSuffix = if (!chapterName.isNullOrBlank()) "（当前章节：$chapterName）" else ""
        lines.add("- **当前观看进度**：${formatAiTimestampMs(input.positionMs)}$progressSuffix")
    }
    val cleanDesc = d.desc.trim().take(600)
    if (cleanDesc.isNotBlank()) lines.add("- **简介**：${cleanDesc.replace('\n', ' ')}")
    return lines.joinToString("\n")
}

private fun appendPartOrSeasonLine(detail: VideoDetail, currentCid: Long, lines: MutableList<String>) {
    if (detail.pages.size > 1) {
        val idx = detail.pages.indexOfFirst { it.cid == currentCid }.takeIf { it >= 0 } ?: 0
        val title = detail.pages.getOrNull(idx)?.part.orEmpty()
        lines.add("- **分 P**：第 ${idx + 1}/${detail.pages.size} P（$title）")
    } else if (detail.seasonTitle.isNotBlank() && detail.episodes.isNotEmpty()) {
        val idx = detail.episodes.indexOfFirst { it.cid == currentCid || it.bvid == detail.bvid }
        val suffix = if (idx >= 0) "（第 ${idx + 1}/${detail.episodes.size} 集）" else ""
        lines.add("- **所属合集**：${detail.seasonTitle}$suffix")
    }
}

private fun buildSupplementMarkdown(
    input: VideoAiContextInput,
    comments: List<CommentItem>,
    peaks: List<DanmakuPeak>,
): String {
    val blocks = ArrayList<String>()
    val summary = input.aiSummary?.takeIf { it.available }
    if (summary != null) {
        val sb = StringBuilder("## B 站官方 AI 总结")
        if (summary.summary.isNotBlank()) sb.append("\n${summary.summary.trim()}")
        summary.sections.forEach { sec ->
            sb.append("\n- [${formatAiTimestampSec(sec.timestampSec)}] **${sec.title}**")
            sec.parts.forEach { part ->
                sb.append("\n  - [${formatAiTimestampSec(part.timestampSec)}] ${part.content}")
            }
        }
        blocks.add(sb.toString())
    } else if (input.chapters.isNotEmpty()) {
        val list = input.chapters.sortedBy { it.startMs }
            .joinToString("\n") { "- [${formatAiTimestampMs(it.startMs)}] ${it.title}" }
        blocks.add("## 视频章节看点\n$list")
    }
    if (comments.isNotEmpty()) {
        val list = comments.joinToString("\n") { c ->
            val tag = buildString {
                if (c.isTop) append("[置顶]")
                if (c.isUp) append("[UP主]")
            }.ifBlank { "[热评 ${c.like}赞]" }
            "- $tag ${c.uname}：${c.message}"
        }
        blocks.add("## 评论区补充与热评\n$list")
    }
    if (peaks.isNotEmpty()) {
        val list = peaks.joinToString("\n") { p ->
            "- [${formatAiTimestampMs(p.timestampMs)} · ${p.totalCount}条弹幕] ${p.samples.joinToString(" / ")}"
        }
        blocks.add("## 高能弹幕时间点\n$list")
    }
    return blocks.joinToString("\n\n")
}

private fun buildTranscriptMarkdown(input: VideoAiContextInput, compressed: String): String {
    val lang = input.subtitleLanguage.ifBlank { "默认轨道" }
    return if (compressed.isNotBlank()) {
        "## 视频字幕文本（$lang）\n$compressed"
    } else {
        "## 视频字幕文本\n当前视频暂无可用字幕（可能未发布字幕或为纯画面/纯音乐内容），请主要依据简介、章节与评论区补充进行总结。"
    }
}

private fun fitPlainTextToBudget(
    metaHeader: String,
    supplement: String,
    transcript: String,
    input: VideoAiContextInput,
    maxBodyChars: Int,
): Pair<String, Boolean> {
    val transcriptBlock = buildTranscriptMarkdown(input, transcript)
    val full = listOf(metaHeader, supplement, transcriptBlock).filter { it.isNotBlank() }.joinToString("\n\n")
    if (full.length <= maxBodyChars || transcript.isBlank()) {
        return full.take(maxBodyChars) to (full.length > maxBodyChars)
    }
    val prefix = listOf(metaHeader, supplement).filter { it.isNotBlank() }.joinToString("\n\n")
    val headerReserve = prefix.length + 120
    val budgetForTranscript = (maxBodyChars - headerReserve).coerceAtLeast(400)
    val excerpt = excerptTranscriptAroundProgress(transcript, input.positionMs, budgetForTranscript)
    val trimmed = listOf(
        prefix,
        "## 视频字幕节选（已按字数上限裁剪；如需完整版请使用分享 .md 文件）\n$excerpt",
    ).filter { it.isNotBlank() }.joinToString("\n\n")
    return trimmed to true
}

private fun excerptTranscriptAroundProgress(transcript: String, positionMs: Long, budgetChars: Int): String {
    if (transcript.length <= budgetChars) return transcript
    val lines = transcript.lines().filter { it.isNotBlank() }
    val targetIdx = if (positionMs > 0L) {
        val idx = lines.indexOfLast { line ->
            val sec = parseLineTimestampSec(line) ?: return@indexOfLast false
            sec * 1000L <= positionMs
        }
        if (idx >= 0) idx else 0
    } else 0
    val selected = ArrayDeque<String>()
    var usedChars = 0
    var left = targetIdx
    var right = targetIdx + 1
    while (left >= 0 || right < lines.size) {
        if (right < lines.size && usedChars + lines[right].length + 1 <= budgetChars) {
            selected.addLast(lines[right])
            usedChars += lines[right].length + 1
            right++
        } else right = lines.size
        if (left >= 0 && usedChars + lines[left].length + 1 <= budgetChars) {
            selected.addFirst(lines[left])
            usedChars += lines[left].length + 1
            left--
        } else left = -1
        if (left < 0 && right >= lines.size) break
    }
    return selected.joinToString("\n").ifBlank { transcript.take(budgetChars) }
}

private fun parseLineTimestampSec(line: String): Long? {
    val match = Regex("""\[(?:(\d+):)?(\d{1,2}):(\d{2})]""").find(line) ?: return null
    val h = match.groupValues[1].toLongOrNull() ?: 0L
    val m = match.groupValues[2].toLongOrNull() ?: return null
    val s = match.groupValues[3].toLongOrNull() ?: return null
    return h * 3600L + m * 60L + s
}

private fun sanitizeAiFileStem(raw: String): String =
    raw.replace(Regex("""[^A-Za-z0-9_-]"""), "_").ifBlank { "video" }

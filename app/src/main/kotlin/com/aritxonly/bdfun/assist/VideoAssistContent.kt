package com.aritxonly.bdfun.assist

import android.app.assist.AssistContent
import android.net.Uri
import com.aritxonly.bdfun.core.domain.buildVideoAssistStructuredData
import com.aritxonly.bdfun.core.model.video.VideoAiSummary
import com.aritxonly.bdfun.core.model.video.VideoChapter
import com.aritxonly.bdfun.core.model.video.VideoDetail

data class VideoAssistSnapshot(
    val detail: VideoDetail,
    val cid: Long,
    val positionMs: Long = 0L,
    val chapters: List<VideoChapter> = emptyList(),
    val aiSummary: VideoAiSummary? = null,
)

fun populateVideoAssistContent(outContent: AssistContent, snapshot: VideoAssistSnapshot?) {
    val current = snapshot ?: return
    runCatching {
        val bvid = current.detail.bvid.trim()
        val baseUrl = when {
            bvid.isNotEmpty() -> "https://www.bilibili.com/video/$bvid"
            current.detail.aid > 0L -> "https://www.bilibili.com/video/av${current.detail.aid}"
            else -> ""
        }
        if (baseUrl.isNotEmpty()) {
            val pageNumber = if (current.detail.pages.size > 1) {
                current.detail.pages.indexOfFirst { it.cid == current.cid }.takeIf { it > 0 }?.plus(1)
            } else null
            val fullUrl = if (pageNumber != null) "$baseUrl?p=$pageNumber" else baseUrl
            outContent.webUri = Uri.parse(fullUrl)
        }
        outContent.structuredData = buildVideoAssistStructuredData(
            detail = current.detail,
            positionMs = current.positionMs,
            chapters = current.chapters,
            aiSummary = current.aiSummary,
        )
    }
}

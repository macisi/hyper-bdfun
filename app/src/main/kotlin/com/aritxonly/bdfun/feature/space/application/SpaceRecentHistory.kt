package com.aritxonly.bdfun.feature.space.application

import com.aritxonly.bdfun.core.model.library.HistoryItem

internal class SpaceRecentHistory(entries: List<HistoryItem>) {
    private val byVideo = entries.filter {
        it.bvid.isNotBlank() && it.epId == 0L && it.business in setOf("", "archive") &&
            (it.progress > 0 || it.progress == -1)
    }.groupBy { it.bvid }

    // 投稿列表可能只提供 BV；明确给出分 P 时不借用其他分 P 的进度。
    operator fun get(bvid: String, cid: Long): HistoryItem? =
        byVideo[bvid]?.filter { cid <= 0 || it.cid == cid }?.maxByOrNull { it.viewedAt }
}

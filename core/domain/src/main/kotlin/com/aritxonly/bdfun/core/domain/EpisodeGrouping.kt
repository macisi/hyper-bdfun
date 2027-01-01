package com.aritxonly.bdfun.core.domain

import com.aritxonly.bdfun.core.model.video.VideoEpisode
import com.aritxonly.bdfun.core.model.video.VideoPage

enum class EpisodeViewMode { CompactGrid, NumberGrid, CoverList }

data class EpisodeCatalogItem(
    val index: Int,
    val cid: Long,
    val bvid: String,
    val primaryLabel: String,
    val secondaryLabel: String,
    val fullTitle: String,
    val duration: Int,
    val cover: String = "",
    val pubdate: Long = 0L,
    val sectionTitle: String = "",
    val badge: String = "",
)

data class EpisodeSectionGroup(
    val title: String,
    val items: List<EpisodeCatalogItem>,
)

data class EpisodeRangeBucket(
    val id: String,
    val label: String,
    val startOffset: Int,
    val endOffset: Int,
)

private val arcTrailingNoise = Regex("""(?:重制版|特别篇|番外篇|总集篇|预告|PV|OP|ED)$""")
private val arcBracketSuffix = Regex("""[(（\[【][^)）\]】]*(?:上|中|下|前|后|\d+)[)）\]】]$""")
private val arcEpisodeSuffix = Regex("""第?\d+(?:\.\d+)?[话集篇章节]?$""")
private val arcNumberSuffix = Regex("""\d+$""")

fun episodesToCatalogItems(episodes: List<VideoEpisode>): List<EpisodeCatalogItem> =
    episodes.mapIndexed { index, episode ->
        val primary = episode.shortTitle.ifBlank { episode.title.ifBlank { "第 ${index + 1} 集" } }
        val secondary = episode.longTitle.takeIf { it != primary }.orEmpty()
        EpisodeCatalogItem(
            index = index,
            cid = episode.cid,
            bvid = episode.bvid,
            primaryLabel = primary,
            secondaryLabel = secondary,
            fullTitle = episode.title.ifBlank { primary },
            duration = episode.duration,
            cover = episode.cover,
            pubdate = episode.pubdate,
            sectionTitle = episode.sectionTitle,
            badge = episode.badge,
        )
    }

fun pagesToCatalogItems(
    pages: List<VideoPage>,
    fallbackCover: String,
    publishDate: Long,
): List<EpisodeCatalogItem> = pages.mapIndexed { index, page ->
    val part = page.part.ifBlank { "P${page.page}" }
    val short = "P${index + 1}"
    EpisodeCatalogItem(
        index = index,
        cid = page.cid,
        bvid = "",
        primaryLabel = if (part == short) part else short,
        secondaryLabel = if (part == short) "" else part,
        fullTitle = part,
        duration = page.duration,
        cover = page.firstFrame.ifBlank { fallbackCover },
        pubdate = publishDate,
        sectionTitle = "正片",
    )
}

fun partitionEpisodeSections(items: List<EpisodeCatalogItem>): List<EpisodeSectionGroup> {
    if (items.isEmpty()) return emptyList()
    val groups = LinkedHashMap<String, MutableList<EpisodeCatalogItem>>()
    for (item in items) {
        val key = item.sectionTitle.ifBlank { "正片" }
        groups.getOrPut(key) { ArrayList() }.add(item)
    }
    val orderedKeys = groups.keys.sortedBy { if (it == "正片") 0 else 1 }
    return orderedKeys.map { key -> EpisodeSectionGroup(title = key, items = groups.getValue(key)) }
}

fun resolveInitialSectionIndex(
    sections: List<EpisodeSectionGroup>,
    currentCid: Long,
    currentBvid: String = "",
): Int {
    if (sections.isEmpty()) return 0
    val byCid = sections.indexOfFirst { section -> section.items.any { it.cid == currentCid && currentCid > 0L } }
    if (byCid >= 0) return byCid
    if (currentBvid.isNotBlank()) {
        val byBvid = sections.indexOfFirst { section -> section.items.any { it.bvid == currentBvid } }
        if (byBvid >= 0) return byBvid
    }
    return 0
}

fun resolveDefaultEpisodeViewMode(
    isPgc: Boolean,
    items: List<EpisodeCatalogItem>,
): EpisodeViewMode {
    if (!isPgc && items.size <= 20) return EpisodeViewMode.CoverList
    if (items.isNotEmpty() && items.all { it.secondaryLabel.isBlank() && it.primaryLabel.length <= 6 }) {
        return EpisodeViewMode.NumberGrid
    }
    return if (isPgc || items.size > 20) EpisodeViewMode.CompactGrid else EpisodeViewMode.CoverList
}

fun buildEpisodeRanges(
    items: List<EpisodeCatalogItem>,
    reversed: Boolean = false,
): List<EpisodeRangeBucket> {
    if (items.size <= 24) return emptyList()
    val raw = buildArcRangesOrNull(items) ?: buildFixedStepRanges(items.size)
    if (raw.size <= 1) return emptyList()
    if (!reversed) return raw
    val lastIndex = items.lastIndex
    return raw.asReversed().map { bucket ->
        EpisodeRangeBucket(
            id = bucket.id,
            label = bucket.label,
            startOffset = lastIndex - bucket.endOffset,
            endOffset = lastIndex - bucket.startOffset,
        )
    }
}

fun filterEpisodeItems(items: List<EpisodeCatalogItem>, query: String): List<EpisodeCatalogItem> {
    val needle = query.trim().lowercase()
    if (needle.isEmpty()) return items
    return items.filterIndexed { offset, item ->
        val numMatch = (offset + 1).toString() == needle ||
            "p${offset + 1}" == needle ||
            "第${offset + 1}" in needle
        numMatch ||
            item.primaryLabel.lowercase().contains(needle) ||
            item.secondaryLabel.lowercase().contains(needle) ||
            item.fullTitle.lowercase().contains(needle)
    }
}

fun findRangeIndexForOffset(ranges: List<EpisodeRangeBucket>, offset: Int): Int {
    if (ranges.isEmpty()) return -1
    val found = ranges.indexOfFirst { offset in it.startOffset..it.endOffset }
    return if (found >= 0) found else 0
}

fun resolveVisibleRangeIndex(
    ranges: List<EpisodeRangeBucket>,
    firstVisible: Int,
    lastVisible: Int,
    canScrollForward: Boolean,
): Int {
    if (ranges.isEmpty()) return -1
    if (!canScrollForward && firstVisible > 0 && lastVisible >= ranges.last().startOffset) {
        return ranges.lastIndex
    }
    return findRangeIndexForOffset(ranges, firstVisible)
}

fun isEpisodeCatalogItemActive(
    item: EpisodeCatalogItem,
    currentCid: Long,
    currentBvid: String = "",
): Boolean = (currentCid > 0L && item.cid == currentCid) ||
    (currentBvid.isNotBlank() && item.bvid == currentBvid)

private data class ArcRun(val stem: String, val start: Int, val end: Int) {
    val size: Int get() = end - start + 1
}

private fun buildArcRangesOrNull(items: List<EpisodeCatalogItem>): List<EpisodeRangeBucket>? {
    val stems = items.map { extractArcStem(it.secondaryLabel) }
    val runs = mergeMinorArcRuns(groupConsecutiveStems(stems))
    val meaningfulRuns = runs.filter { it.stem.isNotEmpty() && it.size >= 4 }
    val covered = meaningfulRuns.sumOf { it.size }
    if (meaningfulRuns.size < 2 || covered * 100 < items.size * 55) return null

    val result = ArrayList<EpisodeRangeBucket>()
    for (run in runs) {
        val labelBase = run.stem
        var cursor = run.start
        while (cursor <= run.end) {
            val end = minOf(cursor + 49, run.end)
            val numRange = "${cursor + 1}-${end + 1}"
            val label = if (labelBase.isNotEmpty()) "$numRange: $labelBase" else numRange
            result += EpisodeRangeBucket("arc-$cursor-$end", label, cursor, end)
            cursor = end + 1
        }
    }
    return result
}

private fun groupConsecutiveStems(stems: List<String>): MutableList<ArcRun> {
    val runs = ArrayList<ArcRun>()
    var start = 0
    for (i in 1 until stems.size) {
        if (stems[i] != stems[start]) {
            runs += ArcRun(stems[start], start, i - 1)
            start = i
        }
    }
    runs += ArcRun(stems[start], start, stems.lastIndex)
    return runs
}

private fun mergeMinorArcRuns(raw: MutableList<ArcRun>): List<ArcRun> {
    if (raw.size <= 1) return raw
    val merged = ArrayList<ArcRun>()
    for (run in raw) {
        if (run.size < 4 && merged.isNotEmpty() && merged.last().stem.isNotEmpty()) {
            val prev = merged.removeAt(merged.lastIndex)
            merged += prev.copy(end = run.end)
        } else if (merged.isNotEmpty() && merged.last().stem == run.stem) {
            val prev = merged.removeAt(merged.lastIndex)
            merged += prev.copy(end = run.end)
        } else {
            merged += run
        }
    }
    if (merged.size > 1 && merged.first().size < 4 && merged[1].stem.isNotEmpty()) {
        val first = merged.removeAt(0)
        merged[0] = merged[0].copy(start = first.start)
    }
    return merged
}

private fun extractArcStem(secondary: String): String {
    var text = secondary.trim()
    if (text.length < 3) return ""
    var prev: String
    do {
        prev = text
        text = text.replace(arcTrailingNoise, "")
            .replace(arcBracketSuffix, "")
            .replace(arcEpisodeSuffix, "")
            .replace(arcNumberSuffix, "")
            .trimEnd('-', '_', ':', '：', '·', ' ', '第')
    } while (text != prev && text.isNotEmpty())
    return if (text.length >= 2) text else ""
}

private fun buildFixedStepRanges(count: Int): List<EpisodeRangeBucket> {
    val step = if (count > 300) 50 else 30
    val ranges = ArrayList<EpisodeRangeBucket>()
    var start = 0
    while (start < count) {
        val end = minOf(start + step - 1, count - 1)
        ranges += EpisodeRangeBucket("step-$start-$end", "${start + 1}-${end + 1}", start, end)
        start = end + 1
    }
    return ranges
}

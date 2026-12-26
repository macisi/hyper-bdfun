package com.aritxonly.bdfun.core.domain

enum class ChapterLabelDisplayMode {
    Full,
    ClippedFade,
    Hidden,
}

fun resolveChapterLabelDisplay(
    title: String,
    segmentWidthPx: Float,
    fullTextWidthPx: Float,
    minReadableWidthPx: Float,
): ChapterLabelDisplayMode {
    if (title.isBlank() || segmentWidthPx <= 0f) return ChapterLabelDisplayMode.Hidden
    if (segmentWidthPx >= fullTextWidthPx) return ChapterLabelDisplayMode.Full
    if (segmentWidthPx >= minReadableWidthPx) return ChapterLabelDisplayMode.ClippedFade
    return ChapterLabelDisplayMode.Hidden
}

package com.aritxonly.bdfun.ui

/** A missing, not-yet-visible marker is below the viewport; it must not appear over the banner. */
internal fun spaceTabOffset(firstVisibleIndex: Int, markerOffset: Int?, pinnedTop: Float): Float =
    markerOffset?.toFloat()?.coerceAtLeast(pinnedTop)
        ?: if (firstVisibleIndex > 0) pinnedTop else Float.POSITIVE_INFINITY

/** 竖屏资料区最大收起量：保留顶栏安全区与分段栏高度，让分段栏折叠后吸顶。 */
internal fun spaceCompactMaxCollapsePx(
    headerHeightPx: Int,
    topChromePx: Float,
    tabsHeightPx: Int,
): Float {
    if (headerHeightPx <= 0) return 0f
    val pinnedPx = if (tabsHeightPx > 0) topChromePx + tabsHeightPx else 0f
    return (headerHeightPx - pinnedPx).coerceAtLeast(0f)
}

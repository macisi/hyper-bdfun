package com.aritxonly.bdfun.core.domain

data class LetterboxOverlayInsets(
    val verticalBarDp: Float,
    val subtitleBottomPaddingDp: Float,
    val danmakuBottomMarginDp: Float,
)

/**
 * Computes the height of a single horizontal black bar (top or bottom) when a
 * wider video (e.g. 16:9) is letterboxed inside a taller viewport (e.g. 16:10
 * on compact tablets like K Pad).
 */
fun resolveVerticalLetterboxBarDp(
    containerWidthDp: Float,
    containerHeightDp: Float,
    videoAspectRatio: Float,
): Float {
    if (containerWidthDp <= 0f || containerHeightDp <= 0f || videoAspectRatio <= 0f) return 0f
    val containerAspect = containerWidthDp / containerHeightDp
    if (videoAspectRatio <= containerAspect) return 0f
    val videoHeightDp = containerWidthDp / videoAspectRatio
    return ((containerHeightDp - videoHeightDp) * 0.5f).coerceAtLeast(0f)
}

fun resolveLetterboxOverlayInsets(
    containerWidthDp: Float,
    containerHeightDp: Float,
    videoAspectRatio: Float,
    fullscreen: Boolean,
    controlsVisible: Boolean,
    subtitleGuard: Boolean,
): LetterboxOverlayInsets {
    val barDp = resolveVerticalLetterboxBarDp(
        containerWidthDp = containerWidthDp,
        containerHeightDp = containerHeightDp,
        videoAspectRatio = videoAspectRatio,
    )
    val baseSubtitleDp = when {
        fullscreen && controlsVisible -> 116f
        controlsVisible -> 52f
        fullscreen -> 24f
        else -> 14f
    }
    val hasRoomInBar = barDp >= 24f
    val subtitleBottomPaddingDp = if (fullscreen && !controlsVisible && hasRoomInBar) {
        (barDp - 14f).coerceIn(10f, 34f)
    } else if (!fullscreen && !controlsVisible && barDp >= 32f) {
        (barDp * 0.45f).coerceIn(12f, 28f)
    } else {
        baseSubtitleDp
    }
    val baseDanmakuMarginDp = if (subtitleGuard) 56f else 18f
    val danmakuBottomMarginDp = maxOf(baseDanmakuMarginDp, barDp + if (subtitleGuard) 24f else 8f)
    return LetterboxOverlayInsets(
        verticalBarDp = barDp,
        subtitleBottomPaddingDp = subtitleBottomPaddingDp,
        danmakuBottomMarginDp = danmakuBottomMarginDp,
    )
}

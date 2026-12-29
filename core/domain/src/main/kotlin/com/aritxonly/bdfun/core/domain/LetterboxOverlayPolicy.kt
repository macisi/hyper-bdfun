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
    hasChapterBar: Boolean = false,
    storyMode: Boolean = false,
    portraitFullscreenControls: Boolean = false,
): LetterboxOverlayInsets {
    val barDp = resolveVerticalLetterboxBarDp(
        containerWidthDp = containerWidthDp,
        containerHeightDp = containerHeightDp,
        videoAspectRatio = videoAspectRatio,
    )
    val videoHeightDp = (containerHeightDp - barDp * 2f).coerceAtLeast(0f)
    val subtitleBottomPaddingDp = resolveSubtitleBottomPaddingDp(
        barDp = barDp,
        videoHeightDp = videoHeightDp,
        fullscreen = fullscreen,
        controlsVisible = controlsVisible,
        hasChapterBar = hasChapterBar,
        storyMode = storyMode,
        portraitFullscreenControls = portraitFullscreenControls,
    )
    val baseDanmakuMarginDp = if (subtitleGuard) 56f else 18f
    val danmakuBottomMarginDp = maxOf(baseDanmakuMarginDp, barDp + if (subtitleGuard) 24f else 8f)
    return LetterboxOverlayInsets(
        verticalBarDp = barDp,
        subtitleBottomPaddingDp = subtitleBottomPaddingDp,
        danmakuBottomMarginDp = danmakuBottomMarginDp,
    )
}

private fun resolveSubtitleBottomPaddingDp(
    barDp: Float,
    videoHeightDp: Float,
    fullscreen: Boolean,
    controlsVisible: Boolean,
    hasChapterBar: Boolean,
    storyMode: Boolean,
    portraitFullscreenControls: Boolean,
): Float {
    val shallowLetterbox = barDp in 24f..56f
    val deepLetterbox = barDp > 56f
    // 故事模式底部固定有作者/标题/进度条区块，需抬升到操作栏之上。
    if (storyMode) {
        return maxOf(if (deepLetterbox) barDp + 24f else 0f, 210f)
    }
    // 浅黑边（如 16:10 平板播 16:9）无控件时允许沉入底边黑框。
    if (shallowLetterbox && !controlsVisible) {
        return if (fullscreen) (barDp - 14f).coerceIn(10f, 34f) else (barDp * 0.45f).coerceIn(12f, 28f)
    }
    // 深黑边（如竖屏全屏播 16:9，barDp ≈ 327dp）必须锚定在画面底部以内，不能掉到手机底边；
    // 竖屏全屏若控件可见，同时保证不低于底部控制栏安全高度（164dp）。
    if (deepLetterbox) {
        val inVideoLift = (videoHeightDp * 0.12f).coerceIn(22f, 36f)
        val insideVideo = barDp + inVideoLift
        return if (fullscreen && portraitFullscreenControls && controlsVisible) {
            maxOf(insideVideo, 164f)
        } else {
            insideVideo
        }
    }
    if (!fullscreen) {
        // 竖屏半屏 16:9 对齐官方 App：无控件时略高于底边（避开硬字幕与章节条），有控件时避开操作栏。
        if (controlsVisible) return if (hasChapterBar) 72f else 54f
        val inVideoLift = (videoHeightDp * 0.12f).coerceIn(24f, 34f)
        return maxOf(inVideoLift, if (hasChapterBar) 36f else 0f)
    }
    if (portraitFullscreenControls) {
        return if (controlsVisible) 164f else 36f
    }
    return if (controlsVisible) 116f else 24f
}

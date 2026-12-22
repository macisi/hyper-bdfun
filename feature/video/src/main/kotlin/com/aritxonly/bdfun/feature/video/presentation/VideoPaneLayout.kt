package com.aritxonly.bdfun.ui

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.Dp
import com.aritxonly.bdfun.core.domain.VideoWindowDisplayMode
import com.aritxonly.bdfun.core.domain.isTabletDevice
import com.aritxonly.bdfun.core.domain.resolveSplitSidePaneWidthDp

data class VideoTheaterPaneControl(
    val active: Boolean,
    val onToggle: () -> Unit,
)

val LocalVideoTheaterPaneControl = staticCompositionLocalOf<VideoTheaterPaneControl?> { null }

data class HyperFreeformWindowState(
    val mode: VideoWindowDisplayMode = VideoWindowDisplayMode.Standard,
    val onRestoreFullPage: () -> Unit = {},
) {
    val isFreeformCanvas: Boolean get() = mode.isFreeformCanvas
    val isMini: Boolean get() = mode == VideoWindowDisplayMode.FreeformMini
}

/**
 * Shared geometry for the player, details, and Activity-owned overlays.
 */
data class VideoPaneLayout(
    val widthDp: Float,
    val detailsWidthDp: Float = 0f,
    /** 当前窗口高度；竖屏视频要把半屏播放器按更高的比例铺开时会用到。 */
    val heightDp: Float = 0f,
    val theaterCollapsed: Boolean = false,
) {
    val isSplit: Boolean get() = detailsWidthDp > 0f && !theaterCollapsed
    val isTheaterWindow: Boolean get() = detailsWidthDp > 0f && theaterCollapsed
    val playerWidthDp: Float get() = if (theaterCollapsed) widthDp else widthDp - detailsWidthDp
}

/** Landscape uses split panes on sw600dp+ devices; compact tablets use 296dp min sidebar, large tablets 360dp. */
fun resolveVideoPaneLayout(
    widthDp: Float,
    heightDp: Float,
    smallestWidthDp: Int,
    theaterCollapsed: Boolean = false,
): VideoPaneLayout {
    val split = isTabletDevice(smallestWidthDp) &&
        widthDp >= 600f && heightDp > 0f && widthDp > heightDp
    val detailsWidthDp = if (split) resolveSplitSidePaneWidthDp(widthDp, smallestWidthDp) else 0f
    return VideoPaneLayout(
        widthDp = widthDp,
        detailsWidthDp = detailsWidthDp,
        heightDp = heightDp,
        theaterCollapsed = split && theaterCollapsed,
    )
}

data class VideoActivityLayout(
    val paneLayout: VideoPaneLayout, val statusBarTop: Dp,
    val fullscreen: Boolean, val pictureInPicture: Boolean,
    val overlayAlpha: Float, val playerTopInset: Dp,
    val freeform: HyperFreeformWindowState = HyperFreeformWindowState(),
) {
    val splitPanes get() = paneLayout.isSplit && !fullscreen && !freeform.isFreeformCanvas
}

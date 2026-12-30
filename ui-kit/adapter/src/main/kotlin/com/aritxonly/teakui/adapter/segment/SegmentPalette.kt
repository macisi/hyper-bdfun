package com.aritxonly.teakui.adapter.segment

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance

/** 同一个选中框的底色与文字成对使用，外轮廓和阴影交给各主题。 */
@Immutable
data class SegmentSelection(val indicator: Color, val label: Color) {
    companion object {
        const val PagerIndicatorAlpha = .075f

        fun channel(
            primary: Color,
            onPrimary: Color = if (primary.luminance() > .5f) Color(0xFF141414) else Color.White,
        ) = SegmentSelection(primary.copy(alpha = .92f), onPrimary)

        fun pager(primary: Color, onBackground: Color) =
            SegmentSelection(onBackground.copy(alpha = PagerIndicatorAlpha), primary)

        fun immersive(onSurface: Color) = SegmentSelection(
            if (onSurface.luminance() > .5f) Color.White.copy(alpha = .13f) else Color.Black.copy(alpha = .075f),
            onSurface,
        )
    }
}

/** 常规顶栏采用中性选中框；频道栏和二级页面可在局部指定自己的配色。 */
@Immutable
data class SegmentPalette(val resting: SegmentSelection, val tracking: SegmentSelection = resting) {
    fun selection(hasPosition: Boolean, hasOverflow: Boolean): SegmentSelection =
        if (hasPosition || hasOverflow) tracking else resting
}

val LocalSegmentPalette = staticCompositionLocalOf<SegmentPalette?> { null }

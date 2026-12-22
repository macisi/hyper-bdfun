package com.aritxonly.bdfun.feature.settings.application

import com.aritxonly.bdfun.core.domain.LargeTabletSmallestWidthDp
import com.aritxonly.bdfun.core.domain.SplitPaneDefaultFraction
import com.aritxonly.bdfun.core.domain.resolveSplitSidePaneWidthDp

/** 固定3:7，无分隔线；大平板一级列表最小360dp，小平板（sw600~719dp）降到296dp。 */
internal object SettingsSplitPolicy {
    const val DefaultFraction = SplitPaneDefaultFraction
    const val MinimumLeftDp = 360f
    fun leftWidth(totalWidth: Float, smallestWidthDp: Int = LargeTabletSmallestWidthDp): Float =
        resolveSplitSidePaneWidthDp(totalWidth, smallestWidthDp, DefaultFraction)
            .coerceAtMost(totalWidth.coerceAtLeast(0f))
}

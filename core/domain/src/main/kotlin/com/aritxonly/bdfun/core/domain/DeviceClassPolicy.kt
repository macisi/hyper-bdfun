package com.aritxonly.bdfun.core.domain

/**
 * 设备尺寸分类。
 *
 * 用旋转前后都不变的 `smallestScreenWidthDp` 判断，等价于 Android 的 `sw600dp`
 * 资源限定符，也与 Material 3 WindowSizeClass 的 compact / medium 边界一致。
 * 不能拿旋转后的 `screenWidthDp` 判断：直板机横屏也会超过 600dp，
 * 那会把手机误判成平板并进入宽屏分栏。
 */
const val TabletSmallestWidthDp = 600
const val LargeTabletSmallestWidthDp = 720
const val CompactTabletSplitMinWidthDp = 296f
const val LargeTabletSplitMinWidthDp = 360f
const val SplitPaneDefaultFraction = 0.30f

enum class DeviceSizeTier {
    Phone,
    CompactTablet,
    LargeTablet,
}

fun isTabletDevice(smallestWidthDp: Int): Boolean =
    smallestWidthDp >= TabletSmallestWidthDp

fun resolveDeviceSizeTier(smallestWidthDp: Int): DeviceSizeTier = when {
    smallestWidthDp >= LargeTabletSmallestWidthDp -> DeviceSizeTier.LargeTablet
    smallestWidthDp >= TabletSmallestWidthDp -> DeviceSizeTier.CompactTablet
    else -> DeviceSizeTier.Phone
}

fun resolveSplitSidePaneWidthDp(
    totalWidthDp: Float,
    smallestWidthDp: Int,
    fraction: Float = SplitPaneDefaultFraction,
): Float {
    val minWidthDp = when (resolveDeviceSizeTier(smallestWidthDp)) {
        DeviceSizeTier.Phone -> LargeTabletSplitMinWidthDp
        DeviceSizeTier.CompactTablet -> CompactTabletSplitMinWidthDp
        DeviceSizeTier.LargeTablet -> LargeTabletSplitMinWidthDp
    }
    return maxOf(minWidthDp, totalWidthDp * fraction)
}

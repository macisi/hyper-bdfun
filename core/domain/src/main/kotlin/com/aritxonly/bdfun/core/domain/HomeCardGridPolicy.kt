package com.aritxonly.bdfun.core.domain

/**
 * 首页大卡的网格列数。
 *
 * 横屏：大型平板（sw720dp+）4 列，小平板/展开折叠屏（sw595~719dp）2 列，手机 1 列。
 * 竖屏：平板在可用宽度 >= 560dp（含 K Pad 竖屏分屏或全屏）时走 2 列，避免大卡被拉成过高的单栏；
 * 窄窗口和手机保持 1 列。
 * 设备大小仍然看旋转后不变的 `smallestWidthDp`（与 [DeviceClassPolicy] 的 sw595dp 断点一致）。
 *
 * 参数用 dp 浮点而不是 Compose 的 Dp，保持 core:domain 不依赖 Android/Compose。
 */
fun homeLargeCardColumns(widthDp: Float, heightDp: Float, smallestWidthDp: Int): Int = when {
    widthDp <= heightDp && isTabletDevice(smallestWidthDp) -> if (widthDp >= 560f) 2 else 1
    widthDp <= heightDp -> 1
    // 手机横屏也不铺多列：大卡只给平板/展开折叠屏的多列。
    !isTabletDevice(smallestWidthDp) -> 1
    smallestWidthDp >= LargeTabletSmallestWidthDp -> 4
    else -> 2
}

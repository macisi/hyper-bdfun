package com.aritxonly.bdfun.core.domain

/**
 * 底部主导航横滑与宽屏停靠策略。
 *
 * 平板（最小宽度 ≥ 600dp）单手握持时，拇指够顶部频道分段成本高，
 * 默认把内容区横滑让位给底部主页面（首页 / 动态 / 我的）切换；顶部分类仍支持点选。
 */
object MainNavigationPolicy {
    /** 平板自动切换底部主页面（手机维持切换顶部分类）。 */
    const val SwipeModeAutoTablet = 0

    /** 始终左右横滑切换底部主页面（首页 / 动态 / 我的）。 */
    const val SwipeModeAlwaysMain = 1

    /** 始终左右横滑切换顶部分类，仅支持点击底栏切换主页面。 */
    const val SwipeModeInnerTabs = 2

    /** 宽屏底部导航停靠靠左（默认，搜索键与小唱片在右侧）。 */
    const val DockAlignStart = 0

    /** 宽屏底部导航居中停靠，搜索键与小唱片留在右侧。 */
    const val DockAlignCenter = 1

    /** 宽屏底部导航靠右停靠，方便右手单手拇指就近操作。 */
    const val DockAlignEnd = 2

    const val TabletSmallestWidthDp = 600

    private const val SWIPE_DISTANCE_THRESHOLD = 0.28f
    private const val SWIPE_VELOCITY_THRESHOLD = 0.85f

    enum class WideDockAlignment { Start, Center, End }

    fun normalizeSwipeMode(raw: Int): Int =
        if (raw in SwipeModeAutoTablet..SwipeModeInnerTabs) raw else SwipeModeAutoTablet

    fun normalizeDockAlignment(raw: Int): Int = raw.coerceIn(DockAlignStart, DockAlignEnd)

    fun shouldSwipeSwitchMainTabs(mode: Int, smallestScreenWidthDp: Int): Boolean =
        when (normalizeSwipeMode(mode)) {
            SwipeModeAlwaysMain -> true
            SwipeModeInnerTabs -> false
            else -> smallestScreenWidthDp >= TabletSmallestWidthDp
        }

    fun resolveWideDockAlignment(raw: Int): WideDockAlignment =
        when (normalizeDockAlignment(raw)) {
            DockAlignCenter -> WideDockAlignment.Center
            DockAlignEnd -> WideDockAlignment.End
            else -> WideDockAlignment.Start
        }

    fun resolveMainTabSwipeTarget(
        settledPage: Int,
        currentPosition: Float,
        velocityPagesPerSec: Float,
        pageCount: Int,
    ): Int {
        if (pageCount <= 1) return 0
        val clampedSettled = settledPage.coerceIn(0, pageCount - 1)
        val delta = currentPosition - clampedSettled
        return when {
            velocityPagesPerSec >= SWIPE_VELOCITY_THRESHOLD || delta >= SWIPE_DISTANCE_THRESHOLD ->
                (clampedSettled + 1).coerceAtMost(pageCount - 1)
            velocityPagesPerSec <= -SWIPE_VELOCITY_THRESHOLD || delta <= -SWIPE_DISTANCE_THRESHOLD ->
                (clampedSettled - 1).coerceAtLeast(0)
            else -> clampedSettled
        }
    }
}

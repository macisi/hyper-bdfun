package com.aritxonly.bdfun.feature.settings.application

import com.aritxonly.bdfun.core.domain.MainNavigationPolicy
import com.aritxonly.bdfun.core.domain.SettingsPreferences
import com.aritxonly.bdfun.core.domain.TabClickPolicy
import com.aritxonly.bdfun.core.model.settings.allScrollTopPages

/**
 * 主壳导航与滚动停靠设置切片：从 [AppearanceSettingsStateHolder] 拆出，
 * 控制底栏交互、宽屏对齐、横滑模式与回顶按钮开关，避免单文件膨胀超过尺寸门禁。
 */
internal class AppearanceNavigationSettings(
    private val prefs: SettingsPreferences,
    values: SettingsValuesStateHolder,
) {
    private val tabClickRefreshState = values.cell(
        "tabClickRefreshState",
        prefs.getBoolean("tab_click_refresh", TabClickPolicy.DEFAULT_REFRESH),
    )
    var tabClickRefresh: Boolean
        get() = tabClickRefreshState.value
        set(value) {
            tabClickRefreshState.value = value
            prefs.edit().putBoolean("tab_click_refresh", value).apply()
        }

    private val bottomBarRaiseState = values.cell(
        "bottomBarRaiseState",
        prefs.getBoolean("bottom_bar_raise", false),
    )
    var bottomBarRaise: Boolean
        get() = bottomBarRaiseState.value
        set(value) {
            bottomBarRaiseState.value = value
            prefs.edit().putBoolean("bottom_bar_raise", value).apply()
        }

    private val mainSwipeModeState = values.cell(
        "mainSwipeModeState",
        MainNavigationPolicy.normalizeSwipeMode(
            prefs.getInt("main_swipe_mode", MainNavigationPolicy.SwipeModeAutoTablet),
        ),
    )
    var mainSwipeMode: Int
        get() = mainSwipeModeState.value
        set(value) {
            val normalized = MainNavigationPolicy.normalizeSwipeMode(value)
            mainSwipeModeState.value = normalized
            prefs.edit().putInt("main_swipe_mode", normalized).apply()
        }

    private val wideDockAlignmentState = values.cell(
        "wideDockAlignmentState",
        MainNavigationPolicy.normalizeDockAlignment(
            prefs.getInt("wide_dock_alignment", MainNavigationPolicy.DockAlignStart),
        ),
    )
    var wideDockAlignment: Int
        get() = wideDockAlignmentState.value
        set(value) {
            val normalized = MainNavigationPolicy.normalizeDockAlignment(value)
            wideDockAlignmentState.value = normalized
            prefs.edit().putInt("wide_dock_alignment", normalized).apply()
        }

    private val scrollTopEnabledState = values.cell(
        "scrollTopEnabledState",
        prefs.getBoolean("scroll_top_enabled", true),
    )
    var scrollTopEnabled: Boolean
        get() = scrollTopEnabledState.value
        set(value) {
            scrollTopEnabledState.value = value
            prefs.edit().putBoolean("scroll_top_enabled", value).apply()
        }

    private val scrollTopSideState = values.cell(
        "scrollTopSideState",
        prefs.getInt("scroll_top_side", 1).coerceIn(0, 1),
    )
    var scrollTopSide: Int
        get() = scrollTopSideState.value
        set(value) {
            val normalized = value.coerceIn(0, 1)
            scrollTopSideState.value = normalized
            prefs.edit().putInt("scroll_top_side", normalized).apply()
        }

    private val scrollTopPagesState = values.cell(
        "scrollTopPagesState",
        prefs.getStringSet("scroll_top_pages", null) ?: allScrollTopPages,
    )
    var scrollTopPages: Set<String>
        get() = scrollTopPagesState.value
        set(value) {
            scrollTopPagesState.value = value
            prefs.edit().putStringSet("scroll_top_pages", value).apply()
        }

    init {
        if (!prefs.getBoolean("scroll_top_pages_v3", false)) {
            val stored = prefs.getStringSet("scroll_top_pages", null)
            val merged = (stored ?: allScrollTopPages) + setOf("live", "pgc", "comment")
            scrollTopPagesState.value = merged
            prefs.edit()
                .putStringSet("scroll_top_pages", merged)
                .putBoolean("scroll_top_pages_v3", true)
                .apply()
        }
        if (!prefs.getBoolean("scroll_top_pages_v4", false)) {
            val stored = prefs.getStringSet("scroll_top_pages", null)
            if (stored != null) {
                val merged = stored + "video_detail"
                scrollTopPagesState.value = merged
                prefs.edit().putStringSet("scroll_top_pages", merged).apply()
            }
            prefs.edit().putBoolean("scroll_top_pages_v4", true).apply()
        }
    }

    fun isScrollTopPageEnabled(page: String): Boolean = page in scrollTopPagesState.value

    fun setScrollTopPageEnabled(page: String, enabled: Boolean) {
        if (page !in allScrollTopPages) return
        scrollTopPages = if (enabled) scrollTopPages + page else scrollTopPages - page
    }
}

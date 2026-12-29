package com.aritxonly.bdfun.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** 收藏页顶栏投影模式；历史 / 稍后再看固定为 [Standard]，外观与原来一致。 */
internal enum class LibraryTopBarMode {
    Standard,
    FoldersOverview,
    FolderDetail,
}

/**
 * 媒体库搜索层的跨层状态。
 *
 * 搜索页必须画在页面顶栏之下（顶栏按进度淡出），所以不能再塞进
 * `@Composable` 闭包状态里：闭包在退出动画结束后不会自动失效，会一直
 * 盖住列表、吞掉滑动。这里只暴露普通状态，由 Activity 自己组合搜索页。
 */
internal class LibrarySearchOverlayHost {
    /** 当前页面的运行时；搜索页直接读它的 StateFlow，数据变化能即时刷新。 */
    var runtime: LibraryRuntime? by mutableStateOf(null)
    /** 搜索是否展开（不含退出动画），用于驱动底层退让和顶栏淡出。 */
    var searching by mutableStateOf(false)

    // 收藏页顶栏动态投影（历史 / 稍后再看保持默认值，不受影响）
    var titleOverride: String? by mutableStateOf(null)
    var topBarMode: LibraryTopBarMode by mutableStateOf(LibraryTopBarMode.Standard)
    var detailCanDelete: Boolean by mutableStateOf(false)
    var onNavigateBack: (() -> Boolean)? by mutableStateOf(null)
    var onCreateFolder: (() -> Unit)? by mutableStateOf(null)
    var onEditDetailFolder: (() -> Unit)? by mutableStateOf(null)
    var onDeleteDetailFolder: (() -> Unit)? by mutableStateOf(null)

    /** 顶栏 `···` 形变菜单收起回调：由页面壳注入，确保返回键先关闭菜单而非直接退页。 */
    var dismissTopMenu: (() -> Boolean)? by mutableStateOf(null)

    /** 页面销毁时清掉顶栏投影与回调，避免闭包继续持有已失效的页面状态。 */
    fun resetFavoritesChrome() {
        titleOverride = null
        topBarMode = LibraryTopBarMode.Standard
        detailCanDelete = false
        onNavigateBack = null
        onCreateFolder = null
        onEditDetailFolder = null
        onDeleteDetailFolder = null
    }
}

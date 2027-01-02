package com.aritxonly.bdfun

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.aritxonly.bdfun.core.model.home.HomeChannel
import com.aritxonly.teakui.AdaptiveDockItem
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

internal class MainShellUiStateHolder {
    private var tabTransition: Job? = null
    val tabTransitionInProgress: Boolean get() = tabTransition?.isActive == true

    fun animateTab(scope: CoroutineScope, pager: MainTabMotion, index: Int) {
        // 回点原页可能发生在旧动画的首帧之前；先取消旧请求。
        cancelTabTransition()
        tabTransition = scope.launch { pager.animateScrollToPage(index) }
    }

    fun cancelTabTransition() { tabTransition?.cancel() }

    var dynamicTabRequested by mutableStateOf(false)
    var dynamicRefreshTick by mutableIntStateOf(0)
    // 首页顶部分段（HomeChannel 类型化标识）；放在 shell 而不是 feature:home，
    // 是因为顶栏（shell chrome）和页面内容（pager）分属两层，没有共同父级可提升状态。
    var homeChannel by mutableStateOf(HomeChannel.Recommend)
    /** 首页内部分页在当前可见顺序中的连续位置；顶栏指示器跟手指走。 */
    val homeChannelPosition = mutableFloatStateOf(0f)
    // 动态页顶部分类：shell 顶栏和 pager 内容同样分属两层，状态放这里。
    // 空串表示尚未初始化，由 shell 按用户排序落到第一个可见分类。
    var dynamicTab by mutableStateOf("")
    /** 顶部分段被点了一次（含点当前项）：动态页据此退出 UP 模式。 */
    var dynamicTabClickTick by mutableIntStateOf(0)
    /**
     * UP 页一镜到底的实时进度：0 = 动态页，1 = UP 页完整在场。
     *
     * 动态页内容、下拉退出手势和主壳的「全部/视频/番剧」分段必须共用这一份进度，
     * 否则下拉时内容在动、顶部 segment 却停在原地。正常进出和手指拖拽都写这里。
     */
    val dynamicUpProgress = mutableFloatStateOf(0f)
    val dynamicTabPosition = mutableFloatStateOf(0f)
}

internal data class MainShellNavigation(
    val pager: MainTabMotion,
    val destinations: List<Destination>,
    val items: List<AdaptiveDockItem>,
    val scope: CoroutineScope,
)

internal data class MainShellChrome(
    val dynamic: com.aritxonly.teakui.chrome.TeakPageScrollState,
    val search: com.aritxonly.teakui.chrome.TeakPageScrollState,
    val mine: com.aritxonly.teakui.chrome.TeakPageScrollState,
    val mineList: androidx.compose.foundation.lazy.LazyListState,
    val dynamicScrolls: com.aritxonly.bdfun.ui.DynamicFeedScrollRegistry,
)

internal data class MainShellFeeds(
    val session: com.aritxonly.bdfun.core.model.user.UserProfile?,
    val home: com.aritxonly.bdfun.feature.home.presentation.HomeFeedState,
    val dynamic: com.aritxonly.bdfun.feature.feed.presentation.FeedState,
    val unreadMessageCount: Int,
)

internal data class MainShellBackdrops(
    val main: top.yukonga.miuix.kmp.blur.LayerBackdrop,
    val search: top.yukonga.miuix.kmp.blur.LayerBackdrop,
    val wideNavigation: Boolean,
)

internal data class MainShellState(
    val ui: MainShellUiStateHolder,
    val navigation: MainShellNavigation,
    val chrome: MainShellChrome,
    val channels: HomeChannelRegistry,
    val feeds: MainShellFeeds,
    val backdrops: MainShellBackdrops,
    val searchReveal: Float,
    val topSearch: ShellSearchSession,
    val bottomSearch: ShellSearchSession,
    val bottomMotion: BottomSearchMotion,
    val searchFactory: () -> com.aritxonly.bdfun.feature.search.application.SearchStateHolder,
) {
    val isAnySearchActive: Boolean
        get() = topSearch.active || bottomSearch.active
}

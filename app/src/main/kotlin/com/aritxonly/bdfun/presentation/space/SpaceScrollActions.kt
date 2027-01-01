package com.aritxonly.bdfun

import com.aritxonly.bdfun.presentation.common.PageClickSpec
import kotlinx.coroutines.launch

internal class SpaceScrollActions(content: SpaceScreenContent, scroll: SpaceScrollContext, private val scope: kotlinx.coroutines.CoroutineScope) {
    private val ui = content.ui
    private val pagerState = content.pagerState
    private val listState = scroll.listState
    private val header = scroll.layout.header
    private val headerMaxCollapsePx = scroll.layout.headerMaxCollapsePx
    // 正值表示向上滚动；返回实际消费量供标准滚动和抛掷物理判断边界。
    fun applyPageDrag(delta: Float): Float {
        if (delta > 0f) {
            val collapse = delta.coerceAtMost((headerMaxCollapsePx - header.collapsePx).coerceAtLeast(0f))
            header.collapsePx += collapse
            return collapse + listState.dispatchRawDelta(delta - collapse)
        }
        val listConsumed = listState.dispatchRawDelta(delta)
        val expand = (delta - listConsumed).coerceAtLeast(-header.collapsePx)
        header.collapsePx += expand
        return listConsumed + expand
    }

    fun selectTab(index: Int) {
        if (index !in 0..3 || index == ui.selectedTab) return
        scope.launch {
            ui.selectedTab = index
            pagerState.animateScrollToPage(index, animationSpec = PageClickSpec)
        }
    }

}

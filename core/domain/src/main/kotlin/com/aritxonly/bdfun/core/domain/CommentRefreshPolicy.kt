package com.aritxonly.bdfun.core.domain

/** 收起或恢复动画中的播放器优先处理下拉；分栏没有收起手势。 */
fun canRefreshVideoComments(splitPanes: Boolean, offsetPx: Float, playerHeight: Float, expandedHeight: Float): Boolean =
    splitPanes || (offsetPx >= 0f && playerHeight >= expandedHeight)

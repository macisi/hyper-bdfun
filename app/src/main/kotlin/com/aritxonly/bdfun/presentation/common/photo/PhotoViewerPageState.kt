package com.aritxonly.bdfun.ui

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * 单页的懒加载与阅读模式触发标记。
 *
 * 缩放、平移、旋转、惯性甩动与分块瓦片解码统一由 panpf/zoomimage 的 ZoomState 管理；
 * 这里只保存本页是否访问过以及是否已经执行过落位后的长图自动展开判定。
 */
internal class PhotoViewerPageState {
    var visited by mutableStateOf(false)
    var readModeApplied by mutableStateOf(false)
}

@Composable
internal fun BindPhotoViewerPredictiveBack(
    view: PhotoViewerTransitionState,
    onClose: () -> Unit,
) {
    // 图片返回始终走普通返回（直接缩回缩略图），不启用预测性跟手缩放预览。
    BackHandler(enabled = !view.closing) { onClose() }
}

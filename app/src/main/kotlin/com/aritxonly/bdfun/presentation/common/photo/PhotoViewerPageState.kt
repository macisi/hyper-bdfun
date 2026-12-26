package com.aritxonly.bdfun.ui

import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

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
    val scope = rememberCoroutineScope()
    PredictiveBackHandler(enabled = !view.closing) { events ->
        try {
            events.collect { event ->
                val p = event.progress.coerceIn(0f, 1f)
                view.backProgress = p
                view.dragY = p * (view.size.height.toFloat() * 0.14f)
            }
            onClose()
        } catch (cancelled: CancellationException) {
            scope.launch {
                val startBack = view.backProgress
                val startDrag = view.dragY
                animate(
                    initialValue = 0f,
                    targetValue = 1f,
                    animationSpec = spring(dampingRatio = 0.85f, stiffness = 420f),
                ) { fraction, _ ->
                    view.backProgress = startBack * (1f - fraction)
                    view.dragY = startDrag * (1f - fraction)
                }
                view.backProgress = 0f
                view.dragY = 0f
            }
            throw cancelled
        }
    }
}

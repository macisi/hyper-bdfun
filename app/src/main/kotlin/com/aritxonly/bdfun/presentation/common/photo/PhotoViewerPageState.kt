package com.aritxonly.bdfun.ui

import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/**
 * 单页的手势与图片状态：宽高比、缩放倍率、放大后的平移。
 *
 * 按页持有，翻页时互不影响。放在 StateHolder 而不是 composable 局部变量里，
 * 是项目约定（mutableStateOf 只允许出现在 StateHolder 内部）。
 */
internal class PhotoViewerPageState {
    var aspect by mutableFloatStateOf(0f)
    var zoom by mutableFloatStateOf(1f)
    var pan by mutableStateOf(Offset.Zero)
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

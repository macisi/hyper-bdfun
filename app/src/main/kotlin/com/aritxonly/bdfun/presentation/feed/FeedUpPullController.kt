package com.aritxonly.bdfun.ui

import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.animate
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * UP 页顶部下拉退出与边缘跟手返回的手势状态。
 *
 * 进度只有一条：1 = UP 页完整在场，0 = 完全回到动态页。
 * 拖动时直接按位移写进度，松手再决定补完退场还是弹回；
 * 所以慢慢拉是逐帧倒放，快速往下甩则直接播完同一条退场动画。
 */
internal class FeedUpPullController(
    private val scope: CoroutineScope,
    private val progress: () -> Float,
    private val setProgress: (Float) -> Unit,
    private val distancePx: Float,
    private val flingVelocityPx: Float,
    private val spec: AnimationSpec<Float>,
    private val onComplete: suspend () -> Unit,
) {
    var pressed by mutableStateOf(false)
        private set
    private var dragPx = 0f
    private var job: Job? = null
    private var backStart: Float? = null

    fun previewBack(distance: Float) {
        if (pressed) return
        val start = backStart ?: progress().also {
            job?.cancel()
            backStart = it
        }
        setProgress(feedUpBackProgress(start, distance))
    }

    fun cancelBack() {
        if (backStart == null) return
        animateTo(1f)
    }

    fun commitBack() {
        if (pressed) return
        backStart = null
        completeExit()
    }

    fun start() {
        if (backStart != null) return
        job?.cancel()
        pressed = true
        // 支持从动画中途接着拖，不从 0 重新起算。
        dragPx = (1f - progress()) * distancePx
    }

    fun drag(deltaPx: Float) {
        if (!pressed) return
        dragPx = (dragPx + deltaPx).coerceIn(0f, distancePx)
        setProgress(feedUpExitProgress(dragPx, distancePx))
    }

    fun end(velocityPx: Float) {
        pressed = false
        if (shouldCompleteFeedUpExit(progress(), velocityPx, flingVelocityPx)) {
            completeExit()
        } else {
            animateTo(1f)
        }
    }

    private fun completeExit() {
        job?.cancel()
        job = scope.launch {
            animate(progress(), 0f, animationSpec = spec) { value, _ -> setProgress(value.coerceIn(0f, 1f)) }
            // 提交筛选可能需要网络，不能被随后启动的落位动画取消。
            job = null
            onComplete()
        }
    }

    fun dispose() {
        job?.cancel()
    }

    fun cancel() {
        pressed = false
        animateTo(if (progress() > 0f) 1f else 0f)
    }

    /** 供外部（返回键 / 底栏返回）把动画播到目标；不会触发 [onComplete]。 */
    fun animateTo(target: Float) {
        backStart = null
        job?.cancel()
        if (progress() == target) {
            job = null
            return
        }
        job = scope.launch {
            animate(progress(), target, animationSpec = spec) { value, _ -> setProgress(value.coerceIn(0f, 1f)) }
        }
    }
}

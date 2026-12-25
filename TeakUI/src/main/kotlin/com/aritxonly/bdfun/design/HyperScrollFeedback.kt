package com.aritxonly.bdfun.design

import android.os.Build
import android.view.InputDevice
import android.view.MotionEvent
import android.view.ScrollFeedbackProvider
import android.view.View
import androidx.annotation.RequiresApi
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.platform.LocalView
import com.aritxonly.teakui.theme.LocalHapticsEnabled
import kotlinx.coroutines.flow.distinctUntilChanged

/**
 * API 35+ `ScrollFeedbackProvider` 系统统一滚动边界与吸附触感适配器。
 * 在边界撞壁（onScrollLimit）与分页/选集吸附（onSnapToItem）时与系统物理反馈保持一致。
 */
class HyperScrollFeedback(
    private val view: View,
    private val enabled: Boolean,
) {
    private val provider: ScrollFeedbackProvider? by lazy(LazyThreadSafetyMode.NONE) {
        if (Build.VERSION.SDK_INT >= 35) ScrollFeedbackApi35.create(view) else null
    }

    fun onScrollLimit(isVertical: Boolean, isStart: Boolean) {
        if (!enabled || Build.VERSION.SDK_INT < 35) return
        val active = provider ?: return
        ScrollFeedbackApi35.onScrollLimit(active, isVertical, isStart)
    }

    fun onSnapToItem(isVertical: Boolean) {
        if (!enabled || Build.VERSION.SDK_INT < 35) return
        val active = provider ?: return
        ScrollFeedbackApi35.onSnapToItem(active, isVertical)
    }
}

@Composable
fun rememberHyperScrollFeedback(): HyperScrollFeedback {
    val view = LocalView.current
    val enabled = LocalHapticsEnabled.current
    return remember(view, enabled) { HyperScrollFeedback(view, enabled) }
}

/**
 * 监听 Compose `ScrollableState`（LazyRow / LazyColumn / LazyVerticalGrid），
 * 在主动拖动/惯性滑动撞到起点或终点边界的那一帧触发系统 `onScrollLimit`。
 */
@Composable
fun BindLazyScrollLimitFeedback(
    state: ScrollableState,
    isVertical: Boolean = true,
) {
    val feedback = rememberHyperScrollFeedback()
    val currentFeedback by rememberUpdatedState(feedback)
    LaunchedEffect(state, isVertical) {
        var initialized = false
        var prevCanBackward = false
        var prevCanForward = false
        snapshotFlow {
            Triple(state.isScrollInProgress, state.canScrollBackward, state.canScrollForward)
        }
            .distinctUntilChanged()
            .collect { (scrolling, canBackward, canForward) ->
                if (!initialized) {
                    initialized = true
                    prevCanBackward = canBackward
                    prevCanForward = canForward
                    return@collect
                }
                if (scrolling) {
                    if (prevCanBackward && !canBackward) {
                        currentFeedback.onScrollLimit(isVertical = isVertical, isStart = true)
                    } else if (prevCanForward && !canForward) {
                        currentFeedback.onScrollLimit(isVertical = isVertical, isStart = false)
                    }
                }
                prevCanBackward = canBackward
                prevCanForward = canForward
            }
    }
}

@RequiresApi(35)
private object ScrollFeedbackApi35 {
    fun create(view: View): ScrollFeedbackProvider? =
        runCatching { ScrollFeedbackProvider.createProvider(view) }.getOrNull()

    fun onScrollLimit(provider: ScrollFeedbackProvider, isVertical: Boolean, isStart: Boolean) {
        val axis = if (isVertical) MotionEvent.AXIS_VSCROLL else MotionEvent.AXIS_HSCROLL
        runCatching {
            provider.onScrollLimit(-1, InputDevice.SOURCE_TOUCHSCREEN, axis, isStart)
        }
    }

    fun onSnapToItem(provider: ScrollFeedbackProvider, isVertical: Boolean) {
        val axis = if (isVertical) MotionEvent.AXIS_VSCROLL else MotionEvent.AXIS_HSCROLL
        runCatching {
            provider.onSnapToItem(-1, InputDevice.SOURCE_TOUCHSCREEN, axis)
        }
    }
}

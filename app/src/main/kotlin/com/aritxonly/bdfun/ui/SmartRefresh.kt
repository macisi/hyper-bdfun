package com.aritxonly.bdfun.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import com.aritxonly.bdfun.core.application.ScaffoldDisplaySpec

/**
 * 智能刷新率修饰符：向单窗口 [com.aritxonly.bdfun.core.application.WindowDisplayCoordinator]
 * 提交页面空闲降帧租约，取代局部轮询与直接窗口帧率写入。
 */
@Composable
fun Modifier.smartRefresh(enabled: Boolean): Modifier {
    val coordinator = LocalWindowDisplayCoordinator.current ?: return this
    val playing = BackgroundPlayback.playing
    val fullscreen = BackgroundPlayback.fullscreen
    val lease = remember(coordinator) {
        coordinator.acquireScaffoldLease(
            ScaffoldDisplaySpec(
                enabled = enabled,
                backgroundPlaying = playing,
                backgroundFullscreen = fullscreen,
            ),
        )
    }
    DisposableEffect(lease) { onDispose(lease::close) }
    LaunchedEffect(lease, enabled, playing, fullscreen) {
        lease.update(
            ScaffoldDisplaySpec(
                enabled = enabled,
                backgroundPlaying = playing,
                backgroundFullscreen = fullscreen,
            ),
        )
    }
    return this.pointerInput(lease) {
        awaitPointerEventScope {
            while (true) {
                val event = awaitPointerEvent()
                if (event.changes.any { it.pressed }) lease.recordTouch()
            }
        }
    }
}

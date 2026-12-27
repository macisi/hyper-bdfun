package com.aritxonly.bdfun.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.aritxonly.bdfun.core.domain.BlurCornerRadiiPx
import com.aritxonly.bdfun.core.domain.WindowBoundsRect
import com.aritxonly.bdfun.core.domain.WindowOverlayBlurRequest
import com.aritxonly.bdfun.feature.video.presentation.VideoOutput
import com.aritxonly.teakui.material.LocalTeakMaterialSpec

/**
 * 收集播放器上层浮层控件的窗口坐标与圆角，并汇总推给底层 [VideoOutput]（API 37+ `SurfaceView.setBlurRegions`）。
 */
internal class VideoSurfaceBlurRegistry {
    private val entries = LinkedHashMap<Any, WindowOverlayBlurRequest>()
    private var attachedOutput: VideoOutput? = null
    private var enabled: Boolean = true

    fun attach(output: VideoOutput?, enabled: Boolean) {
        val prevOutput = attachedOutput
        val changed = prevOutput !== output || this.enabled != enabled
        if (prevOutput != null && prevOutput !== output) {
            prevOutput.updateSurfaceBlurRegions(emptyList())
        }
        attachedOutput = output
        this.enabled = enabled
        if (changed) push()
    }

    fun register(key: Any, request: WindowOverlayBlurRequest) {
        if (entries[key] == request) return
        entries[key] = request
        push()
    }

    fun unregister(key: Any) {
        if (entries.remove(key) != null) {
            push()
        }
    }

    fun clear() {
        entries.clear()
        attachedOutput?.updateSurfaceBlurRegions(emptyList())
        attachedOutput = null
    }

    private fun push() {
        val output = attachedOutput ?: return
        output.updateSurfaceBlurRegions(
            if (enabled) entries.values.toList() else emptyList(),
        )
    }
}

internal val LocalVideoSurfaceBlurRegistry = staticCompositionLocalOf<VideoSurfaceBlurRegistry?> { null }

@Composable
internal fun rememberVideoSurfaceBlurRegistry(
    output: VideoOutput?,
    enabled: Boolean,
): VideoSurfaceBlurRegistry {
    val blurEnabled = LocalTeakMaterialSpec.current.blurEnabled && enabled
    val registry = remember { VideoSurfaceBlurRegistry() }
    SideEffect { registry.attach(output, blurEnabled) }
    DisposableEffect(registry) { onDispose { registry.clear() } }
    return registry
}

/**
 * 声明当前浮层需要对其背后的视频 `SurfaceView` 做硬件级圆角高斯模糊。
 * [alpha] 应与浮层自身淡入淡出共用同一进度；归零时区域不再投影到 Surface，
 * 节点脱离组合也会自动注销。
 */
@Composable
internal fun Modifier.videoSurfaceBlurRegion(
    cornerRadius: Dp = 0.dp,
    topStartRadius: Dp = cornerRadius,
    topEndRadius: Dp = cornerRadius,
    bottomEndRadius: Dp = cornerRadius,
    bottomStartRadius: Dp = cornerRadius,
    blurRadius: Dp = 24.dp,
    alpha: () -> Float = { 1f },
    enabled: Boolean = true,
): Modifier {
    val registry = LocalVideoSurfaceBlurRegistry.current
    if (!enabled || registry == null) return this
    val density = LocalDensity.current
    val key = remember { Any() }
    val blurPx = with(density) { blurRadius.toPx() }
    val cornersPx = with(density) {
        BlurCornerRadiiPx(
            topStart = topStartRadius.toPx(),
            topEnd = topEndRadius.toPx(),
            bottomEnd = bottomEndRadius.toPx(),
            bottomStart = bottomStartRadius.toPx(),
        )
    }
    val bounds = remember { mutableStateOf<WindowBoundsRect?>(null) }
    val currentRegistry by rememberUpdatedState(registry)
    val currentAlpha by rememberUpdatedState(alpha)
    val currentCorners by rememberUpdatedState(cornersPx)
    val currentBlurPx by rememberUpdatedState(blurPx)
    fun publish() {
        val rect = bounds.value ?: return
        currentRegistry.register(
            key,
            WindowOverlayBlurRequest(
                overlayInWindow = rect,
                corners = currentCorners,
                blurRadiusPx = currentBlurPx,
                alpha = currentAlpha().coerceIn(0f, 1f),
            ),
        )
    }
    DisposableEffect(registry, key) {
        onDispose {
            bounds.value = null
            registry.unregister(key)
        }
    }
    // 模糊 Alpha 必须与面板淡入淡出共用同一进度；否则面板淡出后 Surface 模糊会多停留一段。
    LaunchedEffect(registry, key) {
        snapshotFlow { currentAlpha() }.collect { publish() }
    }
    return this.onGloballyPositioned { coords ->
        if (!coords.isAttached) {
            bounds.value = null
            registry.unregister(key)
            return@onGloballyPositioned
        }
        val rect = coords.boundsInWindow()
        if (rect.width <= 1f || rect.height <= 1f) {
            bounds.value = null
            registry.unregister(key)
            return@onGloballyPositioned
        }
        bounds.value = WindowBoundsRect(rect.left, rect.top, rect.right, rect.bottom)
        publish()
    }
}

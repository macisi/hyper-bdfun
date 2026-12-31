package com.aritxonly.bdfun.ui

import android.graphics.Rect
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

/**
 * 一键三连的流体水波纹。
 *
 * 按下时抓一次**整页**画面，之后由 RuntimeShader 采样这张位图。
 * 按住期间一圈接一圈往外荡，三连完成时再放更大的几圈；所有波峰都带尾部淡出。
 * 使用纯 Compose Canvas（不挂载 AndroidView、不挂任何指针输入节点），
 * 168dp 的视觉扩散区域完全透传点击，不会拦截上方 UP 主头像等邻近控件的触摸事件。
 */
@Composable
internal fun LikeRipple(
    holding: Boolean,
    burst: Int,
    modifier: Modifier = Modifier,
    activity: android.app.Activity?,
) {
    val engine = remember { LikeRippleEngine() }
    var rect by remember { mutableStateOf<Rect?>(null) }
    var lastBurst by remember { mutableIntStateOf(0) }
    var frameNs by remember { mutableLongStateOf(0L) }
    var capturing by remember { mutableStateOf(false) }
    val density = LocalDensity.current.density

    DisposableEffect(engine) {
        onDispose { engine.release() }
    }

    LaunchedEffect(burst, rect) {
        if (burst != lastBurst) {
            lastBurst = burst
            if (burst > 0) {
                val widthPx = rect?.width()?.coerceAtLeast(1) ?: (168f * density).roundToInt()
                engine.burst(System.nanoTime(), widthPx)
                frameNs = System.nanoTime()
            }
        }
    }

    LaunchedEffect(holding, rect) {
        if (!holding) return@LaunchedEffect
        val widthPx = rect?.width()?.coerceAtLeast(1) ?: (168f * density).roundToInt()
        engine.startHolding(System.nanoTime(), widthPx)
        frameNs = System.nanoTime()
        while (true) {
            delay(320L)
            val currentWidth = rect?.width()?.coerceAtLeast(1) ?: widthPx
            engine.spawnHoldingCrest(System.nanoTime(), currentWidth)
        }
    }

    BindLikeRippleCapture(
        holding = holding,
        rect = rect,
        activity = activity,
        engine = engine,
        onCapturingChange = { capturing = it },
        onFrame = { frameNs = it },
    )

    val active = holding || engine.hasActiveCrests
    LaunchedEffect(active) {
        if (!active) return@LaunchedEffect
        while (holding || engine.hasActiveCrests) {
            val now = withFrameNanos { it }
            engine.pruneExpired(now)
            frameNs = now
            if (!holding && !engine.hasActiveCrests) break
        }
    }

    // Canvas 无 pointerInput/AndroidView，168dp 视觉扩散区完全透传，不拦截上方 UP 主头像点击。
    Canvas(
        modifier = modifier
            .requiredSize(168.dp)
            .onGloballyPositioned { coords ->
                val b = coords.boundsInWindow()
                rect = Rect(b.left.roundToInt(), b.top.roundToInt(), b.right.roundToInt(), b.bottom.roundToInt())
            },
    ) {
        val now = frameNs
        if (capturing || now == 0L) return@Canvas
        drawIntoCanvas { canvas ->
            engine.draw(canvas.nativeCanvas, size.width, size.height, density, now)
        }
    }
}

@Composable
private fun BindLikeRippleCapture(
    holding: Boolean,
    rect: Rect?,
    activity: android.app.Activity?,
    engine: LikeRippleEngine,
    onCapturingChange: (Boolean) -> Unit,
    onFrame: (Long) -> Unit,
) {
    LaunchedEffect(holding, rect, activity) {
        if (!holding) return@LaunchedEffect
        val r = rect ?: return@LaunchedEffect
        val window = activity?.window ?: return@LaunchedEffect
        val decor = window.decorView
        val width = decor.width
        val height = decor.height
        if (width <= 0 || height <= 0 || r.width() <= 0 || r.height() <= 0) return@LaunchedEffect
        val bitmap = engine.obtainContentBitmap(width, height)
        engine.setContentOrigin(r.left, r.top)
        // 抓帧前隐藏波纹一帧，避免把上一轮波纹一起拍进底图。
        onCapturingChange(true)
        withFrameNanos { }
        PixelCopy.request(
            window,
            Rect(0, 0, width, height),
            bitmap,
            { result ->
                if (result == PixelCopy.SUCCESS && !bitmap.isRecycled) engine.setBitmap(bitmap)
                onCapturingChange(false)
                onFrame(System.nanoTime())
            },
            Handler(Looper.getMainLooper()),
        )
    }
}

package com.aritxonly.bdfun.ui

import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.dp
import com.aritxonly.teakui.chrome.TeakMotion
import kotlin.math.roundToInt

internal val LocalCommentExpansion = compositionLocalOf<CommentExpansionState?> { null }
internal val LocalCommentIndex = compositionLocalOf<Int?> { null }

internal class CommentExpansionState {
    val waves = mutableStateMapOf<Int, CommentWave>()
}

// 高度变化由正文负责，列表插入、删除等操作仍使用原生的条目位移动画。
@Composable
internal fun allowCommentPlacementAnimation() =
    TeakMotion.enabled && LocalCommentExpansion.current?.waves.isNullOrEmpty()

internal class CommentWave {
    private val from = FloatArray(8)
    private var start = 0f
    private var expanding = true
    var phase by mutableFloatStateOf(0f)
        private set

    fun update(open: Boolean, value: Float) {
        if (open != expanding) {
            for (i in from.indices) from[i] = offset(i + 1)
            start = phase
            expanding = open
        }
        phase = value
    }

    fun offset(distance: Int): Float {
        if (distance !in 1..8) return 0f
        val span = if (expanding) 1f - start else start
        if (span <= 0f) return 0f
        val elapsed = (kotlin.math.abs(phase - start) / span).coerceIn(0f, 1f)
        return from[distance - 1] * (1f - elapsed) +
            commentGapDelta(elapsed, distance, expanding) * span
    }
}

/** 逐行延迟约 22ms，平滑压缩或放松行间留白，首尾都回到原间距。 */
internal fun commentGapDelta(progress: Float, distance: Int, expanding: Boolean): Float {
    if (distance !in 1..8 || progress <= 0f || progress >= 1f) return 0f
    val t = ((progress - (distance - 1) * 0.05f) / 0.65f).coerceIn(0f, 1f)
    val u = 2f * minOf(t, 1f - t)
    val pulse = u * u * (3f - 2f * u)
    return if (expanding) -pulse else pulse
}

@Composable
internal fun TrackCommentExpansion(moving: Boolean, expanded: Boolean, phase: Float) {
    val list = LocalCommentExpansion.current ?: return
    val index = LocalCommentIndex.current ?: return
    if (!moving) return
    val wave = remember(list, index) { CommentWave().apply { if (!expanded) update(true, 1f) } }
    DisposableEffect(list, index) {
        list.waves[index] = wave
        onDispose { list.waves.remove(index) }
    }
    SideEffect { wave.update(expanded, phase) }
}

/** 只调整已有的上内边距，不偏移整张卡片。多条同时动画时也保留至少 4dp。 */
@Composable
internal fun Modifier.commentRowSpacing(): Modifier {
    val list = LocalCommentExpansion.current
    val index = LocalCommentIndex.current
    return layout { measurable, constraints ->
        val padding = 10.dp.roundToPx()
        var delta = 0f
        if (index != null && list != null) {
            for ((source, wave) in list.waves) delta += wave.offset(index - source)
        }
        val top = padding + (6.dp.toPx() * delta.coerceIn(-1f, 1f)).roundToInt()
        val child = measurable.measure(constraints)
        layout(child.width, constraints.constrainHeight(child.height + top + padding)) {
            child.placeRelative(0, top)
        }
    }
}

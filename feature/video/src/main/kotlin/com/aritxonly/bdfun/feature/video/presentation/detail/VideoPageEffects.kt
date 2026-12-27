package com.aritxonly.bdfun.ui


import androidx.activity.compose.BackHandler
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.launch

@Composable
fun rememberVideoActivityEntry(
    snapshot: com.aritxonly.bdfun.core.model.video.VideoItem?, requestedBvid: String?, requestedAid: Long,
    host: VideoActivityHostActions, factory: com.aritxonly.bdfun.feature.video.application.VideoStateFactory,
): com.aritxonly.bdfun.core.model.video.VideoItem? {
    val entry = remember { factory.entry(snapshot) }
    val state by entry.state.collectAsState()
    if (state.video == null) {
        LaunchedEffect(Unit) {
            if (entry.resolve(requestedBvid, requestedAid) ==
                com.aritxonly.bdfun.feature.video.application.VideoEntryResolution.Close) host.finish()
        }
    }
    return state.video
}

@Composable
fun BindVideoActivityQueue(
    video: com.aritxonly.bdfun.core.model.video.VideoItem, ui: VideoActivityPageStateHolder, host: VideoActivityHostActions,
    queue: com.aritxonly.bdfun.core.application.PlaybackQueueStateHolder,
    autoNextRequest: () -> Int,
    loopMode: () -> Int = { 0 },
    preserveQueue: Boolean = false,
    onQueueCleared: () -> Unit = {},
    consumeAutoNextTarget: () -> AutoNextTarget? = { null },
    onBeforeOpenNext: () -> Unit = {},
) {
    LaunchedEffect(video.bvid) {
        if (!queue.contains(video.bvid)) {
            if (!preserveQueue) {
                queue.clear()
                onQueueCleared()
            }
        } else queue.select(video.bvid)
    }
    var consumedAutoNext by ui.consumedAutoNext
    LaunchedEffect(autoNextRequest()) {
        val tick = autoNextRequest()
        if (tick == consumedAutoNext) return@LaunchedEffect
        consumedAutoNext = tick
        val planned = consumeAutoNextTarget()
        if (planned != null) {
            onBeforeOpenNext()
            host.openVideo(planned.item)
            queue.commitTarget(planned.trackKey, planned.targetIndex)
            host.finish()
            return@LaunchedEffect
        }
        val next = queue.next(loopList = loopMode() == 2) ?: return@LaunchedEffect
        onBeforeOpenNext()
        host.openVideo(next)
        host.finish()
    }
}

@Composable
fun BindVideoActivityWindow(
    immersiveStatus: Boolean, ui: VideoActivityPageStateHolder, host: VideoActivityHostActions,
) {
    var comments by ui.comments
    var danmakuInputOpen by ui.danmakuInputOpen
    LaunchedEffect(immersiveStatus) {
        if (!host.hasWindow()) return@LaunchedEffect
        runCatching { host.applyStatusBarStyle(immersiveStatus) }
        runCatching { host.resyncSystemBars() }
    }
    LaunchedEffect(comments) {
        if (comments == null) ui.commentBackProgress.floatValue = 0f
    }
    val scope = rememberCoroutineScope()
    val backAnim = remember { Animatable(0f) }
    val predictiveBack = com.aritxonly.teakui.theme.LocalTeakPredictiveBackEnabled.current
    if (predictiveBack) {
        PredictiveBackHandler(enabled = comments != null) { events ->
            try {
                events.collect { event ->
                    val p = event.progress.coerceIn(0f, 1f)
                    backAnim.snapTo(p)
                    ui.commentBackProgress.floatValue = p
                }
                comments = null
                ui.commentBackProgress.floatValue = 0f
                backAnim.snapTo(0f)
            } catch (cancelled: CancellationException) {
                scope.launch {
                    backAnim.animateTo(0f, spring(dampingRatio = 0.85f, stiffness = 420f)) {
                        ui.commentBackProgress.floatValue = value
                    }
                }
                throw cancelled
            }
        }
    } else {
        BackHandler(enabled = comments != null) {
            comments = null
            ui.commentBackProgress.floatValue = 0f
            scope.launch { backAnim.snapTo(0f) }
        }
    }
    BackHandler(enabled = danmakuInputOpen) { danmakuInputOpen = false }
}

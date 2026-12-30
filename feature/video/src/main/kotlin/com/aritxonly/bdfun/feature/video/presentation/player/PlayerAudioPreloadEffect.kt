package com.aritxonly.bdfun.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first

/** 听视频模式在当前曲目剩余不足 15 秒时静默预取下一首纯音频分片（去重与网络选档由 ListenContinuationCoordinator 统一裁决）。 */
@Composable
fun BindAudioNextPreload(
    request: AudioPreloadRequest,
    playing: Boolean,
    positionMs: () -> Long,
    durationMs: () -> Long,
    onPreloadNextAudio: (suspend (AudioPreloadRequest) -> Unit)?,
) {
    val latestRequest by rememberUpdatedState(request)
    val latestPreload by rememberUpdatedState(onPreloadNextAudio)
    LaunchedEffect(request, playing) {
        val preload = latestPreload ?: return@LaunchedEffect
        if (!request.mode.audioOnly || !playing || request.bvid.isBlank() || request.cid <= 0L) return@LaunchedEffect
        val (pos, dur) = snapshotFlow {
            val d = durationMs()
            val p = positionMs()
            if (d > 20_000L && (d - p) in 1L..15_000L) p to d else null
        }.filterNotNull().first()
        runCatching { preload(latestRequest.copy(positionMs = pos, durationMs = dur)) }
    }
}

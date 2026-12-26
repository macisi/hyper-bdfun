package com.aritxonly.bdfun.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import com.aritxonly.bdfun.core.model.video.VideoDetail
import kotlinx.coroutines.flow.first

private class AudioNextPreloadStateHolder {
    // 使用普通字段保存已触发 key，避免在 LaunchedEffect 内写 State 触发重组把自身取消。
    var lastTriggeredKey: String? = null
}

/** 听视频模式在当前曲目剩余不足 15 秒时静默预取下一首纯音频分片（每曲仅触发一次）。 */
@Composable
fun BindAudioNextPreload(
    detail: VideoDetail?,
    bvid: String,
    cid: Long,
    audioOnly: Boolean,
    playing: Boolean,
    positionMs: () -> Long,
    durationMs: () -> Long,
    loopMode: Int,
    onPreloadNextAudio: (suspend (VideoDetail?, String, Long, Int) -> Unit)?,
) {
    val state = remember { AudioNextPreloadStateHolder() }
    val latestDetail by rememberUpdatedState(detail)
    val latestPreload by rememberUpdatedState(onPreloadNextAudio)
    LaunchedEffect(bvid, cid, audioOnly, playing, loopMode) {
        val preload = latestPreload ?: return@LaunchedEffect
        if (!audioOnly || !playing || bvid.isBlank() || cid <= 0L) return@LaunchedEffect
        val key = "$bvid:$cid:$loopMode"
        if (state.lastTriggeredKey == key) return@LaunchedEffect
        snapshotFlow {
            val d = durationMs()
            val p = positionMs()
            d > 20_000L && (d - p) in 1L..15_000L
        }.first { it }
        state.lastTriggeredKey = key
        runCatching { preload(latestDetail, bvid, cid, loopMode) }
    }
}

package com.aritxonly.bdfun.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.remember
import com.aritxonly.bdfun.feature.video.application.VideoMetadataStateHolder
import com.aritxonly.bdfun.feature.video.application.VideoPlaybackSelectionStateHolder
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

class VideoScreenStateHolders(
    val controllers: VideoDetailControllers,
    val metadata: VideoMetadataStateHolder,
    val ui: VideoDetailUiStateHolder,
    val description: VideoDescriptionStateHolder,
)

@Composable
fun rememberVideoScreenStateHolders(
    request: VideoScreenRequest, ports: VideoDetailStatePorts,
): VideoScreenStateHolders {
    val settings = ports.settings
    val readCache = ports.readCache
    val video = request.video
    val portrait = LocalPortraitMode.current
    val coordinator = LocalPlaybackWindowCoordinator.current
    val fullscreenProxy = if (coordinator != null) {
        val fullscreenFlow = remember(coordinator) { coordinator.state.map { it.fullscreen }.distinctUntilChanged() }
        val fullscreenValue = fullscreenFlow.collectAsState(initial = coordinator.state.value.fullscreen)
        remember(coordinator) {
            object : MutableState<Boolean> {
                override var value: Boolean
                    get() = fullscreenValue.value
                    set(value) { coordinator.setFullscreen(value) }
                override fun component1(): Boolean = value
                override fun component2(): (Boolean) -> Unit = { value = it }
            }
        }
    } else null
    val prepared = remember(video.bvid) {
        portrait?.selected?.takeIf {
            it.item.bvid == video.bvid && it.item.cid == video.cid && it.preferredQuality == request.defaultQuality
        }
    }
    val detail = remember(video.bvid) { prepared?.detail ?: ports.controllers.detail(readCache.related(video.bvid).orEmpty()) }
    val selection = remember(video.bvid) {
        val explicit = when {
            request.initialSeekMs > 0L -> request.initialSeekMs
            settings.resumePlayback -> video.startPositionMs
            else -> 0L
        }
        val local = if (explicit <= 0L && settings.resumePlayback) {
            ports.progress.resumeFor(video.bvid, video.cid)
        } else {
            0L
        }
        VideoPlaybackSelectionStateHolder(video.bvid, video.cid, request.defaultQuality,
            if (prepared != null) 0L else if (explicit > 0L) explicit else local).also {
            if (prepared != null) it.restoreCid(prepared.cid, video.cid)
        }
    }
    val ui = remember(fullscreenProxy) {
        VideoDetailUiStateHolder(
            initialFullscreen = portrait?.active == true,
            fullscreenState = fullscreenProxy,
        ).apply { metaReady.value = prepared != null }
    }
    val interaction = remember(video.bvid) { prepared?.interaction ?: ports.controllers.interaction() }
    val metadata = remember(video.bvid) { prepared?.metadata ?: ports.controllers.metadata() }
    val description = remember(video.bvid) { VideoDescriptionStateHolder() }
    return remember(detail, interaction, selection, metadata, ui, description) {
        VideoScreenStateHolders(VideoDetailControllers(detail, interaction, selection, readCache), metadata, ui, description)
    }
}

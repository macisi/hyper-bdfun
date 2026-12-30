package com.aritxonly.bdfun.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import com.aritxonly.bdfun.core.application.DownloadQueueStateHolder
import com.aritxonly.bdfun.core.model.cache.CachedVideo
import com.aritxonly.bdfun.core.model.video.PlayInfo
import com.aritxonly.bdfun.core.model.video.Quality
import com.aritxonly.bdfun.core.model.video.VideoDetail
import com.aritxonly.bdfun.feature.video.application.VideoDetailLaunchRequest
import com.aritxonly.bdfun.feature.video.application.VideoDetailSession
import com.aritxonly.bdfun.feature.video.application.VideoDetailSessionDependencies
import com.aritxonly.bdfun.feature.video.application.VideoDetailSessionSettings
import com.aritxonly.bdfun.feature.video.application.VideoOfflineCachePort
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

class VideoScreenStateHolders(
    val session: VideoDetailSession,
    val ui: VideoDetailUiStateHolder,
    val description: VideoDescriptionStateHolder,
)

@Composable
fun rememberVideoScreenStateHolders(
    isLoggedIn: () -> Boolean,
    request: VideoScreenRequest,
    ports: VideoDetailScreenPorts,
): VideoScreenStateHolders {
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
    val latestIsLoggedIn = rememberUpdatedState(isLoggedIn)
    val latestPorts = rememberUpdatedState(ports)
    val hostScope = rememberCoroutineScope()
    val prepared = remember(video.bvid) {
        portrait?.selected?.takeIf { it.session.matchesPortraitPreload(video, request.defaultQuality) }
    }
    val launchRequest = remember(
        video.bvid, video.cid, request.defaultQuality, request.epId,
        request.seasonId, request.initialSeekMs,
    ) {
        VideoDetailLaunchRequest(
            video = video,
            defaultQuality = request.defaultQuality,
            epId = request.epId,
            seasonId = request.seasonId,
            initialSeekMs = request.initialSeekMs,
        )
    }
    val sessionDeps = remember(ports.state.readCache, ports.state.progress, ports.automaticQuality) {
        VideoDetailSessionDependencies(
            readCache = ports.state.readCache,
            progressResume = { bvid, cid -> latestPorts.value.state.progress.resumeFor(bvid, cid) },
            downloads = { DownloadQueueOfflineCacheAdapter(latestPorts.value.load.downloads()) },
            sentHistory = { latestPorts.value.effects.sentHistory() },
            automaticQuality = ports.automaticQuality,
            defaultVideoQuality = { latestPorts.value.actionHost.defaultVideoQuality() },
            settings = {
                val s = latestPorts.value.load.settings
                VideoDetailSessionSettings(
                    resumePlayback = s.resumePlayback,
                    codecPreference = s.codecPreference,
                    cdnService = s.cdnService,
                    subtitlesEnabled = s.subtitlesEnabled,
                    continueAfterVideoExit = s.continueAfterVideoExit,
                )
            },
            isLoggedIn = { latestIsLoggedIn.value.invoke() },
            log = { tag, msg -> latestPorts.value.load.log(tag, msg) },
        )
    }
    val session = remember(video.bvid) {
        val preloaded = prepared?.session
        if (preloaded != null) {
            preloaded.apply { adoptIntoHost(launchRequest, sessionDeps, hostScope) }
        } else {
            ports.state.controllers.session(launchRequest, sessionDeps, hostScope)
        }
    }
    val ui = remember(fullscreenProxy) {
        VideoDetailUiStateHolder(
            initialFullscreen = portrait?.active == true,
            fullscreenState = fullscreenProxy,
        ).apply { metaReady.value = prepared != null }
    }
    val description = remember(video.bvid) { VideoDescriptionStateHolder() }
    return remember(session, ui, description) { VideoScreenStateHolders(session, ui, description) }
}

private class DownloadQueueOfflineCacheAdapter(
    private val queue: DownloadQueueStateHolder,
) : VideoOfflineCachePort {
    override fun findPlayable(bvid: String, cid: Long): CachedVideo? = queue.findPlayable(bvid, cid)
    override fun playInfo(item: CachedVideo): PlayInfo = queue.playInfo(item)
    override fun detail(item: CachedVideo): VideoDetail = queue.detail(item)
    override fun enqueue(
        detail: VideoDetail,
        quality: Quality,
        cid: Long,
        audioUrl: String?,
        durationSec: Int,
        rawAudioUrl: String?,
    ): Boolean = queue.enqueue(detail, quality, cid, audioUrl, durationSec, rawAudioUrl)
}

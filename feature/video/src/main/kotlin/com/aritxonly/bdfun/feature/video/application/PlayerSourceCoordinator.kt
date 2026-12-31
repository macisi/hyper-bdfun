package com.aritxonly.bdfun.feature.video.application

import com.aritxonly.bdfun.core.application.PlaybackController
import com.aritxonly.bdfun.core.application.PlaybackFailure
import com.aritxonly.bdfun.core.application.buildPlaybackDashSource
import com.aritxonly.bdfun.core.domain.PlaybackAudioPreference
import com.aritxonly.bdfun.core.domain.PlaybackRecoveryAction
import com.aritxonly.bdfun.core.domain.VideoStreamRequest
import com.aritxonly.bdfun.core.domain.isTransientPlaybackNetworkFailure
import com.aritxonly.bdfun.core.domain.resolvePlaybackSourceUrls
import com.aritxonly.bdfun.core.domain.selectPlaybackRecovery
import com.aritxonly.bdfun.core.domain.shouldAutoStartPlayback
import com.aritxonly.bdfun.core.model.video.PlayInfo
import com.aritxonly.bdfun.core.model.video.Quality
import com.aritxonly.bdfun.core.model.video.VideoDetail
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * 播放器源准备与错误恢复深协调器：统一收口起播准备、规范化 URL 去重、听视频进出切源、
 * 过期 URL 续期、CDN/解码失败级联回退、无损降级同步及音轨偏好切换。
 */
class PlayerSourceCoordinator(
    private val playback: PlaybackController,
    private val ports: PlayerSourcePorts,
    parentScope: CoroutineScope,
    initialState: PlayerSourceInitialState = PlayerSourceInitialState(),
    private var detailProvider: () -> VideoDetail? = { null },
    private var refreshPlayInfoProvider: () -> (suspend () -> Pair<PlayInfo, () -> Unit>?)? = { null },
    private val continuationProvider: () -> PlaybackContinuationStateHolder? = { null },
) {
    private val coordinatorScope = CoroutineScope(
        parentScope.coroutineContext + SupervisorJob(parentScope.coroutineContext[Job]),
    )

    private var prepared = PreparedSourceSnapshot(
        mediaKey = initialState.preparedMediaKey,
        videoUrl = initialState.preparedVideoUrl,
        audioUrl = initialState.preparedAudioUrl,
    )
    private var renderedMediaKey: String? = initialState.renderedMediaKey
    private var usingFallback: Boolean = false
    private var usingOriginal: Boolean = false
    private var compatibilityUrl: String? = null
    private var audioPreference: PlaybackAudioPreference = initialState.audioPreference
    private var audioMuxedOnlyFallback: Boolean = false

    private var latestRequest: PlayerSourceRequest? = null
    private var lastResetAnchor: ResetAnchor? = null
    private var prepareJob: Job? = null
    private var prepareGeneration: Long = 0L
    private var compatibilityJob: Job? = null
    private var compatibilityGeneration: Long = 0L
    private var compatibilityTargetKey: String? = null

    private val mutableState = MutableStateFlow(projectUiState())
    val state: StateFlow<PlayerSourceUiState> = mutableState.asStateFlow()

    init { observeAudioFallback(initialState.initialAudioFallbackActive) }

    fun updateAuxiliaryProviders(
        detail: () -> VideoDetail?,
        refreshPlayInfo: () -> (suspend () -> Pair<PlayInfo, () -> Unit>?)?,
    ) {
        detailProvider = detail
        refreshPlayInfoProvider = refreshPlayInfo
    }

    fun handoffSnapshot(): PlayerSourceHandoffSnapshot = PlayerSourceHandoffSnapshot(
        prepared.mediaKey, prepared.videoUrl, prepared.audioUrl, audioPreference,
    )

    /** 同步最新的媒体输入快照；在单次收口内完成回退复位、去重判别与异步起播准备。 */
    fun sync(request: PlayerSourceRequest): Job {
        latestRequest = request
        val anchor = ResetAnchor(request.bvid, request.cid, request.info, if (request.autoQuality) null else request.quality?.id)
        if (lastResetAnchor != anchor) {
            lastResetAnchor = anchor
            resetRecoveryState()
            ports.diagnostics.log(
                "PLAYER",
                "quality-change bvid=${request.bvid} q=${request.quality?.id} auto=${request.autoQuality} " +
                    "hasInfo=${request.info != null} qualities=${request.info?.qualities?.size ?: 0}",
            )
        }
        playback.setAutomaticVideoQuality(request.autoQuality)
        return schedulePrepare()
    }

    /** 首帧渲染完成时将已准备的 mediaKey 提升为已出画键。 */
    fun onRenderedFirstFrame() {
        if (renderedMediaKey != prepared.mediaKey) {
            renderedMediaKey = prepared.mediaKey
            publishUiState()
        }
        val req = latestRequest
        ports.diagnostics.log("PLAYER", "first-frame bvid=${req?.bvid.orEmpty()} q=${req?.quality?.id}")
    }

    /** 手动切换音轨偏好：优先原位无感切换，失败或正处于回退态时直接重备源，不依赖版本号计数器。 */
    fun selectAudioPreference(preference: PlaybackAudioPreference): Job? {
        audioPreference = preference
        val resetFallback = usingFallback || usingOriginal || compatibilityUrl != null
        if (resetFallback) resetRecoveryState() else publishUiState()
        val switchedInPlace = playback.selectAudioPreference(preference)
        if (!switchedInPlace || resetFallback) return schedulePrepare()
        val req = latestRequest ?: return null
        resolvePlaybackSourceUrls(
            req.quality, effectiveInfo(req.info), usingOriginal = false, usingFallback = false,
            supportsDolbyAudio = ports.supportsDolbyAudio, audioPreference = preference,
        )?.audioUrl?.let { prepared = prepared.copy(audioUrl = it) }
        return null
    }

    /** 处理播放异常并按 `RetryOriginal -> RetryFallback -> CompatibilityStream -> Fail` 推进。 */
    fun onPlaybackError(error: PlaybackFailure): Boolean {
        val req = latestRequest
        val quality = req?.quality
        val rawInfo = req?.info
        val info = effectiveInfo(rawInfo)
        ports.diagnostics.log(
            "PLAYER",
            "error code=${error.code} q=${quality?.id} usingOriginal=$usingOriginal " +
                "usingFallback=$usingFallback message=${error.message?.take(300)}",
        )
        if (isTransientPlaybackNetworkFailure(error.code)) {
            ports.diagnostics.toast("网络连接中断，请检查网络后重试")
            req?.bvid?.let(ports.diagnostics.onTerminalError)
            return true
        }
        val sameSource = isSameRecoverySource(
            quality, info, req?.audioOnly == true, ports.supportsDolbyAudio, audioPreference,
        )
        return when (selectPlaybackRecovery(quality, info, usingOriginal || sameSource, usingFallback)) {
            PlaybackRecoveryAction.RetryOriginal -> {
                usingOriginal = true
                schedulePrepare()
                false
            }
            PlaybackRecoveryAction.RetryFallback -> {
                usingFallback = true
                publishUiState()
                ports.diagnostics.toast("当前清晰度播放失败，已切换到兼容画质")
                schedulePrepare()
                false
            }
            PlaybackRecoveryAction.Fail -> handleCompatibilityFallbackOrFail(req, rawInfo)
        }
    }

    /** 释放协调器拥有的全部异步任务与监听。 */
    fun close() {
        prepareJob?.cancel()
        compatibilityJob?.cancel()
        coordinatorScope.cancel()
    }

    private fun handleCompatibilityFallbackOrFail(req: PlayerSourceRequest?, info: PlayInfo?): Boolean {
        val detail = req?.detail ?: detailProvider()
        val canRequest = !usingFallback && req != null && detail != null &&
            req.cid > 0L && info?.qualities?.isNotEmpty() == true
        if (!canRequest) {
            ports.diagnostics.toast("播放失败，请尝试切换清晰度")
            req?.bvid?.let(ports.diagnostics.onTerminalError)
            return true
        }
        val targetKey = "${req.mediaKey}:${req.quality?.id}"
        if (compatibilityJob?.isActive == true && compatibilityTargetKey == targetKey) return false
        compatibilityJob?.cancel()
        val compatGen = ++compatibilityGeneration
        compatibilityTargetKey = targetKey
        val streamRequest = VideoStreamRequest(detail, req.quality?.id ?: 80, req.cid)
        compatibilityJob = coordinatorScope.launch {
            val url = try {
                ports.compatibilityStream.resolve(streamRequest)?.takeIf { it.isNotBlank() }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                null
            }
            if (compatGen != compatibilityGeneration) return@launch
            compatibilityTargetKey = null
            if (url == null) {
                ports.diagnostics.toast("播放失败，请尝试切换清晰度")
                ports.diagnostics.onTerminalError(req.bvid)
            } else {
                compatibilityUrl = url
                usingFallback = true
                publishUiState()
                ports.diagnostics.toast("当前清晰度播放失败，已切换到兼容画质")
                schedulePrepare()
            }
        }
        return false
    }

    private fun observeAudioFallback(initialAudioFallbackActive: Boolean) {
        coordinatorScope.launch(start = CoroutineStart.UNDISPATCHED) {
            var wasFallback = initialAudioFallbackActive || playback.audioFallbackActive.value
            playback.audioFallbackActive.collect { nowFallback ->
                if (!wasFallback && nowFallback) {
                    audioPreference = PlaybackAudioPreference.Standard
                    val req = latestRequest
                    resolvePlaybackSourceUrls(
                        req?.quality, effectiveInfo(req?.info), usingOriginal, usingFallback,
                        supportsDolbyAudio = false, audioPreference = PlaybackAudioPreference.Standard,
                    )?.audioUrl?.let { prepared = prepared.copy(audioUrl = it) }
                    publishUiState()
                    ports.diagnostics.toast("当前设备无损音轨解码异常，已自动切换至标准音质")
                }
                wasFallback = nowFallback
            }
        }
    }

    private fun schedulePrepare(): Job {
        prepareJob?.cancel()
        val generation = ++prepareGeneration
        val job = coordinatorScope.launch { prepareCurrent(generation) }
        prepareJob = job
        return job
    }

    private suspend fun prepareCurrent(generation: Long) {
        val request = latestRequest ?: return
        val mediaKey = request.mediaKey
        val info = effectiveInfo(request.info)
        val quality = request.quality
        val audioOnly = request.audioOnly
        val activeAudioPref = resolveActiveAudioPreference(mediaKey)
        val urls = resolvePlaybackSourceUrls(
            quality, info, usingOriginal, usingFallback,
            supportsDolbyAudio = ports.supportsDolbyAudio, audioPreference = activeAudioPref,
        ) ?: return logNoSource(request, info)
        updateAudioMuxedOnlyFallback(audioOnly, info)
        ports.diagnostics.log(
            "PLAYER",
            "source bvid=${request.bvid} q=${quality?.id} auto=${request.autoQuality} " +
                "usingOriginal=$usingOriginal usingFallback=$usingFallback " +
                "video=${describeMediaUrlForLog(urls.videoUrl)} audio=${describeMediaUrlForLog(urls.audioUrl)}",
        )
        val enablingAuto = request.autoQuality && !prepared.autoQuality && !audioOnly
        val unchanged = canKeepPreparedSource(
            prepared, mediaKey, audioOnly, urls.videoUrl, urls.audioUrl,
            usingOriginal, usingFallback, playback.state.value.error != null,
        )
        if (!enablingAuto && unchanged) {
            if (!request.autoQuality && !audioOnly && prepared.autoQuality && quality != null) {
                playback.selectVideoQuality(quality.id)
            }
            prepared = prepared.copy(autoQuality = request.autoQuality)
            continuationProvider()?.cancel(request.cid)
            ports.diagnostics.log("PLAYER", "source-keep bvid=${request.bvid} q=${quality?.id} audioOnly=$audioOnly")
            return
        }
        commitPreparedSource(generation, request, info, urls.videoUrl, urls.audioUrl)
    }

    private suspend fun commitPreparedSource(
        generation: Long,
        request: PlayerSourceRequest,
        info: PlayInfo?,
        videoUrl: String,
        audioUrl: String?,
    ) {
        val mediaKey = request.mediaKey
        val audioOnly = request.audioOnly
        val dash = if (usingOriginal || usingFallback) null else info?.let {
            buildPlaybackDashSource(it, request.quality?.id ?: 0, audioOnly = audioOnly)
        }
        val previousKey = prepared.mediaKey
        saveProgressOnPartSwitch(previousKey, mediaKey)
        val localResume = resolveLocalResumePosition(request, previousKey)
        val requestedStart = shouldAutoStartPlayback(ports.autoPlay(), continuationProvider()?.peek(request.cid) == true)
        val effectiveAutoPlay = ports.windowGate.awaitEffectiveAutoPlay(requestedStart) ?: return
        if (generation != prepareGeneration) return
        continuationProvider()?.consume(request.cid)
        val committedVideo = resolveCommittedVideoUrl(audioOnly, dash, videoUrl, audioUrl)
        prepared = PreparedSourceSnapshot(
            mediaKey, request.autoQuality, committedVideo, audioUrl, usingOriginal, usingFallback,
        )
        publishUiState()
        val next = createPlaybackSource(
            request.bvid, videoUrl, audioUrl, mediaKey, ports.userAgent,
            if (request.resumePositionMs > 0L) request.resumePositionMs else localResume,
            effectiveAutoPlay, ports.speed(), info?.fallbackUrl?.takeIf { it.isNotBlank() },
            dash, request.quality?.videoTarget(), audioOnly,
        )
        val onRefreshPlayInfo = refreshPlayInfoProvider()
        val refresher = if (onRefreshPlayInfo != null && !videoUrl.startsWith("file://", ignoreCase = true)) {
            createSourceRefresher(
                request.bvid, mediaKey, ports,
                { liveRefreshContext(mediaKey, request.quality, audioOnly) },
                onRefreshPlayInfo, ::applyRefreshedCommit,
            )
        } else null
        if (audioOnly) ports.setVideoEnabled(false)
        ports.prepareSink.prepare(next, refresher)
    }

    private fun liveRefreshContext(mediaKey: String, fallbackQuality: Quality?, fallbackAudioOnly: Boolean): LiveRefreshContext {
        val active = latestRequest?.takeIf { it.mediaKey == mediaKey }
        return LiveRefreshContext(
            active?.quality ?: fallbackQuality, active?.audioOnly ?: fallbackAudioOnly,
            audioPreference, usingOriginal, usingFallback, playback.refresh().positionMs,
        )
    }

    private fun applyRefreshedCommit(commit: RefreshedSourceCommit, commitInfo: () -> Unit) {
        if (prepared.mediaKey != null && prepared.mediaKey != commit.mediaKey) return
        prepared = prepared.copy(
            mediaKey = commit.mediaKey, videoUrl = commit.preparedVideoUrl,
            audioUrl = commit.preparedAudioUrl, usingOriginal = false, usingFallback = false,
        )
        usingOriginal = false
        usingFallback = false
        compatibilityUrl = null
        lastResetAnchor = lastResetAnchor?.copy(info = commit.freshInfo)
        audioMuxedOnlyFallback = isAudioMuxedOnly(commit.audioOnly, commit.freshInfo, usingFallback = false)
        publishUiState()
        commitInfo()
    }

    private fun saveProgressOnPartSwitch(previousKey: String?, nextMediaKey: String) {
        if (!ports.resumePlayback() || previousKey == null || previousKey == nextMediaKey) return
        val previous = previousKey.split(":")
        val tick = playback.refresh()
        ports.progress.save(previous[0], previous.getOrNull(1)?.toLongOrNull() ?: 0L, tick.positionMs, tick.durationMs)
    }

    private fun resolveLocalResumePosition(request: PlayerSourceRequest, previousKey: String?): Long {
        val skipLocalResume = request.audioOnly && previousKey != null && previousKey != request.mediaKey
        return if (!skipLocalResume && ports.resumePlayback() && previousKey != request.mediaKey && request.resumePositionMs <= 0L) {
            ports.progress.resumeFor(request.bvid, request.cid)
        } else 0L
    }

    private fun resolveActiveAudioPreference(mediaKey: String): PlaybackAudioPreference {
        if (prepared.mediaKey != null && prepared.mediaKey != mediaKey) {
            val defaultPref = ports.defaultAudioPreference()
            if (audioPreference != defaultPref) {
                audioPreference = defaultPref
                publishUiState()
            }
            return defaultPref
        }
        return audioPreference
    }

    private fun resetRecoveryState() {
        compatibilityJob?.cancel()
        compatibilityJob = null
        compatibilityTargetKey = null
        compatibilityGeneration++
        val changed = usingFallback || usingOriginal || compatibilityUrl != null
        usingFallback = false
        usingOriginal = false
        compatibilityUrl = null
        if (changed) publishUiState()
    }

    private fun effectiveInfo(info: PlayInfo?): PlayInfo? =
        if (usingFallback && compatibilityUrl != null) info?.copy(fallbackUrl = compatibilityUrl) else info

    private fun updateAudioMuxedOnlyFallback(audioOnly: Boolean, info: PlayInfo?) {
        val muxedOnly = isAudioMuxedOnly(audioOnly, info, usingFallback)
        if (audioMuxedOnlyFallback != muxedOnly) {
            audioMuxedOnlyFallback = muxedOnly
            publishUiState()
        }
    }

    private fun logNoSource(request: PlayerSourceRequest, info: PlayInfo?) {
        if (info != null) continuationProvider()?.cancel(request.cid)
        ports.diagnostics.log(
            "PLAYER",
            "no-source bvid=${request.bvid} q=${request.quality?.id} hasInfo=${info != null} " +
                "qualities=${info?.qualities?.size ?: 0} usingOriginal=$usingOriginal usingFallback=$usingFallback",
        )
        if (info != null && info.qualities.isEmpty() && info.fallbackUrl.isNullOrBlank()) {
            ports.diagnostics.toast("播放地址为空，已记录日志")
        }
    }

    private fun projectUiState() = PlayerSourceUiState(
        prepared.mediaKey, renderedMediaKey, usingFallback, audioPreference, audioMuxedOnlyFallback,
    )

    private fun publishUiState() { mutableState.value = projectUiState() }
}

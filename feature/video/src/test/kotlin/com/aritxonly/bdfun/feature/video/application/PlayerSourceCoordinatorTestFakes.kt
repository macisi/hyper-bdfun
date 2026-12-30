package com.aritxonly.bdfun.feature.video.application

import com.aritxonly.bdfun.core.application.PlaybackController
import com.aritxonly.bdfun.core.application.PlaybackPhase
import com.aritxonly.bdfun.core.application.PlaybackSnapshot
import com.aritxonly.bdfun.core.application.PlaybackSource
import com.aritxonly.bdfun.core.application.PlaybackSourceRefresher
import com.aritxonly.bdfun.core.domain.PlaybackAudioPreference
import com.aritxonly.bdfun.core.domain.PlaybackProgressRepository
import com.aritxonly.bdfun.core.domain.VideoStreamRequest
import com.aritxonly.bdfun.core.model.video.AudioStream
import com.aritxonly.bdfun.core.model.video.PlayInfo
import com.aritxonly.bdfun.core.model.video.PlayInfoAudioSpec
import com.aritxonly.bdfun.core.model.video.Quality
import com.aritxonly.bdfun.core.model.video.VideoDetail
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

internal class FakePlaybackController : PlaybackController {
    private val mutableState = MutableStateFlow(PlaybackSnapshot())
    override val state: StateFlow<PlaybackSnapshot> = mutableState.asStateFlow()

    val audioFallbackFlow = MutableStateFlow(false)
    override val audioFallbackActive: StateFlow<Boolean> = audioFallbackFlow.asStateFlow()

    val preparedSources = mutableListOf<PlaybackSource>()
    val preparedRefreshers = mutableListOf<PlaybackSourceRefresher?>()
    val selectedVideoQualities = mutableListOf<Int>()
    val selectedAudioPreferences = mutableListOf<PlaybackAudioPreference>()
    val autoQualityCalls = mutableListOf<Boolean>()
    var inPlaceAudioSwitchSupported: Boolean = false

    fun publish(snapshot: PlaybackSnapshot) {
        mutableState.value = snapshot
    }

    override fun refresh(): PlaybackSnapshot = state.value

    override fun prepare(source: PlaybackSource) = prepare(source, null)

    override fun prepare(source: PlaybackSource, refresher: PlaybackSourceRefresher?) {
        preparedSources += source
        preparedRefreshers += refresher
        mutableState.value = PlaybackSnapshot(
            playing = source.autoPlay,
            playWhenReady = source.autoPlay,
            phase = PlaybackPhase.Ready,
            ready = true,
            positionMs = source.resumePositionMs,
            durationMs = state.value.durationMs,
            speed = source.speed,
        )
    }

    override fun selectVideoQuality(qualityId: Int): Boolean {
        selectedVideoQualities += qualityId
        return true
    }

    override fun setAutomaticVideoQuality(enabled: Boolean) {
        autoQualityCalls += enabled
    }

    override fun selectAudioPreference(preference: PlaybackAudioPreference): Boolean {
        selectedAudioPreferences += preference
        return inPlaceAudioSwitchSupported
    }

    override fun play() {
        mutableState.value = state.value.copy(playing = true, playWhenReady = true)
    }

    override fun pause() {
        mutableState.value = state.value.copy(playing = false, playWhenReady = false)
    }

    override fun seekTo(positionMs: Long) {
        mutableState.value = state.value.copy(positionMs = positionMs)
    }

    override fun setSpeed(speed: Float) {
        mutableState.value = state.value.copy(speed = speed)
    }

    override fun acknowledgeEnd() {
        mutableState.value = state.value.copy(ended = false)
    }

    override fun release() {
        mutableState.value = PlaybackSnapshot()
    }

    override fun addListener(listener: PlaybackController.Listener) = Unit
    override fun removeListener(listener: PlaybackController.Listener) = Unit
}

internal data class SavedProgressRecord(
    val bvid: String,
    val cid: Long,
    val positionMs: Long,
    val durationMs: Long,
)

internal class FakeProgressRepository : PlaybackProgressRepository {
    val saved = mutableListOf<SavedProgressRecord>()
    val resumePositions = mutableMapOf<Pair<String, Long>, Long>()

    override fun save(bvid: String, positionMs: Long, durationMs: Long) {
        save(bvid, 0L, positionMs, durationMs)
    }

    override fun save(bvid: String, cid: Long, positionMs: Long, durationMs: Long) {
        saved += SavedProgressRecord(bvid, cid, positionMs, durationMs)
    }

    override fun resumeFor(bvid: String): Long = resumeFor(bvid, 0L)

    override fun resumeFor(bvid: String, cid: Long): Long = resumePositions[bvid to cid] ?: 0L

    override fun clear(bvid: String) {
        resumePositions.keys.removeAll { it.first == bvid }
    }
}

internal class PlayerSourceTestEnv(
    parentScope: CoroutineScope,
    supportsDolbyAudio: Boolean = true,
    initialState: PlayerSourceInitialState = PlayerSourceInitialState(),
    initialPlaybackAudioFallback: Boolean = false,
    customSink: PlayerSourcePrepareSink? = null,
) {
    val playback = FakePlaybackController().apply {
        audioFallbackFlow.value = initialPlaybackAudioFallback
    }
    val progress = FakeProgressRepository()
    val logs = mutableListOf<Pair<String, String>>()
    val toasts = mutableListOf<String>()
    val terminalErrors = mutableListOf<String>()
    val videoEnabledCalls = mutableListOf<Boolean>()
    val compatibilityRequests = mutableListOf<VideoStreamRequest>()

    var compatibilityHandler: suspend (VideoStreamRequest) -> String? = { null }
    var windowGateHandler: suspend (Boolean) -> Boolean? = { it }
    var autoPlaySetting: Boolean = true
    var resumePlaybackSetting: Boolean = true
    var currentSpeed: Float = 1f
    var defaultAudioPref: PlaybackAudioPreference = PlaybackAudioPreference.Auto
    var refreshHandler: (suspend () -> Pair<PlayInfo, () -> Unit>?)? = null

    val coordinator = PlayerSourceCoordinator(
        playback = playback,
        ports = PlayerSourcePorts(
            userAgent = "TestUA/1.0",
            supportsDolbyAudio = supportsDolbyAudio,
            progress = progress,
            prepareSink = customSink ?: PlayerSourcePrepareSink { source, refresher ->
                playback.prepare(source, refresher)
            },
            setVideoEnabled = { videoEnabledCalls += it },
            compatibilityStream = CompatibilityStreamResolver { req ->
                compatibilityRequests += req
                compatibilityHandler(req)
            },
            windowGate = PlaybackWindowGate { requested -> windowGateHandler(requested) },
            autoPlay = { autoPlaySetting },
            resumePlayback = { resumePlaybackSetting },
            speed = { currentSpeed },
            defaultAudioPreference = { defaultAudioPref },
            diagnostics = PlayerSourceDiagnostics(
                log = { tag, msg -> logs += tag to msg },
                toast = { msg -> toasts += msg },
                onTerminalError = { bvid -> terminalErrors += bvid },
            ),
        ),
        parentScope = parentScope,
        initialState = initialState,
        refreshPlayInfoProvider = { refreshHandler },
    )
}

internal fun sampleQuality(
    id: Int = 80,
    videoUrl: String = "https://cdn-a.example.com/v/$id.m4s?sign=1",
    rawVideoUrl: String = "https://origin.example.com/v/$id.m4s?sign=orig",
): Quality = Quality(
    id = id,
    label = "${id}P",
    width = 1920,
    height = 1080,
    frameRate = "30",
    codec = "avc1",
    videoUrl = videoUrl,
    bandwidth = 2_000_000L,
    rawVideoUrl = rawVideoUrl,
    initRange = "0-999",
    indexRange = "1000-1999",
)

internal fun samplePlayInfo(
    qualities: List<Quality> = listOf(sampleQuality(80), sampleQuality(64)),
    audioUrl: String? = "https://cdn-a.example.com/a/std.m4s?sign=1",
    rawAudioUrl: String? = "https://origin.example.com/a/std.m4s?sign=orig",
    fallbackUrl: String? = null,
    dolbyUrl: String? = null,
    flacUrl: String? = null,
): PlayInfo = PlayInfo(
    qualities = qualities,
    audioUrl = audioUrl,
    fallbackUrl = fallbackUrl,
    durationMs = 120_000L,
    acceptQuality = qualities.map { it.id },
    rawAudioUrl = rawAudioUrl,
    audioSpec = PlayInfoAudioSpec(
        bandwidth = 128_000L,
        codec = "mp4a.40.2",
        initRange = "0-500",
        indexRange = "501-999",
        dolbyAudio = dolbyUrl?.let {
            AudioStream(30250, it, it, 384_000L, "ec-3", "0-500", "501-999")
        },
        flacAudio = flacUrl?.let {
            AudioStream(30251, it, it, 900_000L, "fLaC", "0-500", "501-999")
        },
    ),
)

internal fun sampleVideoDetail(bvid: String = "BV1test", cid: Long = 10L): VideoDetail =
    testDetail(bvid = bvid, aid = 100L, cid = cid)

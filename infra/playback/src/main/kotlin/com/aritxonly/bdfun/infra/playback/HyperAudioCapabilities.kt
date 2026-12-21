@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.aritxonly.bdfun.infra.playback

import android.content.Context
import android.media.AudioFormat
import android.media.AudioManager
import android.media.Spatializer
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.annotation.RequiresApi
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.common.TrackSelectionParameters
import androidx.media3.common.Tracks
import androidx.media3.exoplayer.audio.AudioOffloadSupport
import androidx.media3.exoplayer.audio.DefaultAudioOffloadSupportProvider
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import com.aritxonly.bdfun.core.domain.resolveBackgroundAudioOffload
import com.aritxonly.bdfun.core.domain.resolveSpatialAudioPreferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.Executor

/**
 * 系统空间音频（`android.media.Spatializer`）能力快照。
 */
data class SpatializerCapabilityState(
    val isAvailable: Boolean = false,
    val isEnabled: Boolean = false,
    val isHeadTrackerAvailable: Boolean = false,
    val immersiveAudioLevel: Int = 0,
    val spatializedChannelMasks: List<Int> = emptyList(),
)

internal data class AudioSpatialSignal(
    val channelCount: Int = 0,
    val explicitSpatialTrack: Boolean = false,
)

internal interface SpatializerBridge {
    fun readState(): SpatializerCapabilityState
    fun register(onChanged: (SpatializerCapabilityState) -> Unit)
    fun unregister()
}

/**
 * 封装系统 `Spatializer` 状态查询与动态监听，SDK < 32 与异常环境自动安全降级。
 */
internal class HyperAudioSpatializerMonitor(
    context: Context,
    private val bridge: SpatializerBridge = createSpatializerBridge(context.applicationContext),
    private val onStateChanged: ((SpatializerCapabilityState) -> Unit)? = null,
) {
    private val mutableState = MutableStateFlow(bridge.readState())
    val state: StateFlow<SpatializerCapabilityState> = mutableState.asStateFlow()
    val currentState: SpatializerCapabilityState get() = mutableState.value

    val isAvailable: Boolean get() = currentState.isAvailable
    val isEnabled: Boolean get() = currentState.isEnabled
    val isHeadTrackerAvailable: Boolean get() = currentState.isHeadTrackerAvailable
    val immersiveAudioLevel: Int get() = currentState.immersiveAudioLevel
    val spatializedChannelMasks: List<Int> get() = currentState.spatializedChannelMasks

    init {
        bridge.register { next ->
            if (next != mutableState.value) {
                mutableState.value = next
                onStateChanged?.invoke(next)
            }
        }
    }

    fun refresh(): SpatializerCapabilityState {
        val next = bridge.readState()
        if (next != mutableState.value) {
            mutableState.value = next
            onStateChanged?.invoke(next)
        }
        return next
    }

    fun release() {
        bridge.unregister()
    }

    internal fun overrideStateForTest(state: SpatializerCapabilityState?) {
        val next = state ?: bridge.readState()
        if (next != mutableState.value) {
            mutableState.value = next
            onStateChanged?.invoke(next)
        }
    }
}

internal fun createSpatializerBridge(
    context: Context,
    sdkInt: Int = Build.VERSION.SDK_INT,
): SpatializerBridge = if (sdkInt >= Build.VERSION_CODES.S_V2) {
    Api32SpatializerBridge(context.applicationContext, sdkInt)
} else {
    UnsupportedSpatializerBridge
}

private object UnsupportedSpatializerBridge : SpatializerBridge {
    override fun readState(): SpatializerCapabilityState = SpatializerCapabilityState()
    override fun register(onChanged: (SpatializerCapabilityState) -> Unit) = Unit
    override fun unregister() = Unit
}

@RequiresApi(32)
private class Api32SpatializerBridge(
    private val appContext: Context,
    private val sdkInt: Int,
) : SpatializerBridge {
    private val handler = Handler(Looper.getMainLooper())
    private val executor = Executor { task ->
        if (Looper.myLooper() == handler.looper) task.run() else handler.post(task)
    }
    private var spatializer: Spatializer? = null
    private var stateListener: Spatializer.OnSpatializerStateChangedListener? = null
    private var headTrackerListener: Spatializer.OnHeadTrackerAvailableListener? = null

    private fun obtainSpatializer(): Spatializer? {
        spatializer?.let { return it }
        val audioManager = runCatching {
            appContext.getSystemService(AudioManager::class.java)
        }.getOrNull() ?: return null
        return runCatching { audioManager.spatializer }.getOrNull()?.also { spatializer = it }
    }

    override fun readState(): SpatializerCapabilityState = readApi32State(obtainSpatializer(), sdkInt)

    override fun register(onChanged: (SpatializerCapabilityState) -> Unit) {
        val target = obtainSpatializer() ?: return
        if (stateListener == null) {
            val listener = object : Spatializer.OnSpatializerStateChangedListener {
                override fun onSpatializerAvailableChanged(spatializer: Spatializer, available: Boolean) {
                    onChanged(readApi32State(spatializer, sdkInt))
                }

                override fun onSpatializerEnabledChanged(spatializer: Spatializer, enabled: Boolean) {
                    onChanged(readApi32State(spatializer, sdkInt))
                }
            }
            val added = runCatching {
                target.addOnSpatializerStateChangedListener(executor, listener)
            }.isSuccess
            if (added) stateListener = listener
        }
        if (headTrackerListener == null) {
            val listener = Spatializer.OnHeadTrackerAvailableListener { s, _ ->
                onChanged(readApi32State(s, sdkInt))
            }
            val added = runCatching {
                target.addOnHeadTrackerAvailableListener(executor, listener)
            }.isSuccess
            if (added) headTrackerListener = listener
        }
    }

    override fun unregister() {
        val target = spatializer ?: return
        stateListener?.let { listener ->
            runCatching { target.removeOnSpatializerStateChangedListener(listener) }
        }
        headTrackerListener?.let { listener ->
            runCatching { target.removeOnHeadTrackerAvailableListener(listener) }
        }
        stateListener = null
        headTrackerListener = null
        handler.removeCallbacksAndMessages(null)
    }
}

@RequiresApi(32)
private fun readApi32State(spatializer: Spatializer?, sdkInt: Int): SpatializerCapabilityState {
    if (spatializer == null) return SpatializerCapabilityState()
    val available = runCatching { spatializer.isAvailable }.getOrDefault(false)
    val enabled = runCatching { spatializer.isEnabled }.getOrDefault(false)
    val headTracker = runCatching { spatializer.isHeadTrackerAvailable }.getOrDefault(false)
    val level = runCatching { spatializer.immersiveAudioLevel }
        .getOrDefault(Spatializer.SPATIALIZER_IMMERSIVE_LEVEL_NONE)
    val masks = when {
        sdkInt >= 36 -> Api36SpatializerChannelMasks.read(spatializer)
        available && enabled && level != Spatializer.SPATIALIZER_IMMERSIVE_LEVEL_NONE ->
            listOf(AudioFormat.CHANNEL_OUT_5POINT1)
        else -> emptyList()
    }
    return SpatializerCapabilityState(
        isAvailable = available,
        isEnabled = enabled,
        isHeadTrackerAvailable = headTracker,
        immersiveAudioLevel = level,
        spatializedChannelMasks = masks,
    )
}

@RequiresApi(36)
private object Api36SpatializerChannelMasks {
    fun read(spatializer: Spatializer): List<Int> =
        runCatching { spatializer.spatializedChannelMasks.toList() }.getOrDefault(emptyList())
}

/**
 * 将后台纯听 `AudioOffloadPreferences` 与空间音频轨道约束写入 [DefaultTrackSelector]。
 *
 * - 启用 offload 时使用 `AUDIO_OFFLOAD_MODE_ENABLED`，且显式关闭 `isGaplessSupportRequired` /
 *   `isSpeedChangeSupportRequired`，避免无意义的强制能力检查阻断单视频音频直通；
 * - 保持 `constrainAudioChannelCountToDeviceCapabilities = true`，让 Media3 联动系统 `Spatializer`
 *   协商多声道，并在空间音频偏好激活时开启 `allowAudioMixedChannelCountAdaptiveness`。
 */
internal fun applyHyperAudioTrackParameters(
    trackSelector: DefaultTrackSelector,
    offloadEnabled: Boolean,
    spatialPreferred: Boolean,
) {
    val targetMode = if (offloadEnabled) {
        TrackSelectionParameters.AudioOffloadPreferences.AUDIO_OFFLOAD_MODE_ENABLED
    } else {
        TrackSelectionParameters.AudioOffloadPreferences.AUDIO_OFFLOAD_MODE_DISABLED
    }
    val targetPrefs = TrackSelectionParameters.AudioOffloadPreferences.Builder()
        .setAudioOffloadMode(targetMode)
        .setIsGaplessSupportRequired(false)
        .setIsSpeedChangeSupportRequired(false)
        .build()
    val current = trackSelector.parameters
    if (current.audioOffloadPreferences == targetPrefs &&
        current.constrainAudioChannelCountToDeviceCapabilities &&
        current.allowAudioMixedChannelCountAdaptiveness == spatialPreferred
    ) {
        return
    }
    trackSelector.setParameters(
        trackSelector.buildUponParameters()
            .setAudioOffloadPreferences(targetPrefs)
            .setConstrainAudioChannelCountToDeviceCapabilities(true)
            .setAllowAudioMixedChannelCountAdaptiveness(spatialPreferred),
    )
}

internal fun syncHyperAudioPolicy(
    trackSelector: DefaultTrackSelector,
    spatialState: SpatializerCapabilityState,
    audioFormat: Format?,
    tracks: Tracks,
    audioOnlyBackground: Boolean,
    speed: Float,
    loudnessEq: Boolean,
): Boolean {
    val offloadEnabled = resolveBackgroundAudioOffload(audioOnlyBackground, speed, loudnessEq)
    val signal = resolveMedia3AudioSpatialSignal(audioFormat, tracks)
    val spatialPreferred = resolveSpatialAudioPreferred(
        available = spatialState.isAvailable,
        enabled = spatialState.isEnabled,
        channelCount = signal.channelCount,
        explicitSpatialTrack = signal.explicitSpatialTrack,
    )
    applyHyperAudioTrackParameters(trackSelector, offloadEnabled, spatialPreferred)
    return spatialPreferred
}

internal fun resolveMedia3AudioSpatialSignal(
    audioFormat: Format?,
    tracks: Tracks,
): AudioSpatialSignal {
    var channels = audioFormat?.channelCount?.takeIf { it > 0 } ?: 0
    var spatial = audioFormat?.let(::hasExplicitSpatialFeature) == true

    var foundSelected = false
    for (group in tracks.groups) {
        if (group.type != C.TRACK_TYPE_AUDIO || !group.isSelected) continue
        for (i in 0 until group.length) {
            if (!group.isTrackSelected(i)) continue
            foundSelected = true
            val format = group.getTrackFormat(i)
            if (format.channelCount > channels) channels = format.channelCount
            if (hasExplicitSpatialFeature(format)) spatial = true
        }
    }
    if (!foundSelected) {
        for (group in tracks.groups) {
            if (group.type != C.TRACK_TYPE_AUDIO) continue
            for (i in 0 until group.length) {
                val format = group.getTrackFormat(i)
                if (format.channelCount > channels) channels = format.channelCount
                if (hasExplicitSpatialFeature(format)) spatial = true
            }
        }
    }
    return AudioSpatialSignal(channelCount = channels, explicitSpatialTrack = spatial)
}

@Suppress("DEPRECATION")
private fun hasExplicitSpatialFeature(format: Format): Boolean {
    val mime = format.sampleMimeType
    if (mime == MimeTypes.AUDIO_E_AC3_JOC ||
        mime == MimeTypes.AUDIO_AC4 ||
        mime == MimeTypes.AUDIO_MPEGH_MHA1 ||
        mime == MimeTypes.AUDIO_MPEGH_MHM1 ||
        mime == MimeTypes.AUDIO_DTS_X ||
        mime == MimeTypes.AUDIO_DTS_UHD_P2 ||
        mime == MimeTypes.AUDIO_IAMF
    ) {
        return true
    }
    val codecs = format.codecs?.lowercase().orEmpty()
    return codecs.contains("ec+3") ||
        codecs.contains("ac-4") ||
        codecs.contains("mha1") ||
        codecs.contains("mhm1") ||
        codecs.contains("dtsx") ||
        codecs.contains("iamf")
}

internal fun probeSpatializerCapabilities(
    context: Context,
    sdkInt: Int = Build.VERSION.SDK_INT,
): SpatializerCapabilityState = createSpatializerBridge(context.applicationContext, sdkInt).readState()

internal fun probeAacAudioOffloadSupport(
    context: Context,
    sdkInt: Int = Build.VERSION.SDK_INT,
): AudioOffloadSupport {
    if (sdkInt < Build.VERSION_CODES.Q) return AudioOffloadSupport.DEFAULT_UNSUPPORTED
    return runCatching {
        val provider = DefaultAudioOffloadSupportProvider(context.applicationContext)
        val probeFormat = Format.Builder()
            .setSampleMimeType(MimeTypes.AUDIO_AAC)
            .setCodecs("mp4a.40.2")
            .setChannelCount(2)
            .setSampleRate(48_000)
            .build()
        val attrs = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
            .setSpatializationBehavior(C.SPATIALIZATION_BEHAVIOR_AUTO)
            .build()
        provider.getAudioOffloadSupport(probeFormat, attrs)
    }.getOrDefault(AudioOffloadSupport.DEFAULT_UNSUPPORTED)
}

/**
 * 输出当前设备音频能力摘要（供诊断卡读取），包含 `Spatializer` 状态与 `AudioOffload` 探测结果。
 */
fun currentAudioCapabilitySummary(context: Context): String {
    val spatial = probeSpatializerCapabilities(context)
    val offload = probeAacAudioOffloadSupport(context)
    val levelLabel = when (spatial.immersiveAudioLevel) {
        1 -> "MULTICHANNEL"
        -1 -> "OTHER"
        else -> "NONE"
    }
    val masksLabel = if (spatial.spatializedChannelMasks.isEmpty()) {
        "[]"
    } else {
        spatial.spatializedChannelMasks.joinToString(prefix = "[", postfix = "]") { "0x${it.toString(16)}" }
    }
    return "spatializer(avail=${spatial.isAvailable},enabled=${spatial.isEnabled}," +
        "headTracker=${spatial.isHeadTrackerAvailable},level=$levelLabel,masks=$masksLabel) " +
        "offload(aac=${offload.isFormatSupported},gapless=${offload.isGaplessSupported}," +
        "varRate=${offload.isSpeedChangeSupported})"
}

private val dolbyDecoderSupported: Boolean by lazy {
    runCatching {
        val list = android.media.MediaCodecList(android.media.MediaCodecList.REGULAR_CODECS)
        list.codecInfos.any { info ->
            !info.isEncoder && info.supportedTypes.any { type ->
                type.equals("audio/eac3-joc", ignoreCase = true) ||
                    type.equals("audio/eac3", ignoreCase = true) ||
                    type.equals("audio/ac3", ignoreCase = true)
            }
        }
    }.getOrDefault(false)
}

/** 探测设备硬件/系统解码器是否支持杜比 E-AC-3 / E-AC-3 JOC 音轨。 */
fun supportsDolbyAudioDecoder(): Boolean = dolbyDecoderSupported

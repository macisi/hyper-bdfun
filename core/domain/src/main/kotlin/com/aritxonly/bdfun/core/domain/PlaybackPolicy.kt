package com.aritxonly.bdfun.core.domain

import com.aritxonly.bdfun.core.model.video.AudioStream
import com.aritxonly.bdfun.core.model.video.PlayInfo
import com.aritxonly.bdfun.core.model.video.Quality

/** 画质面板中可选的音轨偏好。 */
enum class PlaybackAudioPreference { Auto, Dolby, HiRes, Standard }

fun playbackAudioPreferenceFromCode(code: Int): PlaybackAudioPreference = when (code) {
    1 -> PlaybackAudioPreference.Dolby
    2 -> PlaybackAudioPreference.HiRes
    3 -> PlaybackAudioPreference.Standard
    else -> PlaybackAudioPreference.Auto
}

/** 编码与音轨选择规则不依赖 JSON、设备或网络，保留旧播放器的兼容性顺序。 */
fun <T> choosePlaybackAudio(items: List<T>, id: (T) -> Int, bandwidth: (T) -> Long): T? {
    val standard = items.filter { id(it) in setOf(30216, 30232, 30280) }
    return standard.maxByOrNull(id) ?: items.minByOrNull(bandwidth)
}

/**
 * 在杜比全景声 / Hi-Res 无损 / 标准 AAC 音轨间择优：
 * - 设备具备杜比 E-AC-3 解码能力时优先选用 [dolby]；
 * - 否则若有无损 FLAC 则选用 [flac]；
 * - 均不可用时回退标准音轨 [standard]。
 */
fun choosePreferredAudioStream(
    standard: AudioStream?,
    dolby: AudioStream?,
    flac: AudioStream?,
    supportsDolbyDecoder: Boolean,
    preference: PlaybackAudioPreference = PlaybackAudioPreference.Auto,
): AudioStream? = when (preference) {
    PlaybackAudioPreference.Auto -> when {
        dolby != null && supportsDolbyDecoder -> dolby
        flac != null -> flac
        else -> standard
    }
    PlaybackAudioPreference.Dolby -> dolby?.takeIf { supportsDolbyDecoder } ?: standard
    PlaybackAudioPreference.HiRes -> flac ?: standard
    PlaybackAudioPreference.Standard -> standard
}

/** 当前视频至少有 2 条可用音轨时返回「自动 + 可用音轨列表」，否则返回空。 */
fun availableAudioPreferences(
    info: PlayInfo?,
    supportsDolbyDecoder: Boolean,
): List<PlaybackAudioPreference> {
    if (info == null) return emptyList()
    val concrete = buildList {
        if (info.dolbyAudio != null && supportsDolbyDecoder) add(PlaybackAudioPreference.Dolby)
        if (info.flacAudio != null) add(PlaybackAudioPreference.HiRes)
        if (!info.audioUrl.isNullOrBlank()) add(PlaybackAudioPreference.Standard)
    }
    return if (concrete.size >= 2) listOf(PlaybackAudioPreference.Auto) + concrete else emptyList()
}

fun <T> choosePlaybackVideo(items: List<T>, preference: String, codec: (T) -> String, bandwidth: (T) -> Long): T? {
    val wanted = if (preference == "auto") emptyList() else items.filter { playbackCodecMatches(codec(it), preference) }
    val avc = items.filter { codec(it).contains("avc", true) }
    val pool = wanted.ifEmpty { avc.ifEmpty { items } }
    return if (wanted.isNotEmpty()) wanted.maxByOrNull(bandwidth)
    else pool.sortedWith(compareBy<T> { playbackCodecPriority(codec(it)) }.thenByDescending(bandwidth)).firstOrNull()
}

fun playbackCodecPriority(codec: String): Int {
    val value = codec.lowercase()
    return when {
        value.contains("avc") || value.contains("h264") -> 0
        value.contains("hev") || value.contains("hvc") || value.contains("h265") -> 1
        value.contains("av01") || value.contains("av1") -> 2
        else -> 3
    }
}

fun playbackCodecMatches(codec: String, preference: String): Boolean {
    val value = codec.lowercase()
    return when (preference.lowercase()) {
        "avc" -> value.contains("avc")
        "hevc" -> value.contains("hev") || value.contains("hvc")
        "av1" -> value.contains("av01") || value.contains("av1")
        "dvh1" -> value.contains("dvh1") || value.contains("dvhe") || value.contains("dolby")
        else -> true
    }
}

/**
 * 杜比视界必须直通显示表面，不能走 GPU 合成的纹理表面：
 * DV 的颜色（Profile 5 的 IPT/PQ）要靠解码器的 RPU 元数据交给屏幕解，
 * 一旦经过 GPU 合成，元数据和 10bit 一起丢失，整帧会变成绿色/紫色。
 * B 站会在清晰度 id 126，或 codecs 的 dvh1/dvhe/dolby 上标出来。
 */
fun isDolbyVisionQuality(quality: Quality?): Boolean {
    if (quality == null) return false
    val codec = quality.codec.lowercase()
    return quality.id == 126 || codec.contains("dvh") || codec.contains("dolby")
}

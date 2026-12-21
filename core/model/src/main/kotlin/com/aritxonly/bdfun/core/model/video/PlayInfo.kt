package com.aritxonly.bdfun.core.model.video

data class AudioStream(
    val id: Int,
    val url: String,
    val rawUrl: String = url,
    val bandwidth: Long = 0,
    val codec: String = "",
    val initRange: String? = null,
    val indexRange: String? = null,
)

data class PlayInfoAudioSpec(
    val bandwidth: Long = 0,
    val codec: String = "",
    val initRange: String? = null,
    val indexRange: String? = null,
    /** 杜比全景声轨 (`dash.dolby.audio`, id=30250)。 */
    val dolbyAudio: AudioStream? = null,
    /** Hi-Res 无损音轨 (`dash.flac.audio`, id=30251)。 */
    val flacAudio: AudioStream? = null,
)

data class PlayInfo(
    val qualities: List<Quality>,
    val audioUrl: String?,
    val fallbackUrl: String?,
    val durationMs: Long,
    val acceptQuality: List<Int>,
    /** CDN 替换前的原始音轨/兜底地址。 */
    val rawAudioUrl: String? = null,
    val rawFallbackUrl: String? = null,
    /** 本视频声明支持的画质，可能没有为当前账号返回对应的视频流。 */
    val supportedQualities: Map<Int, String> = emptyMap(),
    /** 默认音轨及杜比/Hi-Res 扩展音轨描述。 */
    val audioSpec: PlayInfoAudioSpec = PlayInfoAudioSpec(),
) {
    val audioBandwidth: Long get() = audioSpec.bandwidth
    val audioCodec: String get() = audioSpec.codec
    val audioInitRange: String? get() = audioSpec.initRange
    val audioIndexRange: String? get() = audioSpec.indexRange
    val dolbyAudio: AudioStream? get() = audioSpec.dolbyAudio
    val flacAudio: AudioStream? get() = audioSpec.flacAudio
    val isDash: Boolean get() = qualities.isNotEmpty() && audioUrl != null
}

package com.aritxonly.bdfun.core.application

import com.aritxonly.bdfun.core.model.video.AudioStream
import com.aritxonly.bdfun.core.model.video.PlayInfo
import com.aritxonly.bdfun.core.model.video.Quality

/** 一档视频在 MPD 里的身份；切档时用它把 TrackGroup 里的 Format 对上。 */
data class PlaybackDashTrack(
    val id: Int,
    val width: Int,
    val height: Int,
    val bandwidth: Long,
    val resource: PlaybackDashTrackResource? = null,
)

/** 同一表示内索引的位置与媒体分片可能开始的最小字节位置，范围端点包含在内。 */
data class PlaybackDashTrackResource(
    val url: String,
    val indexStart: Long,
    val indexEndInclusive: Long,
    val firstPossibleMediaByte: Long,
) {
    override fun toString(): String = "PlaybackDashTrackResource(index=$indexStart-$indexEndInclusive)"
}

/**
 * 本地 MPD 播放源。
 *
 * 为什么要拼 MPD：B 站 DASH 的每一档画质是一个独立的 m4s 地址。用
 * `MergingMediaSource(视频, 音频)` 时换档必须重建 MediaSource，ExoPlayer 会释放并重建
 * 音频解码器，听感上就是一次 100~300ms 的断音。同一 MPD 里的视频轨可独立选择，
 * 自动切档还须在播放层验证各表示的分片边界及解码器兼容性。
 */
data class PlaybackDashSource(
    val manifest: String,
    val videoQualityId: Int,
    val videoTracks: List<PlaybackDashTrack>,
    val audioOnly: Boolean = false,
)

/**
 * 是否具备纯音频 MPD 构造条件：只需时⻓与音频初始化/索引分片范围完整，
 * 即使稿件仅有单档清晰度视频也可独立构建纯音频 DASH 流，实现真零视频字节消耗。
 */
fun dashAudioOnlyAvailable(playInfo: PlayInfo): Boolean {
    if (playInfo.durationMs <= 0L) return false
    if (playInfo.audioUrl.isNullOrBlank()) return false
    return !playInfo.audioInitRange.isNullOrBlank() && !playInfo.audioIndexRange.isNullOrBlank()
}

/**
 * 是否具备拼本地 MPD 的条件。
 *
 * 不满足时必须回退到原来的渐进流：缺 `segment_base` 的 fMP4 无法声明 sidx 范围，
 * ExoPlayer 会按整文件 progressive 解析，拼出来的 MPD 反而放不了。
 */
fun dashAdaptiveAvailable(playInfo: PlayInfo): Boolean {
    if (!dashAudioOnlyAvailable(playInfo)) return false
    if (playInfo.qualities.size < 2) return false
    return playInfo.qualities.all { quality ->
        quality.videoUrl.isNotBlank() &&
            quality.initRange?.isNotBlank() == true &&
            quality.indexRange?.isNotBlank() == true
    }
}

/**
 * 把 [playInfo] 拼成一个本地 MPD：
 * - [audioOnly] 为 `true` 时仅写入 Audio `AdaptationSet`（标准 AAC + 可选 Dolby/FLAC），彻底规避视频轨预缓冲；
 * - [audioOnly] 为 `false` 时写入全部画质档位并选定 [qualityId]。
 *
 * 返回 null 表示当前数据不适合自适应（调用方继续走渐进流），不抛异常。
 */
fun buildPlaybackDashSource(
    playInfo: PlayInfo,
    qualityId: Int,
    audioOnly: Boolean = false,
): PlaybackDashSource? {
    if (audioOnly) {
        if (!dashAudioOnlyAvailable(playInfo)) return null
        val audioUrl = playInfo.audioUrl ?: return null
        val manifest = buildDashManifest(playInfo, emptyList(), audioUrl)
        return PlaybackDashSource(
            manifest = manifest,
            videoQualityId = 0,
            videoTracks = emptyList(),
            audioOnly = true,
        )
    }
    if (!dashAdaptiveAvailable(playInfo)) return null
    // 没有宽高的档位无法参与自适应选择（MPD 允许省略，但 ExoPlayer 的 TrackGroup 会缺维度，
    // 切档时对不上号），直接整体放弃，避免出现“某些档位切不过去”。
    val videos = playInfo.qualities.filter { it.width > 0 && it.height > 0 }
    if (videos.size < 2) return null
    if (videos.none { it.id == qualityId }) return null
    return buildVideoDashSource(playInfo, videos, qualityId)
}

/** 预加载清单只声明确定的起播画质，音轨与正式播放使用同一资源及字节范围。 */
fun buildPlaybackPreloadDashSource(
    playInfo: PlayInfo,
    quality: Quality?,
    audioOnly: Boolean,
): PlaybackDashSource? {
    if (audioOnly) return buildPlaybackDashSource(playInfo, qualityId = 0, audioOnly = true)
    if (!dashAudioOnlyAvailable(playInfo) || quality == null) return null
    if (quality.videoUrl.isBlank() || quality.width <= 0 || quality.height <= 0 ||
        quality.initRange.isNullOrBlank() || quality.indexRange.isNullOrBlank()
    ) return null
    return buildVideoDashSource(playInfo, listOf(quality), quality.id)
}

private fun buildVideoDashSource(
    playInfo: PlayInfo,
    videos: List<Quality>,
    qualityId: Int,
): PlaybackDashSource? {
    val audioUrl = playInfo.audioUrl ?: return null
    return PlaybackDashSource(
        manifest = buildDashManifest(playInfo, videos, audioUrl),
        videoQualityId = qualityId,
        videoTracks = videos.map {
            PlaybackDashTrack(it.id, it.width, it.height, it.bandwidth, it.segmentBaseResource())
        },
    )
}

private fun Quality.segmentBaseResource(): PlaybackDashTrackResource? {
    val initialization = initRange?.toDashByteRange() ?: return null
    val index = indexRange?.toDashByteRange() ?: return null
    if (initialization.first <= index.last && index.first <= initialization.last) return null
    return PlaybackDashTrackResource(videoUrl, index.first, index.last, maxOf(initialization.last, index.last) + 1)
}

private fun String.toDashByteRange(): LongRange? {
    val separator = indexOf('-')
    if (separator <= 0) return null
    val start = substring(0, separator).toLongOrNull() ?: return null
    val end = substring(separator + 1).toLongOrNull() ?: return null
    if (start < 0 || end < start || end == Long.MAX_VALUE) return null
    return start..end
}

private fun buildDashManifest(
    playInfo: PlayInfo,
    videos: List<Quality>,
    audioUrl: String,
): String = buildString {
    append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n")
    append("<MPD xmlns=\"urn:mpeg:dash:schema:mpd:2011\" type=\"static\"")
    append(" profiles=\"urn:mpeg:dash:profile:isoff-on-demand:2011\"")
    append(" mediaPresentationDuration=\"${playInfo.durationMs.toIsoDuration()}\"")
    append(" minBufferTime=\"PT1.500S\">\n")
    append("  <Period>\n")
    if (videos.isNotEmpty()) {
        append("    <AdaptationSet contentType=\"video\" mimeType=\"video/mp4\">\n")
        videos.forEach { quality -> appendVideoRepresentation(quality) }
        append("    </AdaptationSet>\n")
    }
    append("    <AdaptationSet contentType=\"audio\" mimeType=\"audio/mp4\">\n")
    append("      <Representation id=\"audio\"")
    append(" bandwidth=\"${playInfo.audioBandwidth.coerceAtLeast(1)}\"")
    if (playInfo.audioCodec.isNotBlank()) {
        append(" codecs=\"${playInfo.audioCodec.xmlEscape()}\"")
    }
    append(">\n")
    append("        <BaseURL>${audioUrl.xmlEscape()}</BaseURL>\n")
    append("        <SegmentBase indexRange=\"${playInfo.audioIndexRange.orEmpty().xmlEscape()}\">\n")
    append("          <Initialization range=\"${playInfo.audioInitRange.orEmpty().xmlEscape()}\"/>\n")
    append("        </SegmentBase>\n")
    append("      </Representation>\n")
    append("    </AdaptationSet>\n")
    playInfo.dolbyAudio?.let { appendExtraAudioAdaptationSet("dolby-${it.id}", it, defaultCodec = "ec-3") }
    playInfo.flacAudio?.let { appendExtraAudioAdaptationSet("flac-${it.id}", it, defaultCodec = "fLaC") }
    append("  </Period>\n")
    append("</MPD>\n")
}

private fun StringBuilder.appendVideoRepresentation(quality: Quality) {
    append("      <Representation id=\"${quality.id}\"")
    append(" bandwidth=\"${quality.bandwidth.coerceAtLeast(1)}\"")
    if (quality.codec.isNotBlank()) append(" codecs=\"${quality.codec.xmlEscape()}\"")
    append(" width=\"${quality.width}\" height=\"${quality.height}\"")
    // frameRate 只接受整数或 num/den；B 站偶尔给 "23.986" 这种小数，写进 MPD 会让解析失败。
    quality.frameRate.toDashFrameRate()?.let { append(" frameRate=\"$it\"") }
    append(">\n")
    append("        <BaseURL>${quality.videoUrl.xmlEscape()}</BaseURL>\n")
    append("        <SegmentBase indexRange=\"${quality.indexRange.orEmpty().xmlEscape()}\">\n")
    append("          <Initialization range=\"${quality.initRange.orEmpty().xmlEscape()}\"/>\n")
    append("        </SegmentBase>\n")
    append("      </Representation>\n")
}

private fun StringBuilder.appendExtraAudioAdaptationSet(repId: String, stream: AudioStream, defaultCodec: String) {
    val init = stream.initRange?.takeIf { it.isNotBlank() } ?: return
    val index = stream.indexRange?.takeIf { it.isNotBlank() } ?: return
    if (stream.url.isBlank()) return
    val codec = stream.codec.ifBlank { defaultCodec }
    append("    <AdaptationSet contentType=\"audio\" mimeType=\"audio/mp4\">\n")
    append("      <Representation id=\"${repId.xmlEscape()}\"")
    append(" bandwidth=\"${stream.bandwidth.coerceAtLeast(1)}\"")
    append(" codecs=\"${codec.xmlEscape()}\">\n")
    if (codec.startsWith("ec-3", ignoreCase = true)) {
        append("        <SupplementalProperty schemeIdUri=\"tag:dolby.com,2018:dash:EC3_ExtensionType:2018\" value=\"JOC\"/>\n")
    }
    append("        <BaseURL>${stream.url.xmlEscape()}</BaseURL>\n")
    append("        <SegmentBase indexRange=\"${index.xmlEscape()}\">\n")
    append("          <Initialization range=\"${init.xmlEscape()}\"/>\n")
    append("        </SegmentBase>\n")
    append("      </Representation>\n")
    append("    </AdaptationSet>\n")
}

internal fun String.toDashFrameRate(): String? {
    val value = trim()
    if (value.isEmpty()) return null
    val parts = value.split('/')
    if (parts.size == 2 && parts.all { it.toIntOrNull() != null && it.toInt() > 0 }) return value
    val single = value.toIntOrNull()
    if (single != null) return single.takeIf { it > 0 }?.toString()
    // B 站 DASH 常返回 "23.986" / "29.970" / "59.940" 等小数字符串；
    // DASH XML 规范要求整数或 num/den 有理数，转为千分比分数既符合规范又能让 Media3 读出真实帧率。
    val decimal = value.toDoubleOrNull()?.takeIf { it.isFinite() && it > 0.0 } ?: return null
    val scaled = kotlin.math.round(decimal * 1000.0).toLong()
    return if (scaled > 0L) "$scaled/1000" else null
}

internal fun Long.toIsoDuration(): String {
    val safe = coerceAtLeast(0L)
    val seconds = safe / 1000
    val millis = safe % 1000
    return "PT$seconds.${millis.toString().padStart(3, '0')}S"
}

internal fun String.xmlEscape(): String = this
    .replace("&", "&amp;")
    .replace("\"", "&quot;")
    .replace("<", "&lt;")
    .replace(">", "&gt;")

package com.aritxonly.bdfun.core.application

enum class PlaybackAudioBadge {
    Standard,
    DolbyAtmos,
    HiResFlac,
}

data class PlaybackAudioTrackInfo(
    val badge: PlaybackAudioBadge = PlaybackAudioBadge.Standard,
    val codec: String = "",
    val sampleRateHz: Int = 0,
    val channelCount: Int = 0,
    val bitrateBps: Int = 0,
    val spatialActive: Boolean = false,
) {
    val shortBadgeText: String?
        get() = when (badge) {
            PlaybackAudioBadge.DolbyAtmos -> "Dolby Atmos"
            PlaybackAudioBadge.HiResFlac -> "Hi-Res"
            PlaybackAudioBadge.Standard -> null
        }

    fun summaryText(): String {
        val parts = mutableListOf<String>()
        when (badge) {
            PlaybackAudioBadge.DolbyAtmos -> parts += "杜比全景声"
            PlaybackAudioBadge.HiResFlac -> parts += "Hi-Res 无损"
            PlaybackAudioBadge.Standard -> Unit
        }
        val cleanCodec = codec.trim()
        if (cleanCodec.isNotEmpty()) parts += cleanCodec
        if (sampleRateHz > 0) parts += formatSampleRate(sampleRateHz)
        formatChannels(channelCount)?.let { parts += it }
        if (bitrateBps > 0) parts += "${bitrateBps / 1000}kbps"
        if (spatialActive) parts += "空间音频"
        return parts.joinToString(" · ")
    }
}

private fun formatSampleRate(hz: Int): String = if (hz % 1000 == 0) {
    "${hz / 1000}kHz"
} else {
    val tenthK = ((hz / 100.0) + 0.5).toInt()
    "${tenthK / 10}.${tenthK % 10}kHz"
}

private fun formatChannels(count: Int): String? = when {
    count <= 0 -> null
    count == 1 -> "1.0"
    count == 2 -> "2.0"
    count == 6 -> "5.1"
    count == 8 -> "7.1"
    else -> "${count}ch"
}

package com.aritxonly.bdfun.core.domain

interface PlaybackProgressRepository {
    fun resumeFor(bvid: String): Long
    fun resumeFor(bvid: String, cid: Long): Long = resumeFor(playbackProgressKey(bvid, cid))
    fun save(bvid: String, cid: Long, positionMs: Long, durationMs: Long) =
        save(playbackProgressKey(bvid, cid), positionMs, durationMs)
    fun save(bvid: String, positionMs: Long, durationMs: Long)
    fun clear(bvid: String)
}

enum class ProgressSaveDecision { Skip, Clear, Write }

/**
 * 续播时视为「已看到结尾」的剩余时长阈值：时长的 5%，下限 5 秒、上限 30 秒。
 * 剩余不足阈值时从头播放，避免点进视频只剩几秒，开了自动连播还会立刻跳到下一个。
 */
fun resumeRestartThresholdMs(durationMs: Long): Long =
    (durationMs / 20).coerceAtLeast(5_000L).coerceAtMost(30_000L)

/** 续播位置归一化：未知时长原样保留；剩余不足阈值或超出时长时返回 0（从头播放）。 */
fun normalizeResumePositionMs(positionMs: Long, durationMs: Long): Long {
    if (positionMs <= 0L) return 0L
    if (durationMs <= 0L) return positionMs
    if (positionMs >= durationMs) return 0L
    return if (durationMs - positionMs <= resumeRestartThresholdMs(durationMs)) 0L else positionMs
}

/** 兼容旧 CSV 记录，保留 500→400 的淘汰边界；结尾保护区见 [resumeRestartThresholdMs]。 */
fun resumePlaybackProgress(raw: String?): Long {
    val parts = raw?.split(",") ?: return 0L
    val position = parts.getOrNull(0)?.toLongOrNull() ?: return 0L
    val duration = parts.getOrNull(1)?.toLongOrNull() ?: 0L
    return if (playbackProgressDecision(position, duration) == ProgressSaveDecision.Write) position else 0L
}
fun playbackProgressDecision(positionMs: Long, durationMs: Long): ProgressSaveDecision = when {
    positionMs < 3000L -> ProgressSaveDecision.Skip
    durationMs > 0 && durationMs - positionMs <= resumeRestartThresholdMs(durationMs) -> ProgressSaveDecision.Clear
    else -> ProgressSaveDecision.Write
}
fun playbackProgressEvictions(entries: Map<String, String?>): List<String> {
    if (entries.size <= 500) return emptyList()
    return entries.entries.sortedBy { it.value?.split(",")?.getOrNull(2)?.toLongOrNull() ?: 0L }
        .take((entries.size - 400).coerceAtLeast(0)).map { it.key }
}

/** 未知 cid 保留旧键；已知分 P 独立存储，避免串用其他分 P 的位置。 */
fun playbackProgressKey(bvid: String, cid: Long): String =
    if (cid > 0 && bvid.isNotBlank()) "${bvid}_$cid" else bvid

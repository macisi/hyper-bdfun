package com.aritxonly.bdfun.core.domain

data class AdaptiveVideoTrack(val id: Int, val width: Int, val height: Int, val bitrateBps: Long)
data class AdaptiveVideoViewport(val width: Int, val height: Int)
data class AdaptiveVideoNetwork(val cellular: Boolean, val metered: Boolean)

data class AdaptiveVideoQualityInput(
    val tracks: List<AdaptiveVideoTrack>,
    val currentId: Int,
    val viewport: AdaptiveVideoViewport?,
    val network: AdaptiveVideoNetwork,
    val recentMediaRatesBps: List<Long>,
    val audioBitrateBps: Long?,
    val speed: Float,
    val reserveMs: Long,
    val rebufferCount: Long,
    val nowMs: Long,
)

/** 输入轨道已经过 DASH 时间轴和解码器自适应能力验证。 */
class AdaptiveVideoQualityPolicy(startedAtMs: Long) {
    private var lastUpgradeMs = startedAtMs
    private var handledRebufferCount = 0L

    fun select(input: AdaptiveVideoQualityInput): Int {
        val offered = input.tracks.sortedBy(AdaptiveVideoTrack::id)
        val lowest = offered.firstOrNull() ?: return input.currentId
        val eligible = offered.filter { fitsDeviceAndNetwork(it, input) }.ifEmpty { listOf(lowest) }
        val current = eligible.firstOrNull { it.id == input.currentId }
        if (current == null) return eligible.lastOrNull { it.id < input.currentId }?.id ?: eligible.first().id

        val previous = eligible.lastOrNull { it.id < current.id }
        val urgent = input.rebufferCount > handledRebufferCount
        handledRebufferCount = input.rebufferCount
        if (urgent) return previous?.id ?: current.id

        val videoBudget = input.recentMediaRatesBps.lastOrNull()?.let { availableVideoRate(it, input) }
            ?: return current.id
        if (input.reserveMs < 4_000 && videoBudget < current.bitrateBps && previous != null) {
            return eligible.lastOrNull { it.id < current.id && it.bitrateBps <= videoBudget }?.id ?: lowest.id
        }

        val next = eligible.firstOrNull { it.id > current.id } ?: return current.id
        if (input.viewport == null || input.reserveMs < 10_000 || input.nowMs - lastUpgradeMs < 15_000) return current.id
        val recentPair = input.recentMediaRatesBps.takeLast(2)
        if (recentPair.size < 2 || recentPair.any { availableVideoRate(it, input) < next.bitrateBps }) return current.id
        lastUpgradeMs = input.nowMs
        return next.id
    }

    private fun fitsDeviceAndNetwork(track: AdaptiveVideoTrack, input: AdaptiveVideoQualityInput): Boolean {
        if (input.network.cellular && track.id > 116) return false
        val viewport = input.viewport ?: return true
        return track.width.toLong() * 10 <= viewport.width.toLong() * 11 &&
            track.height.toLong() * 10 <= viewport.height.toLong() * 11
    }

    private fun availableVideoRate(throughputBps: Long, input: AdaptiveVideoQualityInput): Long {
        val audioRate = input.audioBitrateBps ?: return 0
        val fraction = if (input.network.metered) 0.55 else 0.70
        val speed = input.speed.takeIf { it.isFinite() && it > 0f } ?: 1f
        return ((throughputBps * fraction / speed).toLong() - audioRate).coerceAtLeast(0)
    }
}

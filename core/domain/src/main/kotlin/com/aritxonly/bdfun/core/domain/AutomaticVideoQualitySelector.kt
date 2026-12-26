package com.aritxonly.bdfun.core.domain

import com.aritxonly.bdfun.core.model.video.Quality

/** 平台读取失败或没有活动网络时返回0，单位沿用 Android 的 Kbps。 */
fun interface NetworkBandwidthSource { fun downstreamKbps(): Int }

/** 当前是不是蜂窝网络：移动数据下自动档要封顶，避免默认落到 4K/8K。 */
fun interface CellularNetworkSource { fun isCellular(): Boolean }

/** 移动网络自动选档的天花板：1080P60，不允许自动选到 4K 及以上。 */
const val CELLULAR_QUALITY_CAP = 116

/** 会话级自动画质锁定状态：避免 Compose 重组或瞬时带宽抖动反复切档。 */
data class SessionAutoQualityLock(
    val mediaKey: String = "",
    val qualityId: Int? = null,
    val lastUpdatedMs: Long = 0L,
)

/**
 * 会话级自动画质决策：
 * - 换视频（`mediaKey` 变化）或首次拿到列表时锁定一次初始档位；
 * - 用户处于纯听模式（`audioOnly == true`）或已进入兜底恢复（`fallbackActive == true`）时冻结档位，
 *   绝不因带宽估算波动打断播放或重置兜底状态；
 * - 常规视频播放中也要求冷却期（默认 15s）后才允许自动切档。
 */
fun resolveSessionAutoQuality(
    selector: AutomaticVideoQualitySelector,
    mediaKey: String,
    qualities: List<Quality>,
    audioOnly: Boolean,
    fallbackActive: Boolean,
    current: SessionAutoQualityLock,
    nowMs: Long,
    minSwitchIntervalMs: Long = 15_000L,
): Pair<Quality?, SessionAutoQualityLock> {
    if (qualities.isEmpty()) return null to current
    val locked = if (current.mediaKey == mediaKey) {
        current.qualityId?.let { id -> qualities.firstOrNull { it.id == id } }
    } else {
        null
    }
    if (locked != null) {
        if (audioOnly || fallbackActive) return locked to current
        if (nowMs - current.lastUpdatedMs < minSwitchIntervalMs) return locked to current
    }
    val selected = selector.select(qualities) ?: return null to current
    if (locked != null && selected.id == locked.id) return locked to current
    return selected to SessionAutoQualityLock(mediaKey = mediaKey, qualityId = selected.id, lastUpdatedMs = nowMs)
}

/** 自动选档沿用常规 SDR 阶梯；没有阶梯值时候仍按旧规则选最小 id。 */
class AutomaticVideoQualitySelector(
    private val bandwidth: NetworkBandwidthSource,
    private val cellular: CellularNetworkSource = CellularNetworkSource { false },
) {
    fun select(qualities: List<Quality>): Quality? {
        if (qualities.isEmpty()) return null
        val mbps = bandwidth.downstreamKbps() / 1024.0
        val requested = when {
            mbps >= 40.0 -> 127
            mbps >= 24.0 -> 120
            mbps >= 10.0 -> 112
            mbps >= 6.0 -> 80
            mbps >= 3.0 -> 64
            mbps >= 1.5 -> 32
            mbps > 0.0 -> 16
            else -> 64
        }
        // 蜂窝网络只在自动档封顶；用户手动选 4K 不受影响。
        val target = if (cellular.isCellular()) minOf(requested, CELLULAR_QUALITY_CAP) else requested
        return ladder.firstOrNull { id -> id <= target && qualities.any { it.id == id } }
            ?.let { id -> qualities.first { it.id == id } }
            ?: qualities.minByOrNull { it.id }
    }
    private val ladder = listOf(127, 120, 116, 112, 80, 74, 64, 32, 16)
}

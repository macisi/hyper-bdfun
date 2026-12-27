package com.aritxonly.bdfun.core.domain

import com.aritxonly.bdfun.core.model.video.Quality

/** 平台读取失败或没有活动网络时返回 0，单位为 Kbps。 */
fun interface NetworkBandwidthSource { fun downstreamKbps(): Int }

/** 当前是否使用蜂窝网络。 */
fun interface CellularNetworkSource { fun isCellular(): Boolean }

data class SessionAutoQualityLock(
    val mediaKey: String = "",
    val qualityId: Int? = null,
)

/** 每个分 P 的自动档在首次拿到播放信息时确定，保持至切集或用户主动换档。 */
fun resolveSessionAutoQuality(
    selector: AutomaticVideoQualitySelector,
    mediaKey: String,
    qualities: List<Quality>,
    current: SessionAutoQualityLock,
): Pair<Quality?, SessionAutoQualityLock> {
    if (qualities.isEmpty()) return null to current
    if (current.mediaKey == mediaKey) {
        qualities.firstOrNull { it.id == current.qualityId }?.let { return it to current }
    }
    val selected = selector.select(qualities) ?: return null to current
    return selected to SessionAutoQualityLock(mediaKey, selected.id)
}

/** 系统链路速率只用于降低起播档。没有前台媒体吞吐样本时，最高从 720P 起播。 */
class AutomaticVideoQualitySelector(private val bandwidth: NetworkBandwidthSource) {
    fun select(qualities: List<Quality>): Quality? {
        if (qualities.isEmpty()) return null
        val linkKbps = bandwidth.downstreamKbps()
        val target = when (linkKbps) {
            in 1..1_535 -> 16
            in 1_536..3_071 -> 32
            else -> 64
        }
        // 自动起播优先选普通 SDR 梯度；只有更高档位时选现有最低档。
        return startupLadder.firstNotNullOfOrNull { id ->
            qualities.firstOrNull { it.id == id && id <= target }
        } ?: qualities.minByOrNull { it.id }
    }

    private val startupLadder = listOf(64, 32, 16)
}

/** 缺少手动指定的档位时，优先播放现有的下一低档，保留用户选择供下一分 P 使用。 */
fun selectManualVideoQuality(qualities: List<Quality>, requestedId: Int): Quality? =
    qualities.filter { it.id <= requestedId }.maxByOrNull { it.id } ?: qualities.minByOrNull { it.id }

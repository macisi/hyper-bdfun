package com.aritxonly.bdfun.ui

import com.aritxonly.bdfun.feature.video.presentation.VideoPlaybackPlatform

/**
 * 竖屏短视频流固定上限的播放器池（默认最多 3 个：`prev` / `current` / `next`）。
 *
 * - 同一 `ownerKey` 重复获取时复用既有实例；
 * - 未达上限时按需创建；
 * - 达到上限时优先回收已空闲（`idle`）或最久未使用的非活跃实例（`pause()` 后换绑归属），绝不驱逐当前活跃页；
 * - 退出竖屏会话时由 [releaseAll] 统一销毁全部底层播放器与解码器。
 */
class PortraitPlayerPool(
    private val maxSize: Int = MAX_POOL_SIZE,
    private val create: () -> VideoPlaybackPlatform,
) {
    init {
        require(maxSize >= 1) { "Pool maxSize must be >= 1" }
    }

    private class Slot(
        var ownerKey: String?,
        val player: VideoPlaybackPlatform,
        var lastUsedSeq: Long,
        var pinned: Boolean,
        var onEvict: (() -> Unit)? = null,
    )

    private val slots = mutableListOf<Slot>()
    private var sequence = 0L
    private var released = false

    val size: Int get() = slots.size

    fun acquire(ownerKey: String, onEvict: (() -> Unit)? = null): VideoPlaybackPlatform {
        check(!released) { "PortraitPlayerPool already released" }
        val now = ++sequence
        slots.firstOrNull { it.ownerKey == ownerKey }?.let { existing ->
            existing.lastUsedSeq = now
            existing.onEvict = onEvict
            return existing.player
        }
        slots.firstOrNull { it.ownerKey == null }?.let { idle ->
            idle.ownerKey = ownerKey
            idle.lastUsedSeq = now
            idle.pinned = false
            idle.onEvict = onEvict
            return idle.player
        }
        if (slots.size < maxSize) {
            val player = create()
            slots += Slot(ownerKey, player, now, pinned = false, onEvict = onEvict)
            return player
        }
        val victim = slots.filter { !it.pinned }.minByOrNull { it.lastUsedSeq }
            ?: slots.minByOrNull { it.lastUsedSeq }
            ?: error("Pool maxSize must be >= 1")
        val evicted = victim.onEvict
        victim.onEvict = null
        victim.player.pause()
        evicted?.invoke()
        victim.ownerKey = ownerKey
        victim.lastUsedSeq = now
        victim.pinned = false
        victim.onEvict = onEvict
        return victim.player
    }

    fun markActive(ownerKey: String?) {
        val now = ++sequence
        for (slot in slots) {
            val match = ownerKey != null && slot.ownerKey == ownerKey
            slot.pinned = match
            if (match) slot.lastUsedSeq = now
        }
    }

    fun releaseOwner(ownerKey: String) {
        val slot = slots.firstOrNull { it.ownerKey == ownerKey } ?: return
        slot.player.pause()
        slot.ownerKey = null
        slot.pinned = false
        slot.onEvict = null
    }

    /** 交棒后台播放时把播放器移出池管辖：既不暂停也不销毁，避免后续回收或退出池时误杀后台播放。 */
    fun detachPlayer(player: VideoPlaybackPlatform): Boolean {
        val index = slots.indexOfFirst { it.player === player }
        if (index < 0) return false
        slots[index].onEvict = null
        slots.removeAt(index)
        return true
    }

    fun releaseAll() {
        if (released) return
        released = true
        val toRelease = slots.toList()
        slots.clear()
        toRelease.forEach {
            it.onEvict = null
            it.player.release()
        }
    }

    companion object {
        const val MAX_POOL_SIZE = 3
    }
}

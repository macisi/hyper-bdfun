package com.aritxonly.bdfun.feature.video.application

import java.util.concurrent.atomic.AtomicLong

/**
 * 播完自动续播的一次性起播许可，绑定目标分 P。
 *
 * 自动续播切页前 [request]，目标分 P 的播放源准备好后 [consume] 并起播一次；
 * 取源失败或用户主动选集时 [cancel]，避免失败请求残留、被下一次手动播放误消费。
 */
class PlaybackContinuationStateHolder {
    private val targetCid = AtomicLong(0L)

    fun request(cid: Long) {
        if (cid > 0L) targetCid.set(cid)
    }

    fun peek(cid: Long): Boolean = cid > 0L && targetCid.get() == cid

    /** 目标分 P 的播放源已准备好：原子取出许可并清除，只有第一次返回 true。 */
    fun consume(cid: Long): Boolean = cid > 0L && targetCid.compareAndSet(cid, 0L)

    /** 取消待消费许可；传 [cid] 时仅取消该分 P，避免误清另一次切页的许可。 */
    fun cancel(cid: Long? = null) {
        if (cid == null) targetCid.set(0L) else if (cid > 0L) targetCid.compareAndSet(cid, 0L)
    }
}

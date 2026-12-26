package com.aritxonly.bdfun.ui

import com.aritxonly.bdfun.core.domain.ListenTrackKey
import com.aritxonly.bdfun.core.model.video.VideoItem

data class AutoNextTarget(
    val item: VideoItem,
    val trackKey: ListenTrackKey = ListenTrackKey(item.bvid, item.cid),
    val targetIndex: Int = -1,
)

/** 页面瞬时投影与暂停注册端口；实现继续使用原页面StateFlow与暂停注册表。 */
interface PlayerPageHost {
    val aid: Long
    val cid: Long
    var danmakuProgressMs: Long
    fun requestAutoNext()
    fun requestAutoNextTarget(target: AutoNextTarget) {
        requestAutoNext()
    }
    fun consumeAutoNextTarget(): AutoNextTarget? = null
    var controlsVisible: Boolean
    var orientationLocked: Boolean
    var portraitVideo: Boolean
        get() = false
        set(_) {}
    var audioOnly: Boolean
        get() = false
        set(_) {}
    /** 当前播放器的 seek 端口：评论区时间点等页面级入口通过它跳进度。 */
    var seekAction: ((positionMs: Long) -> Unit)?
    fun registerPause(owner: Any?, hook: (Boolean) -> Unit)
    fun unregisterPause(hook: (Boolean) -> Unit)
    fun pauseOtherPages(owner: Any) {}
    /** 被后台/其他页面暂停时登记续播动作，回到本页由 Activity 显式调用。 */
    fun setPendingResume(action: (() -> Unit)?)
    fun resumeIfPending()
}

class PlayerDiagnostics(val log: (String, String) -> Unit, val toast: (String) -> Unit)

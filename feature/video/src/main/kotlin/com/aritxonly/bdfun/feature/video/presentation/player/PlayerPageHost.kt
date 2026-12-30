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
}

class PlayerDiagnostics(val log: (String, String) -> Unit, val toast: (String) -> Unit)

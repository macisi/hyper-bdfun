package com.aritxonly.bdfun.core.domain

interface LivePlayback {
    fun prepare(url: String)
    fun play()
    fun pause()
    fun release()

    /** 系统媒体键的播放/暂停回调；页面用它同步自己的 playing 状态。 */
    fun setPlaybackCommandListener(listener: ((Boolean) -> Unit)?) {}

    /** 开关视频轨解码/拉流；仅播声音或后台省流时设为 false。 */
    fun setVideoEnabled(enabled: Boolean) {}
}

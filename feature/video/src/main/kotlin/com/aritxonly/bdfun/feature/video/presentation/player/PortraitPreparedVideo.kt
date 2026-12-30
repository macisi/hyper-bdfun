package com.aritxonly.bdfun.ui

import com.aritxonly.bdfun.core.model.video.VideoItem
import com.aritxonly.bdfun.feature.video.application.VideoStateFactory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel

/** 只准备数据。播放器、进度和播放记录由占据屏幕过半的页面接管。 */
class PortraitPreparedVideo(val item: VideoItem, factory: VideoStateFactory) {
    private val preloadScope = CoroutineScope(SupervisorJob())

    /** 由 [VideoDetailSession] 统一持有并驱动预加载生命周期，进入正式详情页后直接过继。 */
    val session = factory.portraitSession(item, preloadScope)

    var preferredQuality = 0
        private set
    val cid: Long get() = session.preparedCid
    var loading: Job?
        get() = session.loading
        set(value) {
            session.loading = value
        }
    val playable get() = session.playable

    /** 预加载指定画质的详情、流地址与元数据。 */
    suspend fun prepare(quality: Int, codec: String, cdn: String, loggedIn: Boolean, onStream: () -> Unit) {
        preferredQuality = quality
        session.preloadPortrait(quality, codec, cdn, loggedIn, onStream)
    }

    /** 淘汰或销毁未被详情页接管的预加载项，释放会话投影与预加载协程。 */
    fun close() {
        loading?.cancel()
        loading = null
        session.close()
        preloadScope.cancel()
    }
}

package com.aritxonly.bdfun.ui

import com.aritxonly.bdfun.core.application.HandedOffPlaybackState
import com.aritxonly.bdfun.core.application.PlaybackController
import com.aritxonly.bdfun.core.application.ReclaimedPlayback

/** 设置在退出事件中读取；原生交接继续由app捕获当前页面Context装配。 */
class PlayerExitHooks(
    val resumePlayback: () -> Boolean,
    /** 退出视频页后是否继续播放（开始页/设置页共用的那一个开关）。 */
    val continueAfterVideoExit: () -> Boolean,
    val shouldHandOff: (PlaybackController) -> Boolean,
    val adopt: (PlaybackController) -> Unit,
    val cancelHandOff: (PlaybackController) -> Unit,
    val adoptWithState: (PlaybackController, HandedOffPlaybackState) -> Unit = { controller, _ -> adopt(controller) },
    val reclaim: (bvid: String) -> ReclaimedPlayback? = { null },
)

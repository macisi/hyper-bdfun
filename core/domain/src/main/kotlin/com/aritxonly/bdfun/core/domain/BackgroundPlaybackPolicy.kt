package com.aritxonly.bdfun.core.domain

/** 缓冲时 isPlaying=false，但用户仍希望续播，必须按播放意图保活。 */
fun shouldKeepPlaybackAlive(backgroundEnabled: Boolean, active: Boolean, playWhenReady: Boolean): Boolean =
    backgroundEnabled && active && playWhenReady

/** 返回上一条视频时，上一页要恢复播放，当前页必须让出声音。 */
fun shouldContinueOnVideoExit(enabled: Boolean, returningToVideo: Boolean): Boolean =
    enabled && !returningToVideo

/** 页面退出偏好只约束真正关闭页面，不能把失去可见性当作退出。 */
fun shouldPauseForVideoPageExit(stopOnExit: Boolean, finishing: Boolean, changingConfiguration: Boolean): Boolean =
    stopOnExit && finishing && !changingConfiguration

/** 唱片浮窗只由退出策略与当前活跃会话共同决定，不对直播等子场景绕过开关。 */
fun shouldShowBackgroundDisc(
    showDiscAfterVideo: Boolean,
    exitVideoControl: Int,
    playbackActive: Boolean,
): Boolean = showDiscAfterVideo && exitVideoControl == 1 && playbackActive

/** 直播/视频退出交接只认退出开关、非切页回退、非配置变更、非离线/已结束以及当前正在播放意图。 */
fun shouldHandOffOnPlayerPageDispose(
    finishing: Boolean,
    changingConfiguration: Boolean,
    continueAfterVideoExit: Boolean,
    handOffRequested: Boolean,
    playing: Boolean,
    unavailable: Boolean = false,
): Boolean = finishing && !changingConfiguration && continueAfterVideoExit && handOffRequested && playing && !unavailable

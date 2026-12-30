package com.aritxonly.bdfun.core.domain

/** 唱片浮窗只由退出策略与当前活跃会话共同决定，不对直播等子场景绕过开关。 */
fun shouldShowBackgroundDisc(
    showDiscAfterVideo: Boolean,
    exitVideoControl: Int,
    playbackActive: Boolean,
): Boolean = showDiscAfterVideo && exitVideoControl == 1 && playbackActive

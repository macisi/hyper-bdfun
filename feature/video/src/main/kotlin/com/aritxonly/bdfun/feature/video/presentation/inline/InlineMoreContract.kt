package com.aritxonly.bdfun.ui

data class HalfMoreState(
    val speed: Float,
    val autoPlayNext: Boolean,
    val loopMode: Int,
    val mirror: Boolean,
    val backgroundPlay: Boolean,
    val subtitlesOn: Boolean,
    val sleepAtMs: Long,
    val statsVisible: Boolean = false,
    val sleepTimerSummary: String = "不开启",
    val subtitleLabel: String = "",
    val hasSubtitles: Boolean = false,
)

data class HalfMoreQuickActions(
    val onDislike: () -> Unit,
    val onWatchLater: () -> Unit,
    val onPictureInPicture: () -> Unit,
    val onCast: () -> Unit,
    val onCache: () -> Unit,
)

data class HalfMoreSettingsActions(
    val onSpeed: (Float) -> Unit,
    val onAutoPlayNext: () -> Unit,
    val onLoopMode: (Int) -> Unit,
    val onMirror: () -> Unit,
    val onBackgroundPlay: () -> Unit,
    val onSubtitlesToggle: () -> Unit,
    /** 关闭「更多」并打开独立的弹幕设置 sheet。 */
    val onDanmakuSettings: () -> Unit,
    /** 关闭「更多」并打开 CDN 设置：只有这一刻才允许测速。 */
    val onCdnSettings: () -> Unit = {},
    val onSleepAt: (Long) -> Unit,
    val onStatsToggle: () -> Unit = {},
    val onOpenSleepTimer: () -> Unit = {},
)

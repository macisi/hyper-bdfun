package com.aritxonly.bdfun.ui

import androidx.compose.runtime.staticCompositionLocalOf
import com.aritxonly.bdfun.core.application.PlaybackWindowCoordinator

/** 当前播放窗口的统一朝向与系统栏协调器；测试或独立预览可为 null。 */
val LocalPlaybackWindowCoordinator = staticCompositionLocalOf<PlaybackWindowCoordinator?> { null }

package com.aritxonly.bdfun.playback

import com.aritxonly.bdfun.BuildConfig
import com.aritxonly.bdfun.core.domain.PlaybackSettings
import com.aritxonly.bdfun.infra.bili.BILI_UA
import com.aritxonly.bdfun.data.FreezeWatchdog
import com.aritxonly.bdfun.data.LogCollector
import com.aritxonly.bdfun.infra.playback.BackgroundPlaybackPlatformPorts
import com.aritxonly.bdfun.ui.BackgroundPlaybackService

internal fun backgroundPlaybackPorts(settings: () -> PlaybackSettings) = BackgroundPlaybackPlatformPorts(
    BackgroundPlaybackService::class.java, BackgroundPlaybackService.ACTION_START, settings, BILI_UA,
    BuildConfig.DEBUG, LogCollector::record, FreezeWatchdog::log,
)

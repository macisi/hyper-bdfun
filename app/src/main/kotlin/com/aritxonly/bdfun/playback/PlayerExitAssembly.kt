package com.aritxonly.bdfun.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext

@Composable
internal fun rememberPlayerExitHooks(): PlayerExitHooks {
    val context = LocalContext.current
    val page = LocalVideoPageState.current
    val settings = page.settings
    val background = page.dependencies.background
    return remember(context, page) {
        PlayerExitHooks(
            resumePlayback = { settings.resumePlayback },
            continueAfterVideoExit = { settings.continueAfterVideoExit },
            shouldHandOff = background::shouldHandOff,
            adopt = { playback ->
                (playback as? com.aritxonly.bdfun.feature.video.presentation.VideoPlaybackPlatform)
                    ?.setVideoEnabled(false)
                background.adopt(playback, context)
            },
            cancelHandOff = background::cancelHandOff,
            adoptWithState = { playback, state ->
                (playback as? com.aritxonly.bdfun.feature.video.presentation.VideoPlaybackPlatform)
                    ?.setVideoEnabled(false)
                background.adopt(playback, context, state)
            },
            reclaim = background::reclaim,
        )
    }
}

package com.aritxonly.bdfun.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.aritxonly.bdfun.core.application.WindowScene
import com.aritxonly.bdfun.core.domain.isCompactFreeformWindow
import com.aritxonly.bdfun.core.domain.resolveVideoWindowDisplayMode
import com.aritxonly.bdfun.feature.settings.presentation.SettingsBindings

@Composable
internal fun BindVideoWindowScene(
    portraitVideo: Boolean,
    storyMode: Boolean,
    settings: SettingsBindings,
    splitPanes: Boolean,
) {
    val coordinator = LocalPlaybackWindowCoordinator.current
    LaunchedEffect(
        coordinator, portraitVideo, storyMode, settings.autoRotate,
        settings.autoFullscreen, settings.portraitVideoFullscreenPortrait,
        settings.videoImmersiveStatusBar, splitPanes,
    ) {
        coordinator?.updateScene(
            WindowScene.Video(
                portraitVideo = portraitVideo,
                storyMode = storyMode,
                autoRotate = settings.autoRotate,
                autoFullscreen = settings.autoFullscreen,
                portraitVideoFullscreenPortrait = settings.portraitVideoFullscreenPortrait,
                immersiveStatusBar = storyMode || settings.videoImmersiveStatusBar,
                splitPanes = splitPanes,
            ),
        )
    }
}

@Composable
internal fun rememberFreeformWindowState(
    multiWindowMode: Boolean,
    pipMode: Boolean,
    widthDp: Float,
    heightDp: Float,
): HyperFreeformWindowState {
    var manualFullPageOverride by remember { mutableStateOf(false) }
    val compactFreeform = isCompactFreeformWindow(multiWindowMode, widthDp, heightDp)
    LaunchedEffect(compactFreeform) {
        if (!compactFreeform) manualFullPageOverride = false
    }
    val mode = resolveVideoWindowDisplayMode(
        isInPictureInPictureMode = pipMode,
        isInMultiWindowMode = multiWindowMode,
        widthDp = widthDp,
        heightDp = heightDp,
        manualFullPageOverride = manualFullPageOverride,
    )
    return HyperFreeformWindowState(mode = mode, onRestoreFullPage = { manualFullPageOverride = true })
}

@Composable
internal fun BindVideoDetailBackHandler(
    enabled: Boolean,
    onBack: () -> Unit,
) {
    androidx.activity.compose.BackHandler(enabled = enabled, onBack = onBack)
}

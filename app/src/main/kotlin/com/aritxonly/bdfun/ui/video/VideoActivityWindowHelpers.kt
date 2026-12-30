package com.aritxonly.bdfun.ui

import androidx.activity.BackEventCompat
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import com.aritxonly.bdfun.core.application.WindowScene
import com.aritxonly.bdfun.core.domain.isCompactFreeformWindow
import com.aritxonly.bdfun.core.domain.resolveVideoWindowDisplayMode
import com.aritxonly.bdfun.feature.settings.presentation.SettingsBindings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import com.aritxonly.bdfun.design.HyperCornerShape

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
internal fun rememberVideoDetailBackModifier(
    enabled: Boolean,
    videoKey: String,
    inSessionHistory: Boolean,
    onBack: () -> Unit,
): Modifier {
    val progress = remember { Animatable(0f) }
    var edgeLeft by remember { mutableStateOf(false) }
    BindVideoDetailPredictiveBack(
        enabled = enabled,
        videoKey = videoKey,
        inSessionHistory = inSessionHistory,
        progress = progress,
        onEdgeChanged = { edgeLeft = it },
        onBack = onBack,
    )
    return Modifier.videoDetailBackGesture(progress, edgeLeft)
}

private fun Modifier.videoDetailBackGesture(progress: Animatable<Float, *>, edgeLeft: Boolean): Modifier =
    graphicsLayer {
        val p = progress.value.coerceIn(0f, 1f)
        if (p > 0f) {
            val scale = 1f - 0.08f * p
            scaleX = scale
            scaleY = scale
            translationX = (if (edgeLeft) 1f else -1f) * 18.dp.toPx() * p
            translationY = 12.dp.toPx() * p
            alpha = 1f - 0.12f * p
            shape = HyperCornerShape(28.dp * p)
            clip = true
        }
    }

@Composable
private fun BindVideoDetailPredictiveBack(
    enabled: Boolean,
    videoKey: String,
    inSessionHistory: Boolean,
    progress: Animatable<Float, *>,
    onEdgeChanged: (Boolean) -> Unit,
    onBack: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    LaunchedEffect(videoKey) { progress.snapTo(0f) }
    val predictiveBack = com.aritxonly.teakui.theme.LocalTeakPredictiveBackEnabled.current
    if (predictiveBack) {
        PredictiveBackHandler(enabled = enabled) { events ->
            try {
                events.collect { event ->
                    onEdgeChanged(event.swipeEdge == BackEventCompat.EDGE_LEFT)
                    progress.snapTo(event.progress.coerceIn(0f, 1f))
                }
                onBack()
                if (inSessionHistory) progress.snapTo(0f)
            } catch (cancelled: CancellationException) {
                scope.launch { progress.animateTo(0f, spring(dampingRatio = 0.85f, stiffness = 420f)) }
                throw cancelled
            }
        }
    } else {
        androidx.activity.compose.BackHandler(enabled = enabled) {
            onBack()
            if (inSessionHistory) scope.launch { progress.snapTo(0f) }
        }
    }
}

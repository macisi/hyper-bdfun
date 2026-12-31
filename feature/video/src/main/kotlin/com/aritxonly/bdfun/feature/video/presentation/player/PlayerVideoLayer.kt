package com.aritxonly.bdfun.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.viewinterop.AndroidView
import com.aritxonly.bdfun.feature.video.presentation.VideoOutputViewport
import com.aritxonly.bdfun.feature.video.presentation.VideoPlaybackPlatform
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

@Composable
internal fun PlayerVideoLayer(
    playback: VideoPlaybackPlatform,
    mediaKey: String,
    pictureInPicture: Boolean,
    ui: VideoPlayerUiStateHolder,
    pictureTransform: Modifier,
    directSurface: Boolean = false,
) {
    val slot = LocalPortraitSlot.current
    val usePinnedOutput = slot != null && LocalPortraitMode.current?.active == true &&
        !slot.directAllowed && !pictureInPicture
    var size by remember(usePinnedOutput) { mutableStateOf(IntSize.Zero) }
    val measure = if (usePinnedOutput) Modifier.onSizeChanged { size = it } else Modifier
    var output by ui.playerViewRef
    val viewport = output?.viewport?.collectAsState()?.value
    val sourceState = LocalPlayerSourceCoordinator.current?.state?.collectAsState()?.value
    val showingCurrentVideo = !ui.fsAudioOnly.value && sourceState?.renderedMediaKey == mediaKey &&
        sourceState.preparedMediaKey == mediaKey
    val fitted = if (showingCurrentVideo) {
        fittedVideoViewport(viewport, size.takeIf { usePinnedOutput })
    } else IntSize.Zero

    DisposableEffect(playback, mediaKey) {
        onDispose { playback.setVideoViewport(0, 0) }
    }
    LaunchedEffect(playback, mediaKey, fitted) {
        if (fitted != IntSize.Zero) delay(500)
        playback.setVideoViewport(fitted.width, fitted.height)
    }
    Box(Modifier.fillMaxSize().then(measure).then(pictureTransform)) {
        if (usePinnedOutput) slot.DrawOutput(ui)
        else AndroidView(
            factory = { ctx -> PlayerOutputHost(ctx) },
            modifier = Modifier.fillMaxSize(),
            update = { host ->
                host.bind(playback) { playback.createOutput(host.context).also { output = it } }
                output = host.currentOutput
                host.currentOutput?.mirrored = ui.fsMirror.value && !directSurface
            },
            onRelease = { host ->
                if (output === host.currentOutput) output = null
                host.dispose()
            },
        )
    }
}

/** 竖屏图层整体等比缩放，视频在图层里的留黑也随之缩放。 */
internal fun fittedVideoViewport(viewport: VideoOutputViewport?, layerSize: IntSize?): IntSize {
    if (viewport == null || viewport.width <= 0 || viewport.height <= 0) return IntSize.Zero
    if (layerSize == null) return IntSize(viewport.width, viewport.height)
    if (layerSize.width <= 0 || layerSize.height <= 0 || viewport.hostWidth <= 0 || viewport.hostHeight <= 0) {
        return IntSize.Zero
    }
    val scale = minOf(layerSize.width.toDouble() / viewport.hostWidth, layerSize.height.toDouble() / viewport.hostHeight)
    val width = (viewport.width * scale).roundToInt()
    val height = (viewport.height * scale).roundToInt()
    return if (width > 0 && height > 0) IntSize(width, height) else IntSize.Zero
}

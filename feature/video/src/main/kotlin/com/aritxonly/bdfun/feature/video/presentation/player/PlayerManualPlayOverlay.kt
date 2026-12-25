package com.aritxonly.bdfun.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.aritxonly.bdfun.core.domain.ManualPlayOverlayState
import com.aritxonly.bdfun.core.domain.shouldShowManualPlayOverlay
import com.aritxonly.bdfun.design.PlayGlyph

@Composable
internal fun BoxScope.PlayerManualPlayOverlay(
    observed: PlayerObservedStateHolder,
    presentation: VideoPlayerPresentation,
    ui: VideoPlayerUiStateHolder,
    story: Boolean,
    playIcon: Int,
    onPlay: () -> Unit,
) {
    val playing by observed.playing
    val playWhenReady by observed.playWhenReady
    val ended by observed.ended
    val buffering by ui.showBuffering
    val audioOnly by ui.fsAudioOnly
    val locked by ui.fsLocked
    val scrubbing by ui.fsScrubbing
    val seeking = ui.seekPreviewMs.longValue >= 0L
    val show = shouldShowManualPlayOverlay(
        ManualPlayOverlayState(
            autoPlayEnabled = presentation.autoPlay,
            playing = playing,
            playWhenReady = playWhenReady,
            ended = ended,
            buffering = buffering,
            overlayBlocked = audioOnly || locked || presentation.pictureInPicture || story || scrubbing || seeking,
        ),
    )
    if (!show) return
    Box(
        modifier = Modifier
            .align(Alignment.Center)
            .zIndex(9f)
            .size(60.dp)
            .clip(CircleShape)
            .background(Color.Black.copy(alpha = 0.52f))
            .border(1.dp, Color.White.copy(alpha = 0.24f), CircleShape)
            .semantics { contentDescription = "播放" }
            .clickable(role = Role.Button, onClick = onPlay),
        contentAlignment = Alignment.Center,
    ) {
        PlayGlyph(playIcon, size = 28.dp)
    }
}

package com.aritxonly.bdfun.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aritxonly.bdfun.core.domain.computeRewindSubtitleWindow
import com.aritxonly.bdfun.core.domain.pickPreferredRewindSubtitleTrack
import com.aritxonly.bdfun.core.model.video.SubtitleCue
import com.aritxonly.bdfun.core.model.video.SubtitleTrack
import com.kyant.shapes.Capsule
import kotlinx.coroutines.delay

fun triggerRewindSubtitleIfNeeded(
    ui: VideoPlayerUiStateHolder,
    fromPositionMs: Long,
    toPositionMs: Long,
    subtitles: List<SubtitleTrack>,
    selectedSubtitle: SubtitleTrack?,
    onSelectSubtitle: (SubtitleTrack?) -> Unit,
) {
    if (subtitles.isEmpty()) return
    // 用户手动关闭字幕后不得再被回退自动字幕拉起；只有字幕启用但尚未选轨的默认态才自动选轨。
    if (!ui.fsSubtitlesOn.value) return
    if (selectedSubtitle != null) return
    val window = computeRewindSubtitleWindow(fromPositionMs, toPositionMs) ?: return
    val preferred = pickPreferredRewindSubtitleTrack(subtitles) ?: return
    ui.rewindSubtitleAutoSelected.value = true
    onSelectSubtitle(preferred)
    ui.rewindSubtitleWindow.value = window
}

fun clearRewindSubtitleManualOverride(ui: VideoPlayerUiStateHolder) {
    ui.rewindSubtitleWindow.value = null
    ui.rewindSubtitleAutoSelected.value = false
}

@Composable
internal fun BindRewindSubtitleLifecycle(
    ui: VideoPlayerUiStateHolder,
    mediaKey: String,
    positionMs: Long,
    onSelectSubtitle: (SubtitleTrack?) -> Unit,
) {
    LaunchedEffect(mediaKey) {
        clearRewindSubtitleManualOverride(ui)
    }
    val rewindWindow by ui.rewindSubtitleWindow
    LaunchedEffect(rewindWindow, positionMs) {
        val window = rewindWindow ?: return@LaunchedEffect
        if (!window.isActiveAt(positionMs)) {
            ui.rewindSubtitleWindow.value = null
            if (ui.rewindSubtitleAutoSelected.value) {
                delay(320L)
                if (ui.rewindSubtitleAutoSelected.value && ui.rewindSubtitleWindow.value == null) {
                    ui.rewindSubtitleAutoSelected.value = false
                    onSelectSubtitle(null)
                }
            }
        }
    }
}

@Composable
internal fun RewindSubtitleOverlay(
    cues: List<SubtitleCue>,
    positionMs: Long,
    bottomPadding: Dp,
    normalVisible: Boolean,
    rewindActive: Boolean,
    rewindAutoSelected: Boolean = false,
    compact: Boolean = false,
    isAi: Boolean = false,
) {
    val showRewindBadge = rewindAutoSelected && rewindActive && cues.isNotEmpty()
    if (!showRewindBadge && normalVisible && cues.isNotEmpty()) {
        SubtitleOverlay(
            cues = cues,
            positionMs = positionMs,
            bottomPadding = bottomPadding,
            compact = compact,
            isAi = isAi,
        )
        return
    }
    AnimatedVisibility(
        visible = showRewindBadge,
        enter = fadeIn(animationSpec = tween(180)),
        exit = fadeOut(animationSpec = tween(300)),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                modifier = Modifier
                    .clip(Capsule())
                    .background(Color.Black.copy(alpha = 0.42f))
                    .padding(horizontal = 9.dp, vertical = 2.dp),
            ) {
                Text(
                    text = "回退自动字幕",
                    color = Color.White.copy(alpha = 0.78f),
                    fontSize = 10.sp,
                )
            }
            Spacer(Modifier.height(4.dp))
            SubtitleOverlay(
                cues = cues,
                positionMs = positionMs,
                bottomPadding = bottomPadding,
                compact = compact,
                isAi = isAi,
            )
        }
    }
}

package com.aritxonly.bdfun.ui

import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import com.aritxonly.bdfun.core.domain.SeekBoundaryTickTracker
import com.aritxonly.bdfun.core.domain.SeekScrubTickTracker
import com.aritxonly.bdfun.core.model.video.SponsorSegment
import com.aritxonly.bdfun.core.model.video.VideoChapter

internal class FullscreenSeekBarUiStateHolder {
    val pressed = mutableStateOf(false)
    val dragRatio = mutableStateOf(-1f)
    val dragLook = mutableFloatStateOf(0f)
    val boundaryTracker = SeekBoundaryTickTracker()
    val scrubTracker = SeekScrubTickTracker()
    var chapters: List<VideoChapter> = emptyList()
    var sponsorSegments: List<SponsorSegment> = emptyList()
    var onBoundaryTick: () -> Unit = {}
    var onScrubTick: () -> Unit = {}
}

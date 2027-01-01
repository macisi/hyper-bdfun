package com.aritxonly.bdfun.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.aritxonly.bdfun.core.model.video.VideoItem
import com.aritxonly.bdfun.design.BdFunPalette

@Composable
internal fun GridVideoCover(
    video: VideoItem,
    progress: Float,
    selectionEnabled: Boolean,
    selected: Boolean,
    reserveMeta: Boolean,
    blurred: Boolean = false,
    undoMessage: String? = null,
) {
    VideoCoverFrame(
        video,
        imageSize = 720,
        blurred = blurred,
        undoMessage = undoMessage,
        shape = FeedCardTopCoverShape,
        drawBorder = false,
    ) {
        GridCoverMetrics(video, reserveMeta)

        VideoCoverBadges(video, topPadding = if (selectionEnabled) 32.dp else 6.dp)

        // 历史记录：封面底部一条清晰已看进度
        if (progress > 0f) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth(progress.coerceIn(0f, 1f))
                    .height(3.dp)
                    .background(
                        BdFunPalette.brand(
                            com.aritxonly.bdfun.feature.settings.presentation.LocalSettingsBindings.current.colorStyle,
                            dark = true,
                        ),
                    ),
            )
        }

        GridCoverSelection(selectionEnabled, selected)
    }
}

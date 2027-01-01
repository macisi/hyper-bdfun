package com.aritxonly.bdfun.ui

import com.aritxonly.teakui.icons.AdaptiveTeakUIIcons.Companion.current as teakIcons
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.aritxonly.bdfun.core.model.video.VideoItem
import com.aritxonly.bdfun.design.BdFunPalette

/** 大卡封面底部压暗；常量复用，避免每次重组重建 Brush。 */
private val LargeCoverScrim = Brush.verticalGradient(0f to Color.Transparent, 0.55f to Color(0x73000000), 1f to Color(0xAA000000))

@Composable
internal fun LargeVideoCover(
    video: VideoItem, progress: Float, blurred: Boolean = false, undoMessage: String? = null,
    media: (@Composable BoxScope.() -> Unit)? = null,
    muted: Boolean = true,
    onToggleMute: (() -> Unit)? = null,
) {
    VideoCoverFrame(
        video,
        imageSize = 1080,
        blurred = blurred,
        undoMessage = undoMessage,
        media = media,
        shape = FeedCardTopCoverShape,
        drawBorder = false,
    ) {
        LargeCoverMetrics(video, shiftLeft = onToggleMute != null)
        VideoCoverBadges(video)
        if (onToggleMute != null) {
            LargeCoverMuteButton(muted, onToggleMute)
        }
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
    }
}

/** 自动播放时的静音开关：和动态卡一样点一下切换声音，不跳转视频。 */
@Composable
private fun BoxScope.LargeCoverMuteButton(muted: Boolean, onToggleMute: () -> Unit) {
    Box(
        modifier = Modifier
            .align(Alignment.BottomEnd)
            .padding(end = 8.dp, bottom = 8.dp)
            .size(28.dp)
            .clip(CircleShape)
            .background(Color(0xB809090B))
            .clickable(interactionSource = null, indication = null) { onToggleMute() },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = if (muted) teakIcons.VolumeOff else teakIcons.VolumeUp,
            contentDescription = if (muted) "大卡自动播放静音" else "大卡自动播放声音",
            tint = Color.White,
            modifier = Modifier.size(16.dp),
        )
    }
}

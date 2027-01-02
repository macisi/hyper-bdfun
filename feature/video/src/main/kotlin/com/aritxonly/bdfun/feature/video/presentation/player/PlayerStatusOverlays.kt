package com.aritxonly.bdfun.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.aritxonly.bdfun.core.domain.findChapterTitleAt
import com.aritxonly.bdfun.core.domain.formatSeekDelta
import com.aritxonly.bdfun.core.model.video.VideoChapter
import com.aritxonly.bdfun.design.BdFunPalette
import com.kyant.shapes.Capsule
import kotlin.math.roundToInt
import com.aritxonly.bdfun.design.HyperCornerShape

@Composable
fun BoxScope.PlayerStatusOverlays(
    ui: VideoPlayerUiStateHolder,
    fullscreen: Boolean,
    playIcon: Int,
    buffering: @Composable (Modifier) -> Unit,
    accentColor: Color = BdFunPalette.brand(BdFunPalette.StyleHyperBlue, dark = true),
) {
    val showBuffering by ui.showBuffering
    if (showBuffering) buffering(Modifier.align(Alignment.Center))
    PlayerBoostOverlay(ui, fullscreen, playIcon)
    PlayerGestureTips(ui, accentColor)
}

@Composable
private fun BoxScope.PlayerBoostOverlay(ui: VideoPlayerUiStateHolder, fullscreen: Boolean, playIcon: Int) {
    val boosting by ui.boosting
    val boostSpeed by ui.boostSpeed
    if (boosting) {
        val safeTop = if (fullscreen) maxOf(
            WindowInsets.statusBars.asPaddingValues().calculateTopPadding(),
            WindowInsets.displayCutout.asPaddingValues().calculateTopPadding(),
        ) else 0.dp
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = safeTop + 12.dp)
                .videoSurfaceBlurRegion(cornerRadius = 999.dp, blurRadius = 18.dp)
                .clip(Capsule())
                .background(Color.Black.copy(alpha = 0.50f))
                .padding(horizontal = 14.dp, vertical = 8.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                BoostTriangles(playIcon)
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "${trimSpeed(boostSpeed)}×播放中",
                    color = Color.White,
                    fontSize = 12.sp,
                )
            }
        }
    }

}

@Composable
private fun BoxScope.PlayerGestureTips(ui: VideoPlayerUiStateHolder, accentColor: Color) {
    val brightnessTip by ui.brightnessTip
    val volumeTip by ui.volumeTip
    brightnessTip?.let { value -> GestureIconTip(true, value, Modifier.align(Alignment.Center), accentColor) }
    volumeTip?.let { value -> GestureIconTip(false, value, Modifier.align(Alignment.Center), accentColor) }
}

@Composable
internal fun PlayerSeekFeedback(
    ui: VideoPlayerUiStateHolder,
    fullscreen: Boolean,
    durationMs: Long,
    chapters: List<VideoChapter> = emptyList(),
    thumbnail: @Composable (Long, Modifier) -> Boolean,
    filmstrip: (@Composable (Long, Boolean, Modifier) -> Boolean)? = null,
    accentColor: Color = BdFunPalette.brand(BdFunPalette.StyleHyperBlue, dark = true),
) {
    val gesturePosition by ui.seekPreviewMs
    val barPosition by ui.fsBarPreviewMs
    val scrubbing by ui.fsScrubbing
    val seekBaseMs by ui.seekBaseMs
    val cancelArmed by ui.seekCancelArmed
    val barAnchorRatio by ui.seekBarAnchorRatio
    val previewMs = if (gesturePosition >= 0L) gesturePosition else if (scrubbing) barPosition else -1L
    if (previewMs < 0L || durationMs <= 0L) return

    androidx.compose.runtime.CompositionLocalProvider(LocalSeekAccentColor provides accentColor) {
        PlayerSeekFeedbackOverlay(
            previewMs = previewMs, durationMs = durationMs,
            deltaText = formatSeekDelta(previewMs - seekBaseMs),
            chapterTitle = findChapterTitleAt(chapters, previewMs),
            cancelArmed = cancelArmed, isBarScrub = scrubbing && gesturePosition < 0L && barAnchorRatio in 0f..1f,
            barAnchorRatio = barAnchorRatio, fullscreen = fullscreen,
            thumbnail = thumbnail, filmstrip = filmstrip,
        )
    }
}

private val LocalSeekAccentColor = androidx.compose.runtime.staticCompositionLocalOf {
    BdFunPalette.brand(BdFunPalette.StyleHyperBlue, dark = true)
}

@Composable
private fun PlayerSeekFeedbackOverlay(
    previewMs: Long,
    durationMs: Long,
    deltaText: String,
    chapterTitle: String?,
    cancelArmed: Boolean,
    isBarScrub: Boolean,
    barAnchorRatio: Float,
    fullscreen: Boolean,
    thumbnail: @Composable (Long, Modifier) -> Boolean,
    filmstrip: (@Composable (Long, Boolean, Modifier) -> Boolean)?,
) {
    val timeLabel = "${formatPlayTime(previewMs)} / ${formatPlayTime(durationMs)}"
    val density = LocalDensity.current

    BoxWithConstraints(Modifier.fillMaxSize().zIndex(12f)) {
        val centerWidth = if (filmstrip != null) {
            if (fullscreen) minOf(maxWidth * 0.21f, maxHeight * 0.54f, 168.dp) else minOf(maxWidth * 0.34f, 132.dp)
        } else {
            minOf(maxWidth * (if (fullscreen) 0.23f else 0.35f), maxHeight * 0.68f, 236.dp)
        }
        val stripWidth = if (filmstrip != null) minOf(centerWidth * 2.16f + 12.dp, maxWidth - 24.dp) else centerWidth
        val thumbHeight = centerWidth * (9f / 16f)
        var measuredCardWidthPx by remember { mutableIntStateOf(0) }
        val activeCardWidthPx = if (measuredCardWidthPx > 0) measuredCardWidthPx.toFloat() else with(density) { stripWidth.toPx() }
        val marginPx = with(density) { 12.dp.toPx() }
        val maxWidthPx = with(density) { maxWidth.toPx() }
        val clampedX = ((maxWidthPx * barAnchorRatio.coerceIn(0f, 1f)) - activeCardWidthPx / 2f)
            .coerceIn(marginPx, (maxWidthPx - activeCardWidthPx - marginPx).coerceAtLeast(marginPx))

        val cardModifier = if (isBarScrub) {
            Modifier
                .align(Alignment.BottomStart)
                .padding(bottom = if (fullscreen) 88.dp else 54.dp)
                .offset { IntOffset(clampedX.roundToInt(), 0) }
        } else {
            Modifier.align(Alignment.Center).padding(horizontal = 24.dp)
        }.onSizeChanged { measuredCardWidthPx = it.width }

        Column(
            modifier = cardModifier,
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            val loaded = SeekFeedbackThumbBox(
                previewMs = previewMs,
                stripWidth = stripWidth,
                thumbHeight = thumbHeight,
                cancelArmed = cancelArmed,
                thumbnail = thumbnail,
                filmstrip = filmstrip,
            )
            SeekFeedbackCaption(
                loaded = loaded,
                isBarScrub = isBarScrub,
                timeLabel = timeLabel,
                deltaText = deltaText,
                chapterTitle = chapterTitle,
                cancelArmed = cancelArmed,
                maxTextWidth = maxOf(stripWidth, 180.dp),
            )
        }
    }
}

@Composable
private fun SeekFeedbackThumbBox(
    previewMs: Long,
    stripWidth: androidx.compose.ui.unit.Dp,
    thumbHeight: androidx.compose.ui.unit.Dp,
    cancelArmed: Boolean,
    thumbnail: @Composable (Long, Modifier) -> Boolean,
    filmstrip: (@Composable (Long, Boolean, Modifier) -> Boolean)?,
): Boolean {
    var loaded = false
    Box(Modifier.graphicsLayer { alpha = if (cancelArmed) 0.48f else 1f }) {
        val boxModifier = Modifier.size(stripWidth, thumbHeight)
        loaded = filmstrip?.invoke(previewMs, cancelArmed, boxModifier) ?: thumbnail(previewMs, boxModifier)
        if (loaded && filmstrip == null && cancelArmed) {
            Box(boxModifier.border(2.dp, Color(0xFFFF5A5F), HyperCornerShape(12.dp)))
        }
    }
    return loaded
}

@Composable
private fun SeekFeedbackCaption(
    loaded: Boolean,
    isBarScrub: Boolean,
    timeLabel: String,
    deltaText: String,
    chapterTitle: String?,
    cancelArmed: Boolean,
    maxTextWidth: androidx.compose.ui.unit.Dp,
) {
    if (!loaded && isBarScrub) {
        SeekFeedbackMetaPill(timeLabel, deltaText, chapterTitle, cancelArmed, maxTextWidth)
        return
    }
    if (!loaded) {
        GestureTip(label = timeLabel, modifier = Modifier.padding(horizontal = 8.dp))
    } else {
        Text(
            text = timeLabel,
            color = if (cancelArmed) Color.White.copy(alpha = 0.72f) else Color.White,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
            style = androidx.compose.ui.text.TextStyle(
                shadow = Shadow(Color.Black.copy(alpha = 0.85f), Offset(0f, 2f), 4f),
            ),
        )
    }
    SeekFeedbackMetaBadges(deltaText, chapterTitle, cancelArmed, maxTextWidth)
}

@Composable
private fun SeekFeedbackMetaPill(
    timeLabel: String,
    deltaText: String,
    chapterTitle: String?,
    cancelArmed: Boolean,
    maxTextWidth: androidx.compose.ui.unit.Dp,
) {
    Column(
        modifier = Modifier
            .clip(HyperCornerShape(14.dp))
            .background(Color.Black.copy(alpha = 0.72f))
            .border(
                1.dp,
                if (cancelArmed) Color(0xFFFF5A5F).copy(alpha = 0.85f) else Color.White.copy(alpha = 0.14f),
                HyperCornerShape(14.dp),
            )
            .padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = timeLabel,
                color = if (cancelArmed) Color.White.copy(alpha = 0.72f) else Color.White,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
            )
            SeekDeltaBadge(deltaText = deltaText, cancelArmed = cancelArmed)
        }
        SeekChapterAndCancelRow(
            chapterTitle = chapterTitle,
            cancelArmed = cancelArmed,
            maxTextWidth = maxTextWidth,
        )
    }
}

@Composable
private fun SeekFeedbackMetaBadges(
    deltaText: String,
    chapterTitle: String?,
    cancelArmed: Boolean,
    maxTextWidth: androidx.compose.ui.unit.Dp,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        SeekDeltaBadge(deltaText = deltaText, cancelArmed = cancelArmed)
        Box(
            modifier = Modifier
                .clip(Capsule())
                .background(
                    if (cancelArmed) Color(0xCC3B1317) else Color.Black.copy(alpha = 0.56f),
                )
                .padding(horizontal = 8.dp, vertical = 3.dp),
        ) {
            Text(
                text = if (cancelArmed) "松手取消跳转" else "上滑取消",
                color = if (cancelArmed) Color(0xFFFF8A8E) else Color.White.copy(alpha = 0.76f),
                fontSize = 11.sp,
                fontWeight = if (cancelArmed) FontWeight.SemiBold else FontWeight.Normal,
            )
        }
    }
    if (chapterTitle != null) {
        Box(
            modifier = Modifier
                .widthIn(max = maxTextWidth)
                .clip(Capsule())
                .background(Color.Black.copy(alpha = 0.62f))
                .padding(horizontal = 10.dp, vertical = 3.dp),
        ) {
            Text(
                text = chapterTitle,
                color = Color.White.copy(alpha = 0.92f),
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun SeekDeltaBadge(deltaText: String, cancelArmed: Boolean) {
    Box(
        modifier = Modifier
            .clip(Capsule())
            .background(if (cancelArmed) Color(0xCC3B1317) else Color.Black.copy(alpha = 0.64f))
            .padding(horizontal = 8.dp, vertical = 3.dp),
    ) {
        Text(
            text = deltaText,
            color = if (cancelArmed) Color(0xFFFF8A8E) else LocalSeekAccentColor.current,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
private fun SeekChapterAndCancelRow(
    chapterTitle: String?,
    cancelArmed: Boolean,
    maxTextWidth: androidx.compose.ui.unit.Dp,
) {
    if (chapterTitle != null) {
        Text(
            text = chapterTitle,
            modifier = Modifier.widthIn(max = maxTextWidth),
            color = Color.White.copy(alpha = 0.88f),
            fontSize = 11.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
    Text(
        text = if (cancelArmed) "松手取消跳转" else "上滑取消",
        color = if (cancelArmed) Color(0xFFFF8A8E) else Color.White.copy(alpha = 0.68f),
        fontSize = 11.sp,
        fontWeight = if (cancelArmed) FontWeight.SemiBold else FontWeight.Normal,
    )
}

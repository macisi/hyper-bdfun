package com.aritxonly.bdfun.ui

import android.content.ClipData
import android.content.ClipboardManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.aritxonly.bdfun.core.application.PlaybackController
import com.aritxonly.bdfun.core.application.PlaybackDynamicRange
import com.aritxonly.bdfun.core.application.PlaybackTelemetry
import com.aritxonly.bdfun.core.application.formatStatsForNerdsClipboard
import com.aritxonly.bdfun.core.domain.SurfaceJankSnapshot
import com.aritxonly.bdfun.design.HyperCornerShape
import com.kyant.shapes.Capsule
import kotlinx.coroutines.delay
import java.util.Locale

@Composable
internal fun BoxScope.PlayerStatsOverlay(
    visible: Boolean,
    fullscreen: Boolean,
    playback: PlaybackController,
    bvid: String,
    cid: Long,
    qualityLabel: String,
    onClose: () -> Unit,
    surfaceJankProvider: () -> SurfaceJankSnapshot? = { null },
) {
    var sampled by remember(playback) { mutableStateOf(playback.telemetry.value) }
    var surfaceJank by remember(playback) { mutableStateOf<SurfaceJankSnapshot?>(null) }
    LaunchedEffect(visible, playback) {
        if (!visible) return@LaunchedEffect
        while (true) {
            sampled = playback.sampleTelemetry()
            surfaceJank = surfaceJankProvider()
            delay(1_000L)
        }
    }
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(150)),
        exit = fadeOut(tween(150)),
        modifier = Modifier
            .align(Alignment.TopStart)
            .padding(start = 14.dp, top = if (fullscreen) 54.dp else 10.dp, end = 14.dp)
            .zIndex(30f),
    ) {
        StatsOverlayCard(
            bvid = bvid,
            cid = cid,
            qualityLabel = qualityLabel,
            telemetry = sampled,
            surfaceJank = surfaceJank,
            fullscreen = fullscreen,
            onClose = onClose,
        )
    }
}

@Composable
private fun StatsOverlayCard(
    bvid: String,
    cid: Long,
    qualityLabel: String,
    telemetry: PlaybackTelemetry,
    surfaceJank: SurfaceJankSnapshot?,
    fullscreen: Boolean,
    onClose: () -> Unit,
) {
    val context = LocalContext.current
    var copied by remember { mutableStateOf(false) }
    LaunchedEffect(copied) {
        if (copied) {
            delay(1_500L)
            copied = false
        }
    }
    val shape = HyperCornerShape(14.dp)
    val surfaceBlurActive = LocalVideoSurfaceBlurRegistry.current != null
    Column(
        modifier = Modifier
            .widthIn(min = 240.dp, max = if (fullscreen) 340.dp else 296.dp)
            .videoSurfaceBlurRegion(cornerRadius = 14.dp, blurRadius = 20.dp)
            .clip(shape)
            .background(Color.Black.copy(alpha = if (surfaceBlurActive) 0.62f else 0.78f))
            .border(1.dp, Color.White.copy(alpha = 0.14f), shape)
            .padding(horizontal = 11.dp, vertical = 9.dp),
    ) {
        StatsOverlayHeader(
            copied = copied,
            onCopy = {
                val base = formatStatsForNerdsClipboard(bvid, cid, qualityLabel, telemetry)
                val report = if (surfaceJank != null && surfaceJank.hasSamples) {
                    "$base\nSurface Jank: ${surfaceJank.totalJankFrames}/${surfaceJank.totalFrames} " +
                        "(app=${surfaceJank.appJankFrames}, composer=${surfaceJank.composerJankFrames}, other=${surfaceJank.otherJankFrames})"
                } else {
                    base
                }
                context.getSystemService(ClipboardManager::class.java)
                    ?.setPrimaryClip(ClipData.newPlainText("bdfun-stats", report))
                copied = true
            },
            onClose = onClose,
        )
        Spacer(Modifier.height(6.dp))
        StatsOverlayMetrics(
            bvid = bvid,
            cid = cid,
            qualityLabel = qualityLabel,
            telemetry = telemetry,
            surfaceJank = surfaceJank,
            fullscreen = fullscreen,
        )
    }
}

@Composable
private fun StatsOverlayHeader(
    copied: Boolean,
    onCopy: () -> Unit,
    onClose: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            text = "Stats for Nerds",
            color = Color.White,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.weight(1f),
        )
        StatsActionChip(label = if (copied) "已复制" else "复制", onClick = onCopy)
        StatsActionChip(label = "关闭", onClick = onClose)
    }
}

@Composable
private fun StatsActionChip(
    label: String,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .clip(Capsule())
            .background(Color.White.copy(alpha = 0.14f))
            .clickable(interactionSource = null, indication = null, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 2.dp),
    ) {
        Text(text = label, color = Color.White.copy(alpha = 0.9f), fontSize = 10.sp)
    }
}

@Composable
private fun StatsOverlayMetrics(
    bvid: String,
    cid: Long,
    qualityLabel: String,
    telemetry: PlaybackTelemetry,
    surfaceJank: SurfaceJankSnapshot?,
    fullscreen: Boolean,
) {
    val lines = remember(bvid, cid, qualityLabel, telemetry, surfaceJank) {
        buildMetricLines(bvid, cid, qualityLabel, telemetry, surfaceJank)
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = if (fullscreen) 220.dp else 132.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        lines.forEach { (label, value) ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = label,
                    color = Color.White.copy(alpha = 0.62f),
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace,
                    modifier = Modifier.widthIn(min = 58.dp),
                )
                Text(
                    text = value,
                    color = Color.White.copy(alpha = 0.94f),
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

private fun buildMetricLines(
    bvid: String,
    cid: Long,
    qualityLabel: String,
    telemetry: PlaybackTelemetry,
    surfaceJank: SurfaceJankSnapshot?,
): List<Pair<String, String>> {
    val res = if (telemetry.videoWidth > 0 && telemetry.videoHeight > 0) {
        "${telemetry.videoWidth}x${telemetry.videoHeight}"
    } else "-"
    val fps = if (telemetry.videoFps > 0f) String.format(Locale.US, "%.2f fps", telemetry.videoFps) else "-"
    val dr = when (telemetry.dynamicRange) {
        PlaybackDynamicRange.DolbyVision -> "Dolby Vision"
        PlaybackDynamicRange.Hdr10 -> "HDR10"
        PlaybackDynamicRange.Hlg -> "HLG"
        PlaybackDynamicRange.Sdr -> "SDR"
    }
    val hw = when (telemetry.hardwareAccelerated) {
        true -> "HW"
        false -> "SW"
        null -> "-"
    }
    val vBitrate = if (telemetry.videoBitrateBps > 0L) {
        String.format(Locale.US, "%.2f Mbps", telemetry.videoBitrateBps / 1_000_000.0)
    } else "-"
    val bw = if (telemetry.bandwidthEstimateBps > 0L) {
        String.format(Locale.US, "%.1f Mbps", telemetry.bandwidthEstimateBps / 1_000_000.0)
    } else "-"
    val ahead = ((telemetry.bufferedMs - telemetry.positionMs).coerceAtLeast(0L)) / 1000.0
    val mb = telemetry.transferredBytes / (1024.0 * 1024.0)
    return buildList {
        add("ID" to "$bvid · $cid ($qualityLabel)")
        add("Video" to "$res @ $fps · $dr")
        add("Codec" to "${telemetry.videoCodecRaw.ifBlank { telemetry.videoCodec }.ifBlank { "-" }} · $vBitrate")
        add("Decoder" to "${telemetry.videoDecoderName.ifBlank { "-" }} ($hw)")
        add("Dropped" to "${telemetry.droppedFrames} frames · ${String.format(Locale.US, "%.2fx", telemetry.playbackSpeed)}")
        if (surfaceJank != null && surfaceJank.hasSamples) {
            add(
                "Surface" to "${surfaceJank.totalJankFrames}/${surfaceJank.totalFrames} jank " +
                    "(app ${surfaceJank.appJankFrames} · comp ${surfaceJank.composerJankFrames})",
            )
        }
        add("Audio" to telemetry.audio.summaryText().ifBlank { "-" })
        if (telemetry.audioDecoderName.isNotBlank()) add("ADec" to telemetry.audioDecoderName)
        add("Network" to String.format(Locale.US, "%s · Ahead %.1fs · %.1f MB", bw, ahead, mb))
        if (telemetry.activeUrlHost.isNotBlank()) add("CDN" to telemetry.activeUrlHost)
    }
}

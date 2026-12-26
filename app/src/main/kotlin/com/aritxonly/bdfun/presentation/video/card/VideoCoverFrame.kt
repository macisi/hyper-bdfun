package com.aritxonly.bdfun.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import coil3.compose.AsyncImagePainter
import com.aritxonly.bdfun.BuildConfig
import com.aritxonly.bdfun.core.model.video.VideoItem
import com.aritxonly.bdfun.design.HyperCornerShape
import com.aritxonly.teakui.icons.AdaptiveTeakUIIcons.Companion.current as teakIcons
import com.aritxonly.teakui.icons.AppGlyph
import kotlinx.coroutines.delay
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
internal fun VideoCoverFrame(
    video: VideoItem,
    imageSize: Int,
    blurred: Boolean,
    undoMessage: String?,
    /** 封面上的内嵌画面（自动播放）；画在封面之上、压暗与信息层之下。 */
    media: (@Composable BoxScope.() -> Unit)? = null,
    metrics: @Composable BoxScope.() -> Unit,
) {
    val colors = MiuixTheme.colorScheme
    val blurProgress by animateFloatAsState(
        targetValue = if (blurred) 1f else 0f,
        animationSpec = tween(280, easing = FastOutSlowInEasing),
        label = "video_cover_blur",
    )
    // 撤销成功后 undoMessage 会立刻变 null；保留上一份文案，让提示跟着模糊一起淡出。
    var lastNotice by remember { mutableStateOf<String?>(null) }
    if (undoMessage != null && undoMessage != lastNotice) SideEffect { lastNotice = undoMessage }
    val blurVisible by remember { derivedStateOf { blurProgress > 0.01f } }
    val fading by remember { derivedStateOf { blurProgress > 0f } }
    val metricsVisible by remember { derivedStateOf { blurProgress < 0.99f } }
    val notice = undoMessage ?: lastNotice
    val isDark = colors.background.luminance() < 0.5f
    val hairline = if (isDark) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.05f)
    val coverShape = HyperCornerShape(12.dp)
    val controller = rememberCoverLoadController(video, imageSize)
    val spec = remember(video.cover, controller.retryAttempt) {
        resolveCoverRequestSpec(video.cover, controller.retryAttempt)
    }
    BindCoverRecoveryEffect(video, imageSize, spec, controller)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(16f / 9f)
            .clip(coverShape)
            .border(0.5.dp, hairline, coverShape)
            .background(colors.surfaceContainerHigh),
    ) {
        VideoCoverImage(video, imageSize, spec, controller, blurVisible, blurProgress)

        if (!blurred && (spec.url.isBlank() || controller.exhausted)) {
            CoverFallbackOverlay(
                blank = spec.url.isBlank(),
                exhausted = controller.exhausted,
                onRetry = controller::retryManually,
            )
        }

        // 自动播放画面盖住静态封面，但不遮挡下面的压暗/播放量/静音控件。
        media?.invoke(this)

        if (notice != null && blurVisible) {
            Box(Modifier.matchParentSize().graphicsLayer { alpha = blurProgress }) {
                BlurredCoverNotice(notice)
            }
        }

        // 播放量/时长/充电/已看进度/勾选随模糊一起淡出，撤销时再淡回来。
        if (!blurred || metricsVisible) {
            val overlay = if (fading) Modifier.graphicsLayer { alpha = 1f - blurProgress } else Modifier
            Box(Modifier.matchParentSize().then(overlay), content = metrics)
        }
    }
}

internal enum class CoverPhase { Init, Empty, Loading, Success, Error }

@Composable
private fun VideoCoverImage(
    video: VideoItem,
    imageSize: Int,
    spec: CoverRequestSpec,
    controller: CoverLoadController,
    blurVisible: Boolean,
    blurProgress: Float,
) {
    AsyncImage(
        model = rememberImageRequest(
            data = spec.url.ifEmpty { null },
            crossfade = false,
            size = imageSize,
            bypassCache = spec.bypassCache,
            retryKey = spec.retryKey,
        ),
        contentDescription = video.title,
        contentScale = ContentScale.Crop,
        onState = controller.handleState,
        modifier = Modifier
            .fillMaxSize()
            // 模糊半径跟着状态渐变，不再点击后一帧直接变糊。
            .then(
                if (blurVisible) Modifier.graphicsLayer {
                    clip = true
                    val radius = 48.dp.toPx() * blurProgress
                    renderEffect = if (radius > 0f) BlurEffect(radius, radius, TileMode.Clamp) else null
                } else Modifier,
            ),
    )
}

@Composable
private fun rememberCoverLoadController(
    video: VideoItem,
    imageSize: Int,
): CoverLoadController = remember(video.bvid, video.cover, imageSize) {
    CoverLoadController(video.bvid, video.cover, imageSize)
}

@Composable
private fun BindCoverRecoveryEffect(
    video: VideoItem,
    imageSize: Int,
    spec: CoverRequestSpec,
    controller: CoverLoadController,
) {
    LaunchedEffect(video.bvid, video.cover, imageSize) {
        if (video.cover.isBlank() && BuildConfig.DEBUG) {
            com.aritxonly.bdfun.data.LogCollector.record(
                "COVER",
                "blank bvid=${video.bvid} sz=$imageSize title=${video.title.take(24)}",
            )
        }
    }
    LaunchedEffect(controller.phase, controller.retryAttempt, video.bvid, spec.url, imageSize) {
        if (spec.url.isBlank()) return@LaunchedEffect
        when (controller.phase) {
            CoverPhase.Error -> handleErrorRetry(video, imageSize, controller)
            CoverPhase.Init, CoverPhase.Empty -> handleUnstartedKick(video, imageSize, controller)
            CoverPhase.Loading -> {
                delay(3500L)
                if (controller.phase == CoverPhase.Loading && BuildConfig.DEBUG) {
                    com.aritxonly.bdfun.data.LogCollector.record(
                        "COVER",
                        "stuck bvid=${video.bvid} attempt=${controller.retryAttempt} sz=$imageSize url=${summarizeCoverUrl(spec.url)}",
                    )
                }
            }
            CoverPhase.Success -> Unit
        }
    }
}

private suspend fun handleErrorRetry(
    video: VideoItem,
    imageSize: Int,
    controller: CoverLoadController,
) {
    val attempt = controller.retryAttempt
    if (attempt < MAX_COVER_AUTO_RETRIES) {
        delay(coverRetryDelayMs(attempt))
        if (controller.phase == CoverPhase.Error) {
            val next = attempt + 1
            if (BuildConfig.DEBUG) {
                val nextUrl = resolveCoverRequestSpec(video.cover, next).url
                com.aritxonly.bdfun.data.LogCollector.record(
                    "COVER",
                    "retry bvid=${video.bvid} next=$next sz=$imageSize url=${summarizeCoverUrl(nextUrl)}",
                )
            }
            controller.advanceRetry()
        }
    } else {
        controller.markExhausted()
    }
}

private suspend fun handleUnstartedKick(
    video: VideoItem,
    imageSize: Int,
    controller: CoverLoadController,
) {
    val snapshot = controller.phase
    delay(2500L)
    if (controller.phase == snapshot) {
        if (controller.retryAttempt < MAX_COVER_AUTO_RETRIES) {
            if (BuildConfig.DEBUG) {
                com.aritxonly.bdfun.data.LogCollector.record(
                    "COVER",
                    "kick bvid=${video.bvid} from=$snapshot next=${controller.retryAttempt + 1} sz=$imageSize",
                )
            }
            controller.advanceRetry()
        } else {
            controller.markExhausted()
        }
    }
}

@Composable
private fun BoxScope.CoverFallbackOverlay(
    blank: Boolean,
    exhausted: Boolean,
    onRetry: () -> Unit,
) {
    val colors = MiuixTheme.colorScheme
    if (blank) {
        AppGlyph(
            icon = teakIcons.drawables.SquarePlay,
            tint = colors.onSurfaceVariantSummary.copy(alpha = 0.28f),
            size = 28.dp,
            modifier = Modifier.align(Alignment.Center),
        )
    } else if (exhausted) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier
                .align(Alignment.Center)
                .clip(RoundedCornerShape(999.dp))
                .background(colors.surface.copy(alpha = 0.78f))
                .clickable(onClick = onRetry)
                .padding(horizontal = 12.dp, vertical = 6.dp),
        ) {
            AppGlyph(
                icon = teakIcons.drawables.SquarePlay,
                tint = colors.onSurfaceVariantSummary,
                size = 14.dp,
            )
            Text(
                text = "点击重试",
                color = colors.onSurfaceVariantSummary,
                fontSize = 11.5.sp,
            )
        }
    }
}

private class CoverLoadController(
    private val bvid: String,
    private val url: String,
    private val imageSize: Int,
) {
    var phase by mutableStateOf(CoverPhase.Init)
        private set
    var retryAttempt by mutableIntStateOf(0)
        private set
    var exhausted by mutableStateOf(false)
        private set
    private var startedNs = System.nanoTime()
    val handleState: (AsyncImagePainter.State) -> Unit = ::onState

    fun advanceRetry() {
        exhausted = false
        retryAttempt += 1
        startedNs = System.nanoTime()
    }

    fun markExhausted() {
        exhausted = true
    }

    fun retryManually() {
        if (BuildConfig.DEBUG) {
            com.aritxonly.bdfun.data.LogCollector.record(
                "COVER",
                "manual-retry bvid=$bvid sz=$imageSize url=${summarizeCoverUrl(url)}",
            )
        }
        exhausted = false
        retryAttempt += 1
        phase = CoverPhase.Loading
        startedNs = System.nanoTime()
    }

    private fun onState(state: AsyncImagePainter.State) {
        val prev = phase
        when (state) {
            AsyncImagePainter.State.Empty -> {
                if (prev != CoverPhase.Init && prev != CoverPhase.Empty && BuildConfig.DEBUG) {
                    com.aritxonly.bdfun.data.LogCollector.record(
                        "COVER",
                        "reset-empty bvid=$bvid prev=$prev sz=$imageSize url=${summarizeCoverUrl(url)}",
                    )
                }
                phase = CoverPhase.Empty
                startedNs = System.nanoTime()
            }
            is AsyncImagePainter.State.Loading -> {
                if (prev == CoverPhase.Success && BuildConfig.DEBUG) {
                    com.aritxonly.bdfun.data.LogCollector.record(
                        "COVER",
                        "reset-loading bvid=$bvid prev=$prev sz=$imageSize url=${summarizeCoverUrl(url)}",
                    )
                }
                phase = CoverPhase.Loading
                startedNs = System.nanoTime()
            }
            is AsyncImagePainter.State.Error -> {
                phase = CoverPhase.Error
                if (BuildConfig.DEBUG) {
                    val t = state.result.throwable
                    val dt = (System.nanoTime() - startedNs) / 1_000_000L
                    com.aritxonly.bdfun.data.LogCollector.record(
                        "COVER",
                        "error bvid=$bvid attempt=$retryAttempt sz=$imageSize dt=${dt}ms " +
                            "err=${t.javaClass.name}:${t.message} url=${summarizeCoverUrl(url)}",
                    )
                }
            }
            is AsyncImagePainter.State.Success -> {
                phase = CoverPhase.Success
                exhausted = false
                if (BuildConfig.DEBUG) {
                    val dt = (System.nanoTime() - startedNs) / 1_000_000L
                    val img = state.result.image
                    com.aritxonly.bdfun.data.LogCollector.record(
                        "COVER",
                        "ok bvid=$bvid attempt=$retryAttempt sz=$imageSize src=${state.result.dataSource} " +
                            "img=${img.width}x${img.height} dt=${dt}ms ${summarizeCoverUrl(url)}",
                    )
                }
            }
        }
    }
}

private fun summarizeCoverUrl(raw: String): String {
    if (raw.isBlank()) return "<blank>"
    val clean = raw.substringBefore('?').substringBefore('#')
    val schemeEnd = clean.indexOf("://")
    if (schemeEnd < 0) return clean.takeLast(48)
    val hostStart = schemeEnd + 3
    val pathStart = clean.indexOf('/', hostStart)
    if (pathStart < 0) return clean
    val host = clean.substring(0, pathStart)
    val path = clean.substring(pathStart)
    return if (path.length <= 44) "$host$path" else "$host/...${path.takeLast(40)}"
}

package com.aritxonly.bdfun.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.aritxonly.bdfun.design.LocalBdFunTokens
import com.aritxonly.teakui.chrome.LocalReducedMotion
import com.kyant.shapes.Capsule
import kotlinx.coroutines.delay
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlin.math.PI
import kotlin.math.sin

/**
 * 「正在直播」的 UP 头像。
 *
 * 和普通 UP 头像的区别：图片底部压一个「直播中」小胶囊（左侧带白色呼吸脉冲圆点），
 * 外面套一圈品牌主色静环与向外扩散淡出的雷达脉冲环（减少动态效果下关闭扩散动画）。
 */
@Composable
internal fun LiveAvatar(
    name: String,
    face: String,
    avatarModifier: Modifier = Modifier,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
) {
    val colors = MiuixTheme.colorScheme
    val clock = LocalLivePulse.current
    DisposableEffect(clock) {
        clock?.attach()
        onDispose { clock?.detach() }
    }
    val interactionSource = remember { MutableInteractionSource() }
    val pressScale = rememberPressScale(interactionSource, pressedScale = 0.94f)
    val clickModifier = if (onLongClick != null) {
        Modifier.combinedClickable(
            interactionSource = interactionSource,
            indication = null,
            onClick = onClick,
            onLongClick = onLongClick,
        )
    } else {
        Modifier.clickable(interactionSource = interactionSource, indication = null, onClick = onClick)
    }
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .width(56.dp)
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
            }
            .then(clickModifier),
    ) {
        LiveAvatarPortrait(face = face, name = name, clock = clock, avatarModifier = avatarModifier)
        Text(
            text = name,
            color = colors.onBackgroundVariant,
            fontSize = 9.5.sp,
            lineHeight = 12.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .padding(top = 3.dp)
                .feedAvatarLabelFade(LocalFeedAvatarScrollProgress.current),
        )
    }
}

@Composable
private fun LiveAvatarPortrait(
    face: String,
    name: String,
    clock: LivePulseClock?,
    avatarModifier: Modifier,
) {
    val colors = MiuixTheme.colorScheme
    val tokens = LocalBdFunTokens.current
    val reducedMotion = LocalReducedMotion.current
    val ringColor = tokens.brandCore
    Box(
        Modifier.fillMaxWidth().height(46.dp).then(avatarModifier),
        contentAlignment = Alignment.Center,
    ) {
        if (!reducedMotion && clock != null) {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .graphicsLayer {
                        val progress = clock.pulse.floatValue
                        val scale = 1f + 0.55f * progress
                        scaleX = scale
                        scaleY = scale
                        alpha = (1f - progress).coerceIn(0f, 1f) * 0.7f
                    }
                    .border(1.dp, ringColor, CircleShape),
            )
        }
        AsyncImage(
            model = rememberImageRequest(face),
            contentDescription = name,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(46.dp)
                .clip(CircleShape)
                .background(colors.surfaceContainerHigh),
        )
        Box(
            modifier = Modifier
                .size(46.dp)
                .border(1.dp, ringColor, CircleShape),
        )
        LiveBadge()
    }
}

/** 头像底部的「直播中」胶囊：外描边跟随容器底色，内部左侧带白色呼吸脉冲圆点。 */
@Composable
internal fun androidx.compose.foundation.layout.BoxScope.LiveBadge() {
    val colors = MiuixTheme.colorScheme
    Box(
        modifier = Modifier
            .align(Alignment.BottomCenter)
            .offset(y = 2.dp)
            .clip(Capsule())
            .background(colors.surfaceContainer)
            .padding(1.5.dp),
    ) {
        LiveStatusPill(live = true, compact = true)
    }
}

/** 通用「直播中 / 直播结束」胶囊标签：直播态在文字左侧渲染白色呼吸圆点与向外扩散脉冲光环。 */
@Composable
internal fun LiveStatusPill(
    live: Boolean,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
) {
    val tokens = LocalBdFunTokens.current
    // 略微压深胶囊左侧的渐变亮部，提升哔哩粉等明亮品牌下白色呼吸圆点与「直」字在小字号时的清晰度。
    val liveStart = lerp(tokens.brandGradientEnd, tokens.brandGradientMid, 0.28f)
    val liveMid = tokens.brandGradientEnd
    val liveEnd = lerp(tokens.brandGradientEnd, Color.Black, 0.16f)
    val textColor = if (live) Color.White else tokens.neutrals.textSecondary
    val bgModifier = if (live) {
        Modifier.background(
            Brush.linearGradient(
                colors = listOf(liveStart, liveMid, liveEnd),
                start = Offset.Zero,
                end = Offset.Infinite,
            ),
        )
    } else {
        Modifier.background(tokens.neutrals.surfaceContainerHighest)
    }
    Row(
        modifier = modifier
            .clip(Capsule())
            .then(bgModifier)
            .padding(
                horizontal = if (compact) 5.dp else 9.dp,
                vertical = if (compact) 0.5.dp else 3.5.dp,
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(if (compact) 3.dp else 5.dp),
    ) {
        if (live) {
            LiveBreathingDot(
                color = textColor,
                dotSize = if (compact) 4.dp else 5.5.dp,
            )
        }
        Text(
            text = if (live) "直播中" else "直播结束",
            color = textColor,
            fontSize = if (compact) 8.5.sp else 11.sp,
            lineHeight = if (compact) 10.sp else 14.sp,
            fontWeight = if (live) FontWeight.Medium else FontWeight.Normal,
            maxLines = 1,
        )
    }
}

@Composable
private fun LiveBreathingDot(color: Color, dotSize: Dp) {
    val reducedMotion = LocalReducedMotion.current
    val windowFocused = LocalWindowInfo.current.isWindowFocused
    val sharedClock = LocalLivePulse.current
    val shouldPulse = !reducedMotion && windowFocused
    var localPhase by remember { mutableFloatStateOf(0f) }
    if (shouldPulse && sharedClock == null) {
        LaunchedEffect(Unit) {
            val start = System.nanoTime()
            while (true) {
                localPhase = ((System.nanoTime() - start) / 1_000_000f % 1800f) / 1800f
                delay(33)
            }
        }
    }
    val canvasSize = dotSize * 2.2f
    Canvas(modifier = Modifier.size(canvasSize)) {
        val coreRadius = dotSize.toPx() * 0.5f
        if (!shouldPulse) {
            drawCircle(color = color, radius = coreRadius)
            return@Canvas
        }
        val phase = (sharedClock?.pulse?.floatValue ?: localPhase).coerceIn(0f, 1f)
        val haloRadius = coreRadius * (1f + 1.35f * phase)
        val haloAlpha = (1f - phase).coerceIn(0f, 1f) * 0.72f
        if (haloAlpha > 0.01f) {
            drawCircle(color = color.copy(alpha = haloAlpha), radius = haloRadius)
        }
        val breathe = 0.80f + 0.20f * sin(PI * phase).toFloat().coerceAtLeast(0f)
        drawCircle(color = color.copy(alpha = breathe), radius = coreRadius)
    }
}

private class LivePulseClock {
    val pulse = mutableFloatStateOf(0f)
    var subscribers by mutableIntStateOf(0)
        private set

    fun attach() { subscribers++ }
    fun detach() { subscribers-- }
}

private val LocalLivePulse = compositionLocalOf<LivePulseClock?> { null }

/** 同一页共享时钟。减少动态效果、没有直播头像、窗口失焦或切页时不调度动画。 */
@Composable
internal fun LivePulseHost(active: Boolean, content: @Composable () -> Unit) {
    val clock = remember { LivePulseClock() }
    val visible = active && !LocalReducedMotion.current && LocalWindowInfo.current.isWindowFocused
    CompositionLocalProvider(LocalLivePulse provides if (visible) clock else null, content = content)
    if (visible && clock.subscribers > 0) {
        LaunchedEffect(clock) {
            val start = System.nanoTime()
            while (true) {
                clock.pulse.floatValue = ((System.nanoTime() - start) / 1_000_000f % 1800f) / 1800f
                delay(33)
            }
        }
    }
}

package com.aritxonly.bdfun.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.aritxonly.bdfun.design.contrastOnAccent
import com.kyant.shapes.Capsule
import kotlinx.coroutines.delay
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.platform.LocalWindowInfo
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 「正在直播」的 UP 头像。
 *
 * 和普通 UP 头像的区别：图片底部压一个「直播中」小胶囊（3dp 白描边，压在粉圈之上），
 * 外面套一圈和动态页"选中 UP"同款的粉圈，粉圈再定时复制一份向外扩散淡出（雷达波）。
 *
 * 扩散用 `delay` 手动推进：本项目基于 frame clock 的动画不会跑。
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
        // 和普通 UP 头像同宽（56dp），头像之间就是同一套 12dp 间距，不会显得被拉开。
        modifier = Modifier
            .width(56.dp)
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
            }
            .then(clickModifier),
    ) {
        // 和普通 UP 头像保持同一个 46dp 高度：名字才能和「全部动态 / 我 / 其它 UP」齐平。
        // 扩散圈放大后会溢出这个 Box，Box 不裁剪，所以雷达波照常可见。
        LiveAvatarPortrait(face = face, name = name, clock = clock, avatarModifier = avatarModifier)
        Text(
            text = name,
            color = colors.onBackgroundVariant,
            fontSize = 9.5.sp,
            lineHeight = 12.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            // 与普通头像同一套名称淡出（只有 UP 页顶栏会提供进度，别处为 null 即常显）。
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
    val ringColor = colors.primary
    Box(
        Modifier.fillMaxWidth().height(46.dp).then(avatarModifier),
        contentAlignment = Alignment.Center,
    ) {
        // 扩散脉冲圈：跟随当前主题主色。
        Box(
            modifier = Modifier
                .size(46.dp)
                .graphicsLayer {
                    val progress = clock?.pulse?.floatValue ?: 1f
                    val scale = 1f + 0.55f * progress
                    scaleX = scale
                    scaleY = scale
                    alpha = (1f - progress).coerceIn(0f, 1f) * 0.7f
                }
                .border(1.dp, ringColor, CircleShape),
        )
        AsyncImage(
            model = rememberImageRequest(face),
            contentDescription = name,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(46.dp)
                .clip(CircleShape)
                .background(colors.surfaceContainerHigh),
        )
        // 静态直播圈：与当前主题主色统一，深浅色均有清晰识别度。
        Box(
            modifier = Modifier
                .size(46.dp)
                .border(1.dp, ringColor, CircleShape),
        )
        // 「直播中」胶囊压在头像底边、脉冲圈之上。
        LiveBadge()
    }
}

/** 头像底部的「直播中」胶囊：外描边跟随容器底色，避免深色模式下发白刺眼。 */
@Composable
internal fun androidx.compose.foundation.layout.BoxScope.LiveBadge() {
    val colors = MiuixTheme.colorScheme
    val badgeBg = colors.primary
    Box(
        modifier = Modifier
            .align(Alignment.BottomCenter)
            // 压在头像下沿、名字上方；比上一版贴底，但不会碰到名字。
            .offset(y = 2.dp)
            .clip(Capsule())
            .background(colors.surfaceContainer)
            .padding(1.5.dp)
            .clip(Capsule())
            .background(badgeBg),
    ) {
        Box(Modifier.padding(horizontal = 5.dp)) {
            Text(
                text = "直播中",
                color = contrastOnAccent(badgeBg),
                fontSize = 8.5.sp,
                lineHeight = 10.sp,
                maxLines = 1,
            )
        }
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

/** 同一页共享时钟。没有直播头像、窗口失焦或切页时不调度动画。 */
@Composable
internal fun LivePulseHost(active: Boolean, content: @Composable () -> Unit) {
    val clock = remember { LivePulseClock() }
    val visible = active && LocalWindowInfo.current.isWindowFocused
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

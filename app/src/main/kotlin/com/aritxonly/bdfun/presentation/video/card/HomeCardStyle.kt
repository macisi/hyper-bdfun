package com.aritxonly.bdfun.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp
import com.aritxonly.bdfun.design.HyperCornerShape
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** 推荐流与复用卡片统一圆角源，保证卡片底板、封面顶角与一镜到底过渡半径一致。 */
internal val FeedCardCornerRadius = 14.dp
internal val FeedCardShape: Shape = HyperCornerShape(FeedCardCornerRadius)
internal val FeedCardTopCoverShape: Shape = HyperCornerShape(
    topStart = FeedCardCornerRadius,
    topEnd = FeedCardCornerRadius,
    bottomEnd = 0.dp,
    bottomStart = 0.dp,
)
internal val FeedCardStandaloneCoverShape: Shape = FeedCardShape

/** 封面底部柔和压暗层；跨视频卡与直播卡共用，避免滚动重组重建 Brush。 */
internal val CoverBottomScrim = Brush.verticalGradient(
    0f to Color.Transparent,
    0.45f to Color(0x4D000000),
    1f to Color(0xAD000000),
)

internal val TitleBlockHeight = 36.dp

/** 卡片统一发丝描边色：深浅色各自保留轻微边界对比。 */
@Composable
internal fun rememberFeedCardHairline(): Color {
    val isDark = MiuixTheme.colorScheme.background.luminance() < 0.5f
    return if (isDark) Color.White.copy(alpha = 0.07f) else Color.Black.copy(alpha = 0.045f)
}

/** 统一 HyperOS 4 物理按压缩放弹簧，供视频卡、直播卡与关注头像共用。 */
@Composable
internal fun rememberPressScale(
    interactionSource: MutableInteractionSource,
    pressedScale: Float = 0.972f,
    enabled: Boolean = true,
): Float {
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) pressedScale else 1f,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = 520f),
        label = "card_press_scale",
    )
    return scale
}

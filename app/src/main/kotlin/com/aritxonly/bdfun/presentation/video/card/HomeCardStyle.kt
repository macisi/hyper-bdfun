package com.aritxonly.bdfun.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp
import com.aritxonly.bdfun.design.AppearanceMode
import com.aritxonly.bdfun.design.HyperCornerShape
import com.aritxonly.bdfun.design.LocalBdFunTokens
import com.aritxonly.teakui.chrome.LocalReducedMotion
import com.aritxonly.teakui.chrome.TeakMotionTokens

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

/** 封面底部柔和压暗层；从当前主题语义材质令牌动态生成并缓存，跨视频卡与直播卡共用。 */
@Composable
internal fun rememberCoverBottomScrim(): Brush {
    val stops = LocalBdFunTokens.current.material.coverBottomScrim
    return remember(stops) {
        if (stops.size >= 3) {
            Brush.verticalGradient(
                0f to stops[0],
                0.48f to stops[1],
                1f to stops[2],
            )
        } else {
            Brush.verticalGradient(stops)
        }
    }
}

internal val TitleBlockHeight = 36.dp

/** 卡片统一发丝描边色：从当前主题语义中性边框色派生，深浅色各自保留轻微边界对比。 */
@Composable
internal fun rememberFeedCardHairline(): Color {
    val tokens = LocalBdFunTokens.current
    val alpha = if (tokens.appearance == AppearanceMode.Dark) 0.42f else 0.55f
    return tokens.neutrals.outline.copy(alpha = alpha)
}

/** 统一 HyperOS 4 物理按压缩放弹簧，供视频卡、直播卡与关注头像共用；低动态模式下直接停用缩放。 */
@Composable
internal fun rememberPressScale(
    interactionSource: MutableInteractionSource,
    pressedScale: Float = 0.972f,
    enabled: Boolean = true,
): Float {
    val reducedMotion = LocalReducedMotion.current
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled && !reducedMotion) pressedScale else 1f,
        animationSpec = TeakMotionTokens.resolveMicroSpec(reducedMotion),
        label = "card_press_scale",
    )
    return scale
}

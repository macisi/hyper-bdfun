package com.aritxonly.bdfun.presentation.common

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.layout
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.offset
import androidx.compose.ui.unit.sp
import com.aritxonly.bdfun.design.HyperCornerShape
import com.aritxonly.teakui.chrome.TeakLoadingIndicator
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** 让子组件突破外层列表左右内边距，全宽对齐屏幕边缘。 */
internal fun Modifier.fullBleedHorizontal(inset: Dp): Modifier = layout { measurable, constraints ->
    val insetPx = inset.roundToPx()
    val content = measurable.measure(constraints.offset(horizontal = insetPx * 2))
    layout(constraints.maxWidth, content.height) { content.placeRelative(-insetPx, 0) }
}

/** 骨架屏共享呼吸透明度动画：由外层单次持有，避免卡片级各自创建时钟。 */
@Composable
internal fun rememberSkeletonPulseAlpha(label: String): Float {
    val transition = rememberInfiniteTransition(label = label)
    val pulse by transition.animateFloat(
        initialValue = 0.45f,
        targetValue = 0.85f,
        animationSpec = infiniteRepeatable(
            animation = tween(900, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "${label}_alpha",
    )
    return pulse
}

/** 统一高对比度奖牌排名徽章：Top1 金、Top2 银、Top3 铜、4+ 半透明深灰。 */
@Composable
internal fun RankMedalBadge(rank: Int, modifier: Modifier = Modifier) {
    val bgColor = when (rank) {
        1 -> Color(0xFFE89B1E)
        2 -> Color(0xFF8E99A8)
        3 -> Color(0xFFC47B46)
        else -> Color(0xA6141418)
    }
    Box(
        modifier = modifier
            .clip(HyperCornerShape(6.dp))
            .background(bgColor)
            .padding(horizontal = 6.dp, vertical = 2.dp),
    ) {
        Text(
            text = rank.toString(),
            color = Color.White,
            style = TextStyle(
                fontSize = 10.5.sp,
                lineHeight = 12.sp,
                fontWeight = FontWeight.Bold,
                fontFeatureSettings = "tnum",
                platformStyle = PlatformTextStyle(includeFontPadding = false),
            ),
        )
    }
}

/** 统一橙色高亮描边标签：热门理由与榜单冲榜标签共用。 */
@Composable
internal fun AccentTagChip(text: String, modifier: Modifier = Modifier) {
    val isDark = MiuixTheme.colorScheme.background.luminance() < 0.5f
    val bg = if (isDark) Color(0x26FF8A3D) else Color(0x1AE86A17)
    val border = if (isDark) Color(0x4DFF8A3D) else Color(0x38E86A17)
    val textColor = if (isDark) Color(0xFFFFA05C) else Color(0xFFC8530A)
    Box(
        modifier = modifier
            .clip(HyperCornerShape(5.dp))
            .background(bg)
            .border(0.5.dp, border, HyperCornerShape(5.dp))
            .padding(horizontal = 5.dp, vertical = 1.5.dp),
    ) {
        Text(
            text = text,
            color = textColor,
            style = TextStyle(
                fontSize = 10.5.sp,
                lineHeight = 12.sp,
                fontWeight = FontWeight.Medium,
                platformStyle = PlatformTextStyle(includeFontPadding = false),
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** 统一分页底部状态栏：加载中直接使用 TeakLoadingIndicator 自带文案，错误可点击重试。 */
@Composable
internal fun PagingFeedFooter(
    loadingMore: Boolean,
    error: String?,
    end: Boolean,
    endText: String,
    onRetry: () -> Unit,
    minHeight: Dp = 56.dp,
    verticalPadding: Dp = 8.dp,
) {
    val colors = MiuixTheme.colorScheme
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = minHeight)
            .padding(vertical = verticalPadding)
            .then(if (error != null && !loadingMore) Modifier.clickable(onClick = onRetry) else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        if (loadingMore) {
            TeakLoadingIndicator(label = "正在加载更多…")
        } else {
            val label = when {
                error != null -> "$error · 点击重试"
                end -> endText
                else -> "上滑加载更多"
            }
            Text(label, color = colors.onBackgroundVariant, fontSize = 12.sp)
        }
    }
}

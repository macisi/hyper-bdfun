package com.aritxonly.bdfun.feature.home.presentation

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aritxonly.bdfun.feature.home.application.HomeFeedBanner
import com.aritxonly.bdfun.feature.home.application.HomeFeedBannerKind
import com.aritxonly.teakui.chrome.TeakGlass
import com.kyant.shapes.Capsule
import kotlinx.coroutines.delay
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Refresh
import top.yukonga.miuix.kmp.theme.MiuixTheme

private val BannerErrorColor = Color(0xFFE5484D)

@Composable
internal fun HomeFeedBanner(
    banner: HomeFeedBanner?,
    onApplyPendingFresh: () -> Unit,
    onDismiss: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    var retainedBanner by remember { mutableStateOf<HomeFeedBanner?>(null) }
    if (banner != null) retainedBanner = banner

    LaunchedEffect(banner?.id) {
        val active = banner ?: return@LaunchedEffect
        val durationMs = when (active.kind) {
            is HomeFeedBannerKind.Updated,
            is HomeFeedBannerKind.NoNewContent -> 1_600L
            is HomeFeedBannerKind.RefreshError -> 3_500L
            is HomeFeedBannerKind.PendingFresh -> null
        } ?: return@LaunchedEffect
        delay(durationMs)
        onDismiss(active.id)
    }

    AnimatedVisibility(
        visible = banner != null,
        modifier = modifier,
        enter = fadeIn(tween(180, easing = FastOutSlowInEasing)) +
            slideInVertically(
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = Spring.StiffnessMediumLow,
                ),
                initialOffsetY = { -it / 2 },
            ) +
            scaleIn(
                initialScale = 0.92f,
                animationSpec = tween(180, easing = FastOutSlowInEasing),
            ),
        exit = fadeOut(tween(160, easing = FastOutSlowInEasing)) +
            slideOutVertically(
                animationSpec = tween(160, easing = FastOutSlowInEasing),
                targetOffsetY = { -it / 2 },
            ) +
            scaleOut(
                targetScale = 0.94f,
                animationSpec = tween(160, easing = FastOutSlowInEasing),
            ),
    ) {
        val display = banner ?: retainedBanner ?: return@AnimatedVisibility
        val interactive = banner?.kind is HomeFeedBannerKind.PendingFresh
        HomeFeedBannerPill(
            kind = display.kind,
            onClick = if (interactive) onApplyPendingFresh else null,
        )
    }
}

@Composable
private fun HomeFeedBannerPill(
    kind: HomeFeedBannerKind,
    onClick: (() -> Unit)?,
) {
    val colors = MiuixTheme.colorScheme
    val textColor = when (kind) {
        is HomeFeedBannerKind.PendingFresh,
        is HomeFeedBannerKind.Updated -> colors.primary
        is HomeFeedBannerKind.NoNewContent -> colors.onBackgroundVariant
        is HomeFeedBannerKind.RefreshError -> BannerErrorColor
    }
    val label = when (kind) {
        is HomeFeedBannerKind.PendingFresh -> {
            if (kind.count > 0) "有 ${kind.count} 条新推荐 · 点击查看" else "有新推荐 · 点击查看"
        }
        is HomeFeedBannerKind.Updated -> {
            if (kind.count > 0) "已更新 ${kind.count} 条推荐" else "推荐已更新"
        }
        is HomeFeedBannerKind.NoNewContent -> "暂无更多新推荐"
        is HomeFeedBannerKind.RefreshError -> kind.message.ifBlank { "刷新失败，请稍后重试" }
    }
    TeakGlass(
        modifier = Modifier
            .heightIn(min = 34.dp)
            .widthIn(max = 320.dp),
        shape = Capsule(),
        onClick = onClick,
        elevation = 8.dp,
    ) {
        Row(
            modifier = Modifier
                .padding(horizontal = 16.dp, vertical = 7.dp)
                .align(Alignment.Center),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (kind is HomeFeedBannerKind.PendingFresh) {
                Icon(
                    imageVector = MiuixIcons.Regular.Refresh,
                    contentDescription = null,
                    modifier = Modifier.size(14.dp),
                    tint = textColor,
                )
            }
            Text(
                text = label,
                color = textColor,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

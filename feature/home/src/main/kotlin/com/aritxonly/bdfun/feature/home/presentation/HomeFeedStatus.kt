package com.aritxonly.bdfun.feature.home.presentation

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aritxonly.bdfun.design.HyperCornerShape
import com.aritxonly.teakui.chrome.TeakGlass
import com.kyant.shapes.Capsule
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
internal fun BoxScope.HomeFeedStatus(
    state: HomeFeedState,
    scope: kotlinx.coroutines.CoroutineScope,
    host: HomePresentationHost,
    topPadding: Dp = 70.dp,
    largeCards: Boolean = false,
    columnCount: Int = if (largeCards) 1 else 2,
) {
    val colors = MiuixTheme.colorScheme
    // 首屏无数据时展示匹配 1A 卡片几何的多列骨架屏，避免平板出现 2 列跳 3/4 列。
    if (state.loading && state.videos.isEmpty()) {
        HomeFeedSkeletonGrid(topPadding = topPadding, largeCards = largeCards, columnCount = columnCount)
        return
    }
    state.error?.let { message ->
        if (state.videos.isEmpty()) {
            Column(
                modifier = Modifier.align(Alignment.Center).padding(32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Text(text = message, color = colors.onBackgroundVariant, fontSize = 14.sp)
                Spacer(Modifier.height(10.dp))
                TeakGlass(
                    modifier = Modifier.height(34.dp),
                    shape = Capsule(),
                    onClick = { scope.launch { state.refresh() } },
                ) {
                    Text(
                        text = "重试",
                        color = colors.primary,
                        fontSize = 13.sp,
                        modifier = Modifier.padding(horizontal = 18.dp).align(Alignment.Center),
                    )
                }
            }
        }
    }
}

@Composable
private fun HomeFeedSkeletonGrid(topPadding: Dp, largeCards: Boolean, columnCount: Int) {
    val cols = columnCount.coerceAtLeast(1)
    val transition = rememberInfiniteTransition(label = "home_skeleton_pulse")
    val pulse by transition.animateFloat(
        initialValue = 0.45f,
        targetValue = 0.85f,
        animationSpec = infiniteRepeatable(
            animation = tween(900, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "home_skeleton_alpha",
    )
    LazyVerticalGrid(
        columns = GridCells.Fixed(cols),
        userScrollEnabled = false,
        contentPadding = PaddingValues(start = 10.dp, top = topPadding, end = 10.dp, bottom = 104.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        items((cols * 3).coerceAtLeast(if (largeCards) 4 else 6)) {
            HomeSkeletonCard(pulse)
        }
    }
}

@Composable
private fun HomeSkeletonCard(pulse: Float) {
    val colors = MiuixTheme.colorScheme
    val cardShape = HyperCornerShape(14.dp)
    val barShape = RoundedCornerShape(4.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(cardShape)
            .background(colors.surfaceContainer)
            .graphicsLayer { alpha = pulse },
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .background(colors.surfaceContainerHigh),
        )
        Column(modifier = Modifier.padding(start = 10.dp, end = 10.dp, top = 10.dp, bottom = 12.dp)) {
            Box(Modifier.fillMaxWidth(0.92f).height(13.dp).clip(barShape).background(colors.surfaceContainerHigh))
            Spacer(Modifier.height(6.dp))
            Box(Modifier.fillMaxWidth(0.62f).height(13.dp).clip(barShape).background(colors.surfaceContainerHigh))
            Spacer(Modifier.height(10.dp))
            Box(Modifier.fillMaxWidth(0.42f).height(10.dp).clip(barShape).background(colors.surfaceContainerHigh))
        }
    }
}

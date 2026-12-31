package com.aritxonly.bdfun.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.aritxonly.teakui.interaction.blockTouches

/**
 * 开屏：默认使用内置品牌图居中展示；用户自定义壁纸时优先用壁纸铺满。
 *
 * 退出沿用「第一次从开始页进入首页」那套系统过渡：logo 原地淡出，
 * 首页在下面直接显影，不做横向滑出，也不改变 logo 位置。
 */
@Composable
fun SplashWallpaper(
    uri: String,
    dark: Boolean = androidx.compose.foundation.isSystemInDarkTheme(),
    ready: Boolean,
) {
    val custom = uri.isNotBlank()
    var visible by remember(uri) { mutableStateOf(!ready) }
    val alpha by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = tween(if (custom) 320 else 220, easing = FastOutSlowInEasing),
        label = "splash-alpha",
    )
    LaunchedEffect(uri, ready) {
        if (ready) visible = false
    }
    if (alpha <= 0.01f && !visible) return
    // 开屏在 TeakTheme 之外组合，不能读 MiuixTheme（拿不到宿主深浅色），
    // 因此由 MainActivity 显式传入当前主题，避免深色模式仍闪白底。
    val background = if (dark) Color.Black else Color(0xFFF3F3F3)
    val titleColor = if (dark) Color(0xFFF5F5F5) else Color(0xFF141414)
    val sloganColor = if (dark) Color(0xFF8F8F8F) else Color(0xFF757575)
    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer { this.alpha = alpha }
            // 加载和淡出期间只展示开屏，不能让触摸落到尚未完成的首页。
            .blockTouches(true)
            .background(background),
        contentAlignment = Alignment.Center,
    ) {
        if (custom) {
            AsyncImage(
                model = rememberImageRequest(uri, crossfade = false),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Image(
                    painter = painterResource(com.aritxonly.bdfun.R.drawable.bdfun_splash),
                    contentDescription = "HyperBili",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.width(192.dp).aspectRatio(1536f / 1024f),
                )
                Spacer(Modifier.height(10.dp))
                Text("HyperBili", fontSize = 22.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.3).sp, color = titleColor)
                Spacer(Modifier.height(4.dp))
                Text("生于澎湃，回归视频", fontSize = 13.sp, letterSpacing = 1.2.sp, color = sloganColor)
            }
        }
    }
}

/*
 * AboutAppHeader layout adapted from Deadliner (MIT), Copyright (c) 2024 Aritx Zhou.
 * Source revision and complete license: docs/SETTINGS_DEADLINER_PROVENANCE.md.
 */
package com.aritxonly.bdfun.ui

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.rememberAsyncImagePainter
import coil3.request.ImageRequest
import com.aritxonly.bdfun.BuildConfig
import com.aritxonly.bdfun.R
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** 保留 Deadliner 252dp 身份区与版本层级；直接干净浮现 HyperBili 液态玻璃图标本体。 */
@Composable
internal fun SettingsAboutAppHeader(appName: String, onCheckUpdate: () -> Unit) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val logoWidthPx = with(density) { 196.dp.roundToPx() }
    val logoRequest = remember(context, logoWidthPx) {
        ImageRequest.Builder(context).data(R.drawable.bdfun_about)
            .size(logoWidthPx, (logoWidthPx * 997f / 1578f).toInt().coerceAtLeast(1)).build()
    }
    val logo = rememberAsyncImagePainter(logoRequest)
    val float = rememberInfiniteTransition(label = "about-logo-float")
    val offsetY by float.animateFloat(
        initialValue = -3f,
        targetValue = 3f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2200, easing = com.aritxonly.teakui.search.SineEaseInOut),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "about-logo-offset",
    )
    Column(
        Modifier.fillMaxWidth().heightIn(min = 252.dp)
            .clickable(role = Role.Button, onClickLabel = "检查更新", onClick = onCheckUpdate)
            .padding(top = 28.dp, bottom = 36.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Image(
            painter = logo,
            contentDescription = appName,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .width(196.dp)
                .aspectRatio(1578f / 997f)
                .graphicsLayer { translationY = offsetY.dp.toPx() },
        )
        Text("HyperBili", color = MiuixTheme.colorScheme.onBackground, fontSize = 24.sp, fontWeight = FontWeight.SemiBold)
        Text("生于澎湃，回归视频", color = MiuixTheme.colorScheme.onSurfaceVariantSummary, fontSize = 13.5.sp)
        Text(
            "v${BuildConfig.VERSION_NAME}",
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary.copy(alpha = 0.8f),
            fontSize = 12.5.sp,
            modifier = Modifier.padding(top = 2.dp),
        )
        Spacer(Modifier.height(10.dp))
    }
}

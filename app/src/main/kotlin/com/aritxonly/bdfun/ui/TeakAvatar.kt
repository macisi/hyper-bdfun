package com.aritxonly.bdfun.ui

import com.aritxonly.teakui.icons.AdaptiveTeakUIIcons.Companion.current as teakIcons
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** 顶部头像：圆形裁切 + 细圈；未登录给占位图标。 */
@Composable
fun TeakAvatar(
    faceUrl: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 36.dp,
) {
    val colors = MiuixTheme.colorScheme
    val isDark = MaterialTheme.colorScheme.onSurface.luminance() > 0.5f
    val surface = Modifier.clip(CircleShape).background(colors.surfaceContainer)
        .border(0.5.dp, if (isDark) Color(0x1FFFFFFF) else Color(0x12000000), CircleShape)
    Box(
        modifier = modifier
            .size(size)
            .then(surface)
            .clickable { onClick() },
        contentAlignment = Alignment.Center,
    ) {
        if (!faceUrl.isNullOrBlank()) {
            AsyncImage(
                model = rememberImageRequest(faceUrl),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Icon(
                imageVector = teakIcons.ContactsCircle,
                contentDescription = "未登录",
                tint = colors.onBackground.copy(alpha = 0.85f),
                modifier = Modifier.size(size * 0.58f),
            )
        }
    }
}

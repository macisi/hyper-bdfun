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
import com.aritxonly.teakui.material.GlassMaterialRecipe
import com.aritxonly.teakui.material.TeakGlassDefaults
import com.aritxonly.teakui.material.TeakGlassSurface
import com.aritxonly.teakui.systemMaterial
import top.yukonga.miuix.kmp.blur.Backdrop
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** 顶部头像：圆形裁切 + 悬浮玻璃占位，与中右浮岛材质对称。 */
@Composable
fun TeakAvatar(
    faceUrl: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 36.dp,
    recipe: GlassMaterialRecipe? = null,
    backdrop: Backdrop? = null,
) {
    val colors = MiuixTheme.colorScheme
    val isDark = MaterialTheme.colorScheme.onSurface.luminance() > 0.5f
    if (faceUrl.isNullOrBlank() && backdrop != null) {
        TeakGlassSurface(
            modifier = modifier.size(size).systemMaterial(),
            shape = CircleShape,
            neutralChrome = true,
            flatBackgroundAlpha = TeakGlassDefaults.flatBackgroundAlpha(),
            recipe = recipe,
            backdrop = backdrop,
        ) {
            Box(
                modifier = Modifier.fillMaxSize().background(neoFloatingGlassVeil(isDark)).clickable(onClick = onClick),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = teakIcons.ContactsCircle,
                    contentDescription = "未登录",
                    tint = colors.onBackground.copy(alpha = 0.85f),
                    modifier = Modifier.size(size * 0.58f),
                )
            }
        }
        return
    }
    val surface = Modifier.systemMaterial().clip(CircleShape).background(colors.surfaceContainer)
        .border(0.5.dp, if (isDark) Color(0x1FFFFFFF) else Color(0x12000000), CircleShape)
    Box(
        modifier = modifier.size(size).then(surface).clickable { onClick() },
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

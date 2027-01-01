package com.aritxonly.bdfun.ui

import com.aritxonly.teakui.teakContainerShape
import com.aritxonly.teakui.theme.TeakUiStyle

import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import com.aritxonly.bdfun.SpaceBanner
import com.aritxonly.bdfun.bitmapLuminance
import com.aritxonly.bdfun.core.model.user.UserProfile
import top.yukonga.miuix.kmp.theme.MiuixTheme
import com.aritxonly.bdfun.design.HyperCornerShape

@Composable
internal fun MineHero(
    profile: UserProfile?,
    navigation: MineNavigation,
    wide: Boolean = false,
    visibleInShell: Boolean = false,
    scrolled: Boolean = false,
) {
    val context = LocalContext.current
    val banner = remember(profile?.mid) { MineBannerStateHolder() }
    LaunchedEffect(banner, profile?.mid, profile?.banner, profile?.bannerFallbacks) {
        banner.load(context, profile, profile?.mid)
    }
    MineStatusBarContrastEffect(
        visibleInShell = visibleInShell,
        wide = wide,
        scrolled = scrolled,
        bannerBitmap = banner.bitmap,
    )
    val height = if (wide) 208.dp else 250.dp
    val shape: androidx.compose.ui.graphics.Shape =
        TeakUiStyle.design.cardShape(teakContainerShape(24.dp))
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val bannerAspect = maxWidth / height
        Box(Modifier.fillMaxWidth()) {
            Box(Modifier.fillMaxWidth().then(
                if (wide) Modifier.clip(HyperCornerShape(topStart = 24.dp, topEnd = 24.dp)) else Modifier,
            )) {
                // 头图只按图片自身比例裁切，不再套用收藏集装扮的裁切坐标：那套坐标是给竖长图用的，
                // 套到通栏头图上只会显示图片的一个角。
                val bannerLoading = banner.bitmap == null && !profile?.banner.isNullOrBlank()
                if (bannerLoading) {
                    // 头图还没回来：纯色底 + Miuix 默认加载动画，不再用扫光骨架。
                    Box(
                        Modifier.fillMaxWidth().aspectRatio(bannerAspect)
                            .background(MiuixTheme.colorScheme.surfaceContainerHigh),
                        contentAlignment = Alignment.Center,
                    ) {
                        MiuixLoadingRow(verticalPadding = 0.dp)
                    }
                } else {
                    SpaceBanner(banner.bitmap, aspect = bannerAspect)
                }
                Box(Modifier.fillMaxWidth().height(height).background(Brush.verticalGradient(
                    listOf(Color.Transparent, Color.Black.copy(alpha = 0.18f)))))
            }
            Box(Modifier.fillMaxWidth().padding(top = height - 30.dp)
                .padding(horizontal = if (wide) 0.dp else 14.dp)) {
                if (profile != null) MineProfileCard(profile, shape, navigation)
                else MineGuest(shape, navigation.onLogin)
            }
        }
    }
}

/** 像空间页一样按头图与滚动态同步状态栏图标明暗，避免顶遮罩与系统深浅文字冲突。 */
@Composable
private fun MineStatusBarContrastEffect(
    visibleInShell: Boolean,
    wide: Boolean,
    scrolled: Boolean,
    bannerBitmap: android.graphics.Bitmap?,
) {
    val activity = LocalActivity.current
    val pageDark = MiuixTheme.colorScheme.background.luminance() < 0.5f
    if (!visibleInShell || wide) return
    val bannerDark = bannerBitmap?.takeIf { !it.isRecycled }?.let { bitmapLuminance(it) < 0.5f } ?: pageDark
    val lightStatusBar = if (scrolled) !pageDark else !bannerDark
    SideEffect {
        activity?.setLightStatusBars(lightStatusBar)
    }
    DisposableEffect(activity, pageDark) {
        onDispose {
            activity?.setLightStatusBars(!pageDark)
        }
    }
}

private fun android.app.Activity.setLightStatusBars(light: Boolean) {
    WindowCompat.getInsetsController(window, window.decorView)
        .isAppearanceLightStatusBars = light
}

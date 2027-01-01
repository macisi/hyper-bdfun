package com.aritxonly.teakui.chrome

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.aritxonly.teakui.navigation.TeakFloatingTabBarDefaults
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 全 App 唯一的页面底部内容渐隐（首页悬浮底栏那一份）。
 *
 * 高度只由系统导航条、底栏高度和收尾留白决定，所有页面共用同一套数值；
 * 页面各自的显隐条件（竖屏、界面风格、全屏/画中画）和透明度仍由调用方决定。
 *
 * @param background 渐变终点色：与页面自身底色一致，否则底部会出现一条异色带。
 * @param lift 底栏抬起的高度（只有首页「底栏抬高」会传非 0）。
 * @param alignment 分栏页面贴到右侧时传入，配合 [fillWidth] = false 收窄宽度。
 */
@Composable
fun BoxScope.TeakPageBottomShade(
    modifier: Modifier = Modifier,
    alpha: () -> Float = { 1f },
    background: Color = MiuixTheme.colorScheme.background,
    lift: Dp = 0.dp,
    alignment: Alignment = Alignment.BottomCenter,
    fillWidth: Boolean = true,
) {
    val navigationBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val bottomSpacing = if (isWideFoldTopBar()) 0.dp else TeakChromeDefaults.BottomShadeSpacing
    val height = navigationBottom + bottomSpacing + lift +
        TeakFloatingTabBarDefaults.CurrentHeight + TeakChromeDefaults.BottomShadeTail
    Box(
        modifier
            .align(alignment)
            .then(if (fillWidth) Modifier.fillMaxWidth() else Modifier)
            .height(height)
            // 透明度在绘制阶段读取：跟手滑动/控件显隐时不触发重组。
            .graphicsLayer { this.alpha = alpha().coerceIn(0f, 1f) }
            .background(
                Brush.verticalGradient(
                    0f to background.copy(alpha = 0f),
                    0.28f to background.copy(alpha = 0.36f),
                    0.58f to background.copy(alpha = 0.80f),
                    0.85f to background.copy(alpha = 0.96f),
                    1f to background.copy(alpha = 1f),
                ),
            ),
    )
}

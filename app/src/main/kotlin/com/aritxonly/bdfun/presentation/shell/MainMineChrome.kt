package com.aritxonly.bdfun

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.DisposableEffect
import com.aritxonly.bdfun.ui.FloatingStatusBarChrome
import com.aritxonly.bdfun.ui.findHostActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import com.aritxonly.bdfun.ui.MineTopAppBar

/** 纯净悬浮顶栏与按钮均位于采样树外；宽屏设置入口属于不采样的资料栏。 */
@Composable
internal fun BoxScope.MainMineChrome(shell: MainShellState, pageFloat: () -> Float) {
    val widthDp = LocalWindowInfo.current.containerSize.width / LocalDensity.current.density
    val visible by remember(pageFloat) {
        androidx.compose.runtime.derivedStateOf { pageFloat() > 1.01f }
    }
    val context = LocalContext.current
    if (visible) DisposableEffect(context) {
        val window = context.findHostActivity()?.window
        val previous = window?.isStatusBarContrastEnforced
        // 主窗口已由 enableEdgeToEdge 铺满；只在我的页去掉系统额外蒙层。
        window?.isStatusBarContrastEnforced = false
        onDispose { if (previous != null) window?.isStatusBarContrastEnforced = previous }
    }
    FloatingStatusBarChrome(
        scrollProgress = shell.chrome.mine.materialProgress,
        modifier = Modifier
            .align(Alignment.TopCenter)
            .placeVisibleChrome { visible }
            .graphicsLayer {
                val page = pageFloat()
                translationX = (2f - page) * size.width
                alpha = (page - 1f).coerceIn(0f, 1f)
            },
    ) {
        MineTopAppBar(showSettings = widthDp < 600f) { navigateToSettings(context) }
    }
}

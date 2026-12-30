package com.aritxonly.bdfun

import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aritxonly.teakui.LocalTeakThemeMode
import com.aritxonly.teakui.ThemeMode
import com.aritxonly.teakui.icons.AdaptiveTeakUIIcons
import com.aritxonly.teakui.icons.AppGlyph

/** 相同底色、字号和布局用于观察轮廓本身；真实页面截图由同一套设备测试另外采集。 */
internal fun showAdaptiveIconComparison(activity: SettingsActivity) {
    activity.setContent {
        val ink = Color(0xFF202124)
        Column(Modifier.fillMaxSize().background(Color.White).statusBarsPadding().padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)) {
            for ((mode, name) in listOf(ThemeMode.Hyper to "Hyper")) {
                CompositionLocalProvider(LocalTeakThemeMode provides mode) {
                    val icons = AdaptiveTeakUIIcons.current
                    Text(name, color = ink, fontSize = 16.sp)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        for (symbol in listOf(icons.Back, icons.Search, icons.More, icons.Settings, icons.Messages))
                            AppGlyph(symbol, ink, size = 24.dp)
                        AppGlyph(icons.drawables.ThumbsUp, ink, size = 24.dp)
                        AppGlyph(icons.drawables.ThumbsUpFilled, ink, size = 24.dp)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        for (icon in listOf(
                            icons.drawables.Award,
                            icons.drawables.MonitorPlay,
                            icons.drawables.FilePlay,
                            icons.drawables.UserRoundPlus,
                        )) {
                            AppGlyph(icon, ink, size = 24.dp)
                        }
                    }
                }
            }
        }
    }
}

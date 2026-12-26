package com.aritxonly.bdfun.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.aritxonly.bdfun.design.HyperCornerShape
import com.aritxonly.bdfun.feature.settings.application.*
import java.util.Locale
import kotlin.math.roundToInt

@Composable
internal fun DanmakuPanelSliders(runtime: DanmakuPanelRuntime) {
    val slidersBody: @Composable ColumnScope.() -> Unit = {
        DanmakuSliderItems(runtime)
    }
    if (runtime.showTitle) {
        DmGroup(title = "弹幕设置", content = slidersBody)
    } else {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(LocalDanmakuPanelPalette.current.card, HyperCornerShape(16.dp))
                .padding(horizontal = 12.dp, vertical = 10.dp),
            content = slidersBody,
        )
    }
}

@Composable
private fun DanmakuSliderItems(runtime: DanmakuPanelRuntime) {
    val settings = runtime.settings
    val onInteract = runtime.onInteract
    val fullscreen = runtime.fullscreen
    val live = runtime.liveMode
    val fontScale = if (live) {
        if (fullscreen) settings.liveDanmakuScaleFullscreen else settings.liveDanmakuScaleInline
    } else if (fullscreen) settings.danmakuScaleFullscreen else settings.danmakuScaleInline
    val speedLabels = listOf("极慢", "较慢", "适中", "较快", "极快")
    val speedPosition = danmakuSpeedPosition(settings.danmakuSpeedPref)
    DmSliderRow(
        label = "显示区域", showTicks = true,
        valueText = if (settings.danmakuArea == 0f) "1 行" else "${(settings.danmakuArea * 100).roundToInt().coerceAtLeast(1)}%",
        value = settings.danmakuArea, range = 0f..1f,
        onChangeStart = onInteract, snapOnRelease = ::snapDanmakuArea,
    ) { settings.danmakuArea = it }
    DmSliderRow(
        label = "不透明度", valueText = "${(settings.danmakuOpacity * 100).roundToInt()}%",
        value = settings.danmakuOpacity, range = 0.2f..1f, onChangeStart = onInteract,
    ) { settings.danmakuOpacity = it }
    DmSliderRow(
        label = "字体大小", valueText = "${(fontScale * 100).roundToInt()}%",
        value = fontScale, range = 0.6f..2f, onChangeStart = onInteract,
    ) { updateDanmakuFontScale(settings, live, fullscreen, it) }
    DmSliderRow(
        label = "弹幕速度", labels = speedLabels,
        valueText = speedLabels[(speedPosition * speedLabels.lastIndex).roundToInt()],
        value = speedPosition, range = 0f..1f, onChangeStart = onInteract,
    ) { settings.danmakuSpeedPref = danmakuSpeedAt(it) }
    DmSliderRow(
        label = "描边大小", valueText = String.format(Locale.US, "%.1f", settings.danmakuStroke),
        value = settings.danmakuStroke, range = 0f..4f, onChangeStart = onInteract,
    ) { settings.danmakuStroke = it }
    DmSwitchRow(
        title = "120Hz 自适应高刷弹幕",
        description = "跟随屏幕刷新率渲染；关闭后限制 60 帧并联动 LTPO 降帧",
        checked = !settings.danmakuLowRefresh,
        onInteract = onInteract,
    ) { settings.danmakuLowRefresh = !it }
    Spacer(Modifier.height(4.dp))
}

private fun updateDanmakuFontScale(
    settings: com.aritxonly.bdfun.feature.settings.presentation.SettingsBindings,
    live: Boolean,
    fullscreen: Boolean,
    value: Float,
) {
    if (live) {
        if (fullscreen) settings.liveDanmakuScaleFullscreen = value else settings.liveDanmakuScaleInline = value
    } else if (fullscreen) {
        settings.danmakuScaleFullscreen = value
    } else {
        settings.danmakuScaleInline = value
    }
}

package com.aritxonly.bdfun.ui

import com.aritxonly.teakui.icons.AdaptiveTeakUIIcons.Companion.current as teakIcons
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.aritxonly.teakui.icons.AppGlyph
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.AiSummary
import top.yukonga.miuix.kmp.icon.symbol.Hide
import top.yukonga.miuix.kmp.icon.symbol.Show

@Composable
fun MorePanel(
    info: FullscreenPlayerInfo,
    playback: FullscreenPlaybackState,
    actions: FullscreenActions,
    onClose: () -> Unit,
    accentColor: Color,
) {

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
    ) {
        PanelHeader("更多", onClose)
        Spacer(Modifier.height(14.dp))
        FullscreenMoreQuickActions(actions, onClose)
        Spacer(Modifier.height(14.dp))
        FullscreenMoreSettings(playback, actions, accentColor, onClose)
        Spacer(Modifier.height(10.dp))
    }
}


@Composable
private fun FullscreenMoreQuickActions(actions: FullscreenActions, onClose: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        QuickAction("听视频", Modifier.weight(1f), { HeadphoneGlyph() }) {
            // 和半屏的听视频按钮一致：进入听视频时顺便打开后台播放。
            actions.onBackgroundPlayChanged(true)
            actions.onAudioOnlyChanged(true)
            onClose()
        }
        QuickAction("稍后再看", Modifier.weight(1f), { androidx.compose.material3.Icon(teakIcons.SearchDevice, null, Modifier.size(24.dp), tint = Color.White) }) {
            actions.onAddWatchLater()
            onClose()
        }
        QuickAction("小窗播放", Modifier.weight(1f), { PipGlyph() }) {
            actions.onPictureInPicture()
            onClose()
        }
        QuickAction("投屏", Modifier.weight(1f), { CastGlyph() }) {
            actions.onCast()
            onClose()
        }
    }
}

@Composable
private fun FullscreenMoreSettings(
    playback: FullscreenPlaybackState,
    actions: FullscreenActions,
    accentColor: Color,
    onClose: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        LocalPortraitMode.current?.takeIf { it.active }?.let { mode ->
            PortraitClearScreenRow(mode, accentColor)
        }
        MoreIconSwitchRow("自动连播", playback.autoPlayNext, accentColor, { AutoPlayNextGlyph() }) {
            actions.onAutoPlayNextChanged(!playback.autoPlayNext)
        }
        MoreLoopRow(playback.loopMode, accentColor) { actions.onLoopModeChanged(it) }
        MoreIconSwitchRow("镜像翻转", playback.mirror, accentColor, { MirrorGlyph() }) {
            actions.onMirrorChanged(!playback.mirror)
        }
        MoreIconSwitchRow("后台听视频", playback.backgroundPlay, accentColor, { BackgroundListenGlyph() }) {
            actions.onBackgroundPlayChanged(!playback.backgroundPlay)
        }
        MoreIconChoiceRow("定时关闭", playback.listenUi.sleepTimer.summaryLabel(), { TimerGlyph() }) {
            playback.listenUi.onSleepTimerSheetOpenChanged(true)
        }
        MoreIconChoiceRow("画面尺寸", when (playback.resizeMode) { 1 -> "填充"; 2 -> "裁剪"; else -> "适应" }, { ResizeGlyph() }) {
            actions.onResizeModeChanged((playback.resizeMode + 1) % 3)
        }
        MoreIconChoiceRow("色觉辅助", when (playback.colorAssist) { 1 -> "灰度"; 2 -> "高对比"; else -> "不开启" }, { ColorAssistGlyph() }) {
            actions.onColorAssistChanged((playback.colorAssist + 1) % 3)
        }
        MoreIconSwitchRow("详细统计信息", playback.statsVisible, accentColor, { StatsGlyph() }) {
            actions.onStatsVisibleChanged(!playback.statsVisible)
        }
        LocalOpenAiSummary.current?.let { openAiSummary ->
            MoreIconChoiceRow("AI 总结", "", { AppGlyph(MiuixIcons.Symbol.AiSummary, Color.White, size = 22.dp) }) {
                onClose()
                openAiSummary()
            }
        }
    }
}

@Composable
private fun PortraitClearScreenRow(mode: PortraitMode, accentColor: Color) {
    MoreIconSwitchRow(
        label = "清屏",
        accentColor = accentColor,
        checked = mode.clearScreen.active,
        glyph = {
            // 未清屏时给出「隐藏」提示，已清屏时给出「显示」提示。
            AppGlyph(
                if (mode.clearScreen.active) MiuixIcons.Symbol.Show else MiuixIcons.Symbol.Hide,
                Color.White,
                size = 24.dp,
            )
        },
    ) { mode.clearScreen.toggle() }
}

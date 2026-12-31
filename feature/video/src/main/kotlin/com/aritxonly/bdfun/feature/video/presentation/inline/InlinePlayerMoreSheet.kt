package com.aritxonly.bdfun.ui

import com.aritxonly.bdfun.design.HyperActionSheet

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.aritxonly.teakui.icons.AdaptiveTeakUIIcons.Companion.current as teakIcons
import com.aritxonly.teakui.icons.AppGlyph
import com.aritxonly.teakui.icons.LucideIcons
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
fun HalfScreenMoreSheet(
    visible: Boolean, onDismiss: () -> Unit,
    state: HalfMoreState, quick: HalfMoreQuickActions, settings: HalfMoreSettingsActions,
    accentColor: androidx.compose.ui.graphics.Color,
    quality: VideoQualitySelection,
    onQualitySelected: (Int) -> Unit,
    /** 播放器下边界给出的高度上限：面板不能盖住半屏画面。 */
    maxBodyHeight: androidx.compose.ui.unit.Dp? = null,
    /** 弹层完全收起后的回调，例如进入小窗需要等浮层消失再触发。 */
    onDismissFinished: (() -> Unit)? = null,
    subtitlePicker: HalfMoreSubtitlePicker? = null,
) {

    var pendingQuality by remember { mutableStateOf(false) }
    var qualityOpen by remember { mutableStateOf(false) }
    var pendingSubtitle by remember { mutableStateOf(false) }
    var subtitleOpen by remember { mutableStateOf(false) }
    val now = System.currentTimeMillis()
    val timerMinutes = if (state.sleepAtMs > now) {
        ((state.sleepAtMs - now + 59_999L) / 60_000L).toInt()
    } else {
        0
    }
    HyperActionSheet(
        visible = visible,
        onDismiss = onDismiss,
        title = "更多",
        maxBodyHeight = maxBodyHeight,
        onDismissFinished = {
            if (pendingQuality) {
                pendingQuality = false
                qualityOpen = true
            }
            if (pendingSubtitle) {
                pendingSubtitle = false
                subtitleOpen = true
            }
            onDismissFinished?.invoke()
        },
    ) {
        Column(
            // HyperActionSheet 的内容本身已是可滚动的，这里不能再套一层 verticalScroll：
            // 内层滚动会拿到无限高约束，直接抛 IllegalStateException。
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(bottom = 12.dp),
        ) {
            HalfMoreQuickRow(onDismiss, quick)
            Spacer(Modifier.height(6.dp))
            val colors = MiuixTheme.colorScheme
            HalfMoreChoiceRow(
                label = "画质",
                value = quality.selectedLabel,
                glyph = { AppGlyph(LucideIcons.MonitorPlay, colors.onBackground, size = 22.dp) },
            ) {
                pendingQuality = true
                onDismiss()
            }
            HalfMorePlaybackSettings(state, settings, timerMinutes, accentColor)
            HalfMoreExtraSettings(
                state = state,
                settings = settings,
                accentColor = accentColor,
                onOpenSubtitlePicker = if (subtitlePicker != null && subtitlePicker.tracks.isNotEmpty()) {
                    {
                        pendingSubtitle = true
                        onDismiss()
                    }
                } else null,
            )
        }
    }
    HalfMoreOptionPickers(
        qualityOpen = qualityOpen, onQualityDismiss = { qualityOpen = false },
        quality = quality, onQualitySelected = onQualitySelected,
        subtitleOpen = subtitleOpen, onSubtitleDismiss = { subtitleOpen = false },
        subtitlePicker = subtitlePicker, accentColor = accentColor, maxBodyHeight = maxBodyHeight,
    )
}

@Composable
private fun HalfMoreOptionPickers(
    qualityOpen: Boolean, onQualityDismiss: () -> Unit,
    quality: VideoQualitySelection, onQualitySelected: (Int) -> Unit,
    subtitleOpen: Boolean, onSubtitleDismiss: () -> Unit,
    subtitlePicker: HalfMoreSubtitlePicker?, accentColor: androidx.compose.ui.graphics.Color,
    maxBodyHeight: androidx.compose.ui.unit.Dp?,
) {
    HyperActionSheet(visible = qualityOpen, onDismiss = onQualityDismiss, title = "画质", maxBodyHeight = maxBodyHeight) {
        val colors = MiuixTheme.colorScheme
        VideoQualityRows(quality, colors.onSurface, colors.primary) { onQualitySelected(it); onQualityDismiss() }
    }
    if (subtitlePicker != null) {
        HyperActionSheet(visible = subtitleOpen, onDismiss = onSubtitleDismiss, title = "字幕", maxBodyHeight = maxBodyHeight) {
            val colors = MiuixTheme.colorScheme
            val onPipChanged = subtitlePicker.onPipSubtitlesChanged
            if (onPipChanged != null) {
                Box(modifier = Modifier.fillMaxWidth().padding(horizontal = 22.dp)) {
                    HalfMoreSwitchRow(
                        label = "画中画显示字幕",
                        checked = subtitlePicker.pipSubtitles,
                        accentColor = accentColor,
                        glyph = { PipGlyphSmall(colors.onBackground) },
                        onToggle = { onPipChanged(!subtitlePicker.pipSubtitles) },
                    )
                }
            }
            HalfMoreSubtitleRows(subtitlePicker.tracks, subtitlePicker.selected, colors.onSurface, accentColor) {
                subtitlePicker.onSelect(it); onSubtitleDismiss()
            }
        }
    }
}

data class HalfMoreSubtitlePicker(
    val tracks: List<com.aritxonly.bdfun.core.model.video.SubtitleTrack>,
    val selected: com.aritxonly.bdfun.core.model.video.SubtitleTrack?,
    val onSelect: (com.aritxonly.bdfun.core.model.video.SubtitleTrack?) -> Unit,
    val pipSubtitles: Boolean = true,
    val onPipSubtitlesChanged: ((Boolean) -> Unit)? = null,
)

@Composable
private fun HalfMoreQuickRow(onDismiss: () -> Unit, quick: HalfMoreQuickActions) {
    val colors = MiuixTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        HalfQuickAction("不感兴趣", colors.onBackground) {
            quick.onDislike()
            onDismiss()
        }
        HalfQuickAction("稍后再看", colors.onBackground) {
            quick.onWatchLater()
            onDismiss()
        }
        HalfQuickAction("缓存", colors.onBackground) {
            quick.onCache()
            onDismiss()
        }
        HalfQuickAction("小窗播放", colors.onBackground) {
            quick.onPictureInPicture()
            onDismiss()
        }
        HalfQuickAction("投屏", colors.onBackground) {
            quick.onCast()
            onDismiss()
        }
    }
}

@Composable
private fun HalfMorePlaybackSettings(state: HalfMoreState, settings: HalfMoreSettingsActions, timerMinutes: Int, accentColor: androidx.compose.ui.graphics.Color) {
    val colors = MiuixTheme.colorScheme
    HalfSpeedRow(
        speed = state.speed,
        accentColor = accentColor,
        onSelect = settings.onSpeed,
    )
    HalfMoreSwitchRow(
        accentColor = accentColor,
        label = "自动连播",
        checked = state.autoPlayNext,
        glyph = { AutoPlayNextGlyph(colors.onBackground) },
        onToggle = settings.onAutoPlayNext,
    )
    HalfLoopRow(loopMode = state.loopMode, onSelect = settings.onLoopMode, accentColor = accentColor)
    HalfMoreChoiceRow(
        label = "定时关闭",
        value = state.sleepTimerSummary.takeIf { it.isNotBlank() && it != "不开启" }
            ?: if (timerMinutes > 0) "${timerMinutes}分钟" else "不开启",
        glyph = { TimerGlyph(colors.onBackground) },
    ) {
        settings.onOpenSleepTimer()
    }
}

@Composable
private fun HalfMoreExtraSettings(
    state: HalfMoreState, settings: HalfMoreSettingsActions,
    accentColor: androidx.compose.ui.graphics.Color,
    onOpenSubtitlePicker: (() -> Unit)? = null,
) {
    val colors = MiuixTheme.colorScheme
    HalfMoreSwitchRow(
        accentColor = accentColor,
        label = "后台听视频",
        checked = state.backgroundPlay,
        glyph = { BackgroundListenGlyph(colors.onBackground) },
        onToggle = settings.onBackgroundPlay,
    )
    if (onOpenSubtitlePicker != null) {
        HalfMoreChoiceRow(
            label = "字幕",
            value = state.subtitleLabel.ifBlank { if (state.subtitlesOn) "已开启" else "已关闭" },
            glyph = { SubtitleGlyph(colors.onBackground) },
            onClick = onOpenSubtitlePicker,
        )
    } else {
        HalfMoreSwitchRow(
            accentColor = accentColor,
            label = "字幕",
            checked = state.subtitlesOn,
            glyph = { SubtitleGlyph(colors.onBackground) },
            onToggle = settings.onSubtitlesToggle,
        )
    }
    HalfMoreChoiceRow(
        label = "弹幕设置",
        value = "",
        glyph = { DanmakuSettingGlyph(colors.onBackground) },
    ) {
        // 叠一层新的 sheet，「更多」先留在下面，关掉弹幕设置就回到这里。
        settings.onDanmakuSettings()
    }
    HalfMoreChoiceRow(
        label = "CDN 设置",
        value = "",
        glyph = { CdnSettingGlyph(colors.onBackground) },
    ) {
        // 只有点进来才会创建选择器并测速；「更多」展开时完全不发网络请求。
        settings.onCdnSettings()
    }
    HalfMoreSwitchRow(
        accentColor = accentColor,
        label = "镜像翻转",
        checked = state.mirror,
        glyph = { MirrorGlyph(colors.onBackground) },
        onToggle = settings.onMirror,
    )
    HalfMoreSwitchRow(
        accentColor = accentColor,
        label = "详细统计信息",
        checked = state.statsVisible,
        glyph = { StatsGlyph(colors.onBackground) },
        onToggle = settings.onStatsToggle,
    )
}

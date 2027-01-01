package com.aritxonly.bdfun.presentation.localvideo

import android.content.res.Configuration
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aritxonly.bdfun.core.domain.LOCAL_VIDEO_SPEED_OPTIONS
import com.aritxonly.bdfun.core.domain.formatLocalSpeedLabel
import com.aritxonly.bdfun.feature.localvideo.application.LocalPlayerPanel
import com.aritxonly.bdfun.playback.LocalTrackOption
import com.aritxonly.bdfun.playback.LocalVideoPlaybackState
import com.aritxonly.bdfun.ui.CastGlyphSmall
import com.aritxonly.bdfun.ui.PipGlyphSmall
import com.aritxonly.teakui.icons.AdaptiveTeakUIIcons.Companion.current as teakIcons
import com.aritxonly.teakui.icons.AppGlyph
import com.kyant.shapes.Capsule
import kotlin.math.abs

@Composable
private fun localSheetAccent(): Color = localOverlayAccent()

internal class LocalTrackActions(
    val onSelectAudio: (LocalTrackOption) -> Unit,
    val onSelectSubtitle: (LocalTrackOption) -> Unit,
    val onDisableSubtitles: () -> Unit,
    val onPickSubtitle: () -> Unit,
)

internal data class LocalPipSubtitlesConfig(
    val enabled: Boolean = true,
    val onEnabledChanged: (Boolean) -> Unit = {},
)

internal class LocalPanelActions(
    val onDismiss: () -> Unit,
    val onOpenPanel: (LocalPlayerPanel) -> Unit,
    val onPickVideo: () -> Unit,
    val onEnterPip: () -> Unit,
    val onOpenCast: () -> Unit,
    val onToggleMirror: () -> Unit,
    val onCycleResize: () -> Unit,
    val onToggleLoop: () -> Unit,
    val onSelectSpeed: (Float) -> Unit,
    val tracks: LocalTrackActions,
    val pipSubtitles: LocalPipSubtitlesConfig = LocalPipSubtitlesConfig(),
)

@Composable
internal fun BoxScope.LocalVideoOptionsSheet(
    panel: LocalPlayerPanel,
    state: LocalVideoPlaybackState,
    actions: LocalPanelActions,
) {
    val visible = panel != LocalPlayerPanel.None
    val landscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    AnimatedVisibility(visible, enter = fadeIn(), exit = fadeOut(), modifier = Modifier.matchParentSize()) {
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.42f)).clickable(onClick = actions.onDismiss))
    }
    val enter = if (landscape) slideInHorizontally(initialOffsetX = { it }) + fadeIn()
    else slideInVertically(initialOffsetY = { it }) + fadeIn()
    val exit = if (landscape) slideOutHorizontally(targetOffsetX = { it }) + fadeOut()
    else slideOutVertically(targetOffsetY = { it }) + fadeOut()
    AnimatedVisibility(
        visible = visible,
        enter = enter,
        exit = exit,
        modifier = Modifier.align(if (landscape) Alignment.CenterEnd else Alignment.BottomCenter),
    ) {
        val sheetMod = if (landscape) {
            Modifier.fillMaxHeight().widthIn(min = 280.dp, max = 340.dp)
                .background(Color(0xE816161A)).statusBarsPadding().navigationBarsPadding()
        } else {
            Modifier.fillMaxWidth().heightIn(max = 420.dp)
                .clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
                .background(Color(0xF018181C)).navigationBarsPadding()
        }
        Column(
            modifier = sheetMod.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            when (panel) {
                LocalPlayerPanel.More -> MorePanelContent(state, actions)
                LocalPlayerPanel.Speed -> SpeedPanelContent(state, actions)
                LocalPlayerPanel.Subtitles -> SubtitlesPanelContent(state, actions)
                LocalPlayerPanel.Audio -> AudioPanelContent(state, actions)
                LocalPlayerPanel.None -> Unit
            }
        }
    }
}

@Composable
private fun MorePanelContent(state: LocalVideoPlaybackState, actions: LocalPanelActions) {
    PanelTitle("更多", actions.onDismiss)
    val accent = localSheetAccent()
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        QuickTile("换视频", Modifier.weight(1f), onClick = { actions.onDismiss(); actions.onPickVideo() }) {
            Icon(teakIcons.Folder, null, Modifier.size(22.dp), Color.White)
        }
        QuickTile("小窗播放", Modifier.weight(1f), onClick = { actions.onDismiss(); actions.onEnterPip() }) {
            PipGlyphSmall(Color.White, sizeDp = 22.dp)
        }
        QuickTile("投屏", Modifier.weight(1f), onClick = { actions.onDismiss(); actions.onOpenCast() }) {
            CastGlyphSmall(Color.White, sizeDp = 22.dp)
        }
        QuickTile("镜像翻转", Modifier.weight(1f), active = state.mirrored, onClick = actions.onToggleMirror) {
            AppGlyph(teakIcons.drawables.MirrorRectangular, if (state.mirrored) accent else Color.White, size = 22.dp)
        }
    }
    Spacer(Modifier.height(4.dp))
    SettingRow("画面尺寸", state.resizeMode.label, onClick = actions.onCycleResize)
    SettingRow("单集循环", if (state.loopSingle) "开启" else "关闭", highlight = state.loopSingle, onClick = actions.onToggleLoop)
    SettingRow("字幕", if (state.subtitlesDisabled) "已关闭" else state.externalSubtitleName ?: "自动", onClick = { actions.onOpenPanel(LocalPlayerPanel.Subtitles) })
    if (state.audioTracks.size > 1) {
        val currentAudio = state.audioTracks.firstOrNull { it.selected }?.label ?: "默认"
        SettingRow("音轨", currentAudio, onClick = { actions.onOpenPanel(LocalPlayerPanel.Audio) })
    }
    if (state.videoWidth > 0 && state.videoHeight > 0) {
        val fpsText = if (state.videoFrameRate > 0f) " · %.0f fps".format(state.videoFrameRate) else ""
        SettingRow("视频信息", "${state.videoWidth}×${state.videoHeight}$fpsText", onClick = {})
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SpeedPanelContent(state: LocalVideoPlaybackState, actions: LocalPanelActions) {
    PanelTitle("播放倍速", actions.onDismiss)
    val accent = localSheetAccent()
    val onAccent = com.aritxonly.bdfun.design.contrastOnAccent(accent)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        LOCAL_VIDEO_SPEED_OPTIONS.forEach { option ->
            val selected = abs(state.speed - option) < 0.01f
            Box(
                modifier = Modifier
                    .clip(Capsule())
                    .background(if (selected) accent else Color.White.copy(alpha = 0.14f))
                    .clickable { actions.onSelectSpeed(option); actions.onDismiss() }
                    .padding(horizontal = 14.dp, vertical = 8.dp),
            ) {
                Text(formatLocalSpeedLabel(option), color = if (selected) onAccent else Color.White, fontSize = 13.sp, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal)
            }
        }
    }
}

@Composable
private fun SubtitlesPanelContent(state: LocalVideoPlaybackState, actions: LocalPanelActions) {
    PanelTitle("字幕", actions.onDismiss)
    SettingRow(
        label = "画中画显示字幕",
        value = if (actions.pipSubtitles.enabled) "开启" else "关闭",
        highlight = actions.pipSubtitles.enabled,
        onClick = { actions.pipSubtitles.onEnabledChanged(!actions.pipSubtitles.enabled) },
    )
    TrackRow("关闭字幕", state.subtitlesDisabled) { actions.tracks.onDisableSubtitles(); actions.onDismiss() }
    state.subtitleTracks.forEach { track ->
        TrackRow(track.label, !state.subtitlesDisabled && track.selected) {
            actions.tracks.onSelectSubtitle(track)
            actions.onDismiss()
        }
    }
    val pickLabel = state.externalSubtitleName?.let { "已加载：$it（点击更换）" } ?: "加载本地字幕 (.srt / .vtt / .ass)"
    TrackRow(pickLabel, false, highlight = true, onClick = { actions.onDismiss(); actions.tracks.onPickSubtitle() })
}

@Composable
private fun AudioPanelContent(state: LocalVideoPlaybackState, actions: LocalPanelActions) {
    PanelTitle("音轨", actions.onDismiss)
    state.audioTracks.forEach { track ->
        TrackRow(track.label, track.selected) { actions.tracks.onSelectAudio(track); actions.onDismiss() }
    }
}

@Composable
private fun PanelTitle(title: String, onDismiss: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(title, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
        Icon(teakIcons.Close, "关闭", Modifier.size(20.dp).clickable(onClick = onDismiss), Color.White.copy(alpha = 0.72f))
    }
}

@Composable
private fun QuickTile(label: String, modifier: Modifier, active: Boolean = false, onClick: () -> Unit, icon: @Composable () -> Unit) {
    val accent = localSheetAccent()
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(if (active) accent.copy(alpha = 0.16f) else Color.White.copy(alpha = 0.1f))
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        icon()
        Text(label, color = if (active) accent else Color.White, fontSize = 11.sp, maxLines = 1)
    }
}

@Composable
private fun SettingRow(label: String, value: String, highlight: Boolean = false, onClick: () -> Unit) {
    val accent = localSheetAccent()
    Row(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(onClick = onClick).padding(horizontal = 4.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, color = Color.White, fontSize = 14.sp, modifier = Modifier.weight(1f))
        Text(value, color = if (highlight) accent else Color.White.copy(alpha = 0.65f), fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun TrackRow(label: String, selected: Boolean, highlight: Boolean = false, onClick: () -> Unit) {
    val accent = localSheetAccent()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(Capsule())
            .background(if (selected) Color.White.copy(alpha = 0.14f) else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            color = if (highlight) accent else Color.White,
            fontSize = 13.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (selected) Icon(teakIcons.Ok, null, Modifier.size(16.dp), accent)
    }
}

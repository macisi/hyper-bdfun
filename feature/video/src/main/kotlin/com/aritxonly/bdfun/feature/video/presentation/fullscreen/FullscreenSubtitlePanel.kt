package com.aritxonly.bdfun.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aritxonly.bdfun.design.HyperCornerShape
import top.yukonga.miuix.kmp.basic.Switch
import top.yukonga.miuix.kmp.basic.SwitchDefaults

@Composable
internal fun SubtitlesPanel(
    info: FullscreenPlayerInfo,
    actions: FullscreenActions,
    onClose: () -> Unit,
    accentColor: Color,
    pipSubtitles: FullscreenPipSubtitles = FullscreenPipSubtitles(),
) {
    Column(modifier = Modifier.fillMaxSize()) {
        PanelHeader("字幕", onClose)
        Spacer(Modifier.height(10.dp))
        PipSubtitlesToggleRow(pipSubtitles, accentColor)
        Spacer(Modifier.height(8.dp))
        SubtitleDisableRow(active = info.selectedSubtitle == null, accentColor = accentColor) {
            actions.onSubtitleSelected(null)
            onClose()
        }
        if (info.subtitles.isEmpty()) {
            Text(
                text = "该视频暂无字幕",
                color = Color.White.copy(alpha = 0.5f),
                fontSize = 13.sp,
                modifier = Modifier.padding(vertical = 18.dp),
            )
        } else {
            SubtitleTrackList(info, actions, onClose, accentColor)
        }
    }
}

@Composable
private fun PipSubtitlesToggleRow(
    pipSubtitles: FullscreenPipSubtitles,
    accentColor: Color,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(HyperCornerShape(12.dp))
            .background(Color.White.copy(alpha = 0.08f))
            .clickable(interactionSource = null, indication = null) {
                pipSubtitles.onEnabledChanged(!pipSubtitles.enabled)
            }
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text("画中画显示字幕", color = Color.White, fontSize = 14.sp)
            Spacer(Modifier.height(2.dp))
            Text("关闭后小窗播放时自动隐藏字幕", color = Color.White.copy(alpha = 0.55f), fontSize = 11.sp)
        }
        Switch(
            checked = pipSubtitles.enabled,
            onCheckedChange = pipSubtitles.onEnabledChanged,
            colors = SwitchDefaults.switchColors(
                checkedThumbColor = Color.White,
                uncheckedThumbColor = Color.White.copy(alpha = 0.92f),
                checkedTrackColor = accentColor,
                uncheckedTrackColor = Color.White.copy(alpha = 0.16f),
            ),
            modifier = Modifier.graphicsLayer { scaleX = 0.84f; scaleY = 0.84f },
        )
    }
}

@Composable
private fun SubtitleDisableRow(
    active: Boolean,
    accentColor: Color,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(HyperCornerShape(12.dp))
            .background(if (active) accentColor.copy(alpha = 0.18f) else Color.Transparent)
            .clickable(interactionSource = null, indication = null, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("关闭字幕", color = Color.White, fontSize = 15.sp)
        Spacer(Modifier.weight(1f))
        if (active) CheckGlyph(accentColor)
    }
}

@Composable
private fun SubtitleTrackList(
    info: FullscreenPlayerInfo,
    actions: FullscreenActions,
    onClose: () -> Unit,
    accentColor: Color,
) {
    Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
        info.subtitles.forEach { track ->
            val active = info.selectedSubtitle?.id == track.id
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(HyperCornerShape(12.dp))
                    .background(if (active) accentColor.copy(alpha = 0.18f) else Color.Transparent)
                    .clickable(interactionSource = null, indication = null) {
                        actions.onSubtitleSelected(track)
                        onClose()
                    }
                    .padding(horizontal = 12.dp, vertical = 13.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = track.label.ifBlank { "字幕" },
                        color = if (active) accentColor else Color.White,
                        fontSize = 15.sp,
                    )
                    if (track.isAi) {
                        Spacer(Modifier.height(2.dp))
                        Text("AI 字幕", color = Color.White.copy(alpha = 0.4f), fontSize = 10.sp)
                    }
                }
                if (active) CheckGlyph(accentColor)
            }
        }
    }
}

/* ------------------------------------------------------------ audio mode */

package com.aritxonly.bdfun.ui

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aritxonly.bdfun.core.domain.PlaybackAudioPreference
import com.aritxonly.bdfun.core.domain.PlaybackQualityOption
import com.kyant.shapes.Capsule

@Composable
internal fun QualityPanel(
    playback: FullscreenPlaybackState,
    actions: FullscreenActions,
    onClose: () -> Unit,
    accentColor: Color,
) {
    val qualities = playback.qualityMenu
    val extraRows = if (playback.availableAudioPreferences.size >= 2) 3 else 1
    PanelCard(title = "画质", maxContentHeight = (OptionRowHeight + 8.dp) * (qualities.size + extraRows) + 20.dp, centerVertically = true) {
        if (qualities.isEmpty()) {
            Text("暂无可用画质", color = Color.White.copy(alpha = 0.5f), fontSize = 15.sp)
        }
        Column(
            modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            val audioSummary = playback.audioTrackInfo.summaryText()
            if (audioSummary.isNotBlank()) {
                AudioTrackInfoBanner(playback.audioTrackInfo, audioSummary)
            }
            if (playback.availableAudioPreferences.size >= 2) {
                AudioTrackSelectorRow(
                    options = playback.availableAudioPreferences,
                    selected = playback.audioPreference,
                    accentColor = accentColor,
                    onSelect = actions.onAudioPreferenceSelected,
                )
            }
            AutomaticQualityRow(playback.autoQuality, actions, onClose, accentColor, Modifier.height(OptionRowHeight))
            qualities.forEach { item ->
                val active = !item.vipLocked && !playback.autoQuality && item.id == playback.qualityId
                QualityOptionRow(item, active, actions, onClose, accentColor, Modifier.height(OptionRowHeight))
            }
        }
    }
}

@Composable
private fun AudioTrackInfoBanner(
    info: com.aritxonly.bdfun.core.application.PlaybackAudioTrackInfo,
    summary: String,
) {
    val special = info.badge != com.aritxonly.bdfun.core.application.PlaybackAudioBadge.Standard
    val shape = RoundedCornerShape(10.dp)
    val bg = if (special) Color(0x2EFFD166) else Color.White.copy(alpha = 0.08f)
    val stroke = if (special) Color(0x88FFD166) else Color.White.copy(alpha = 0.14f)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(bg)
            .border(0.8.dp, stroke, shape)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            text = "当前音轨",
            color = if (special) Color(0xFFFFD166) else Color.White.copy(alpha = 0.62f),
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
        )
        Text(
            text = summary,
            color = Color.White,
            fontSize = 13.sp,
            fontWeight = if (special) FontWeight.SemiBold else FontWeight.Normal,
        )
    }
}

@Composable
private fun AudioTrackSelectorRow(
    options: List<PlaybackAudioPreference>,
    selected: PlaybackAudioPreference,
    accentColor: Color,
    onSelect: (PlaybackAudioPreference) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("切换音轨", color = Color.White.copy(alpha = 0.62f), fontSize = 11.sp, fontWeight = FontWeight.Medium)
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            options.forEach { option ->
                val active = option == selected
                Box(
                    modifier = Modifier
                        .clip(Capsule())
                        .background(if (active) accentColor.copy(alpha = 0.24f) else Color.White.copy(alpha = 0.08f))
                        .border(0.8.dp, if (active) accentColor else Color.White.copy(alpha = 0.16f), Capsule())
                        .clickable(interactionSource = null, indication = null) { onSelect(option) }
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                ) {
                    Text(
                        text = audioPreferenceLabel(option),
                        color = if (active) accentColor else Color.White.copy(alpha = 0.9f),
                        fontSize = 12.sp,
                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                    )
                }
            }
        }
    }
}

private fun audioPreferenceLabel(preference: PlaybackAudioPreference): String = when (preference) {
    PlaybackAudioPreference.Auto -> "自动"
    PlaybackAudioPreference.Dolby -> "杜比全景声"
    PlaybackAudioPreference.HiRes -> "Hi-Res"
    PlaybackAudioPreference.Standard -> "标准"
}

@Composable
private fun AutomaticQualityRow(
    active: Boolean,
    actions: FullscreenActions,
    onClose: () -> Unit,
    accentColor: Color,
    modifier: Modifier = Modifier,
) {
    // 自动：按当前网速挑一档；选中后画质标签显示「自动」。
    OptionRow(
        active = active,
        accentColor = accentColor,
        modifier = modifier,
        onClick = {
            actions.onQualitySelected(0)
            onClose()
        },
    ) {
        Text(
            text = "自动",
            color = if (active) accentColor else Color.White,
            fontSize = 16.sp,
            fontWeight = if (active) FontWeight.Medium else FontWeight.Normal,
        )
    }
}

@Composable
private fun QualityOptionRow(
    item: PlaybackQualityOption,
    active: Boolean,
    actions: FullscreenActions,
    onClose: () -> Unit,
    accentColor: Color,
    modifier: Modifier = Modifier,
) {
    // 只显示 1080P / 720P 这类标签，不再把实际分辨率写出来。
    val context = LocalContext.current
    OptionRow(
        active = active,
        accentColor = accentColor,
        modifier = if (item.vipLocked) modifier.semantics { stateDescription = "需要大会员" } else modifier,
        onClick = {
            if (item.vipLocked) {
                Toast.makeText(context, "请先成为哔哩哔哩大会员", Toast.LENGTH_SHORT).show()
            } else {
                actions.onQualitySelected(item.id)
                onClose()
            }
        },
    ) {
        Text(
            text = qualityMenuLabel(item.label),
            color = when {
                item.vipLocked -> Color.White.copy(alpha = 0.42f)
                active -> accentColor
                else -> Color.White
            },
            fontSize = 16.sp,
            fontWeight = if (active) FontWeight.Medium else FontWeight.Normal,
        )
    }
}

@Composable
private fun OptionRow(
    active: Boolean,
    accentColor: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    content: @Composable () -> Unit,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(if (active) accentColor.copy(alpha = 0.18f) else Color.Transparent)
            .clickable(interactionSource = null, indication = null, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        androidx.compose.foundation.layout.Box(Modifier.weight(1f)) { content() }
        if (active) CheckGlyph(accentColor)
    }
}

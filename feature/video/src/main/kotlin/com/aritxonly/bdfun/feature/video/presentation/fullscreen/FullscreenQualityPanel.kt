package com.aritxonly.bdfun.ui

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
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aritxonly.bdfun.core.domain.PlaybackAudioPreference
import com.kyant.shapes.Capsule
import com.aritxonly.bdfun.design.HyperCornerShape

@Composable
internal fun QualityPanel(
    playback: FullscreenPlaybackState,
    actions: FullscreenActions,
    onClose: () -> Unit,
    accentColor: Color,
) {
    val quality = playback.qualitySelection
    val extraRows = if (playback.availableAudioPreferences.size >= 2) 3 else 1
    PanelCard(
        title = "画质",
        maxContentHeight = (OptionRowHeight + 8.dp) * (quality.rows.size + extraRows) + 20.dp,
        centerVertically = true,
    ) {
        if (quality.rows.size == 1) {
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
            VideoQualityRows(quality, Color.White, accentColor, highlightSelection = true) { id ->
                actions.onQualitySelected(id)
                onClose()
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
    val shape = HyperCornerShape(10.dp)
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

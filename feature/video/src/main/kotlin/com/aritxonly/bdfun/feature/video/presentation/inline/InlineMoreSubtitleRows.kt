package com.aritxonly.bdfun.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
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
import com.aritxonly.bdfun.core.model.video.SubtitleTrack
import com.aritxonly.bdfun.design.HyperCornerShape
import com.aritxonly.bdfun.design.hyperSheetCardColor

@Composable
internal fun HalfMoreSubtitleRows(
    tracks: List<SubtitleTrack>,
    selected: SubtitleTrack?,
    textColor: Color,
    accentColor: Color,
    onSelect: (SubtitleTrack?) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        SubtitleOptionRow(
            label = "关闭字幕",
            subLabel = null,
            active = selected == null,
            textColor = textColor,
            accentColor = accentColor,
            onClick = { onSelect(null) },
        )
        tracks.forEach { track ->
            SubtitleOptionRow(
                label = track.label.ifBlank { "字幕" },
                subLabel = if (track.isAi) "AI 字幕" else null,
                active = selected?.id == track.id,
                textColor = textColor,
                accentColor = accentColor,
                onClick = { onSelect(track) },
            )
        }
    }
}

@Composable
private fun SubtitleOptionRow(
    label: String,
    subLabel: String?,
    active: Boolean,
    textColor: Color,
    accentColor: Color,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(HyperCornerShape(14.dp))
            .background(if (active) accentColor.copy(alpha = 0.14f) else hyperSheetCardColor())
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                color = if (active) accentColor else textColor,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
            )
            if (!subLabel.isNullOrBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = subLabel,
                    color = textColor.copy(alpha = 0.56f),
                    fontSize = 12.sp,
                )
            }
        }
        if (active) CheckGlyph(accentColor)
    }
}

package com.aritxonly.bdfun.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aritxonly.bdfun.core.domain.snapPlaybackSpeed
import com.aritxonly.teakui.theme.LocalHapticsEnabled
import com.kyant.shapes.Capsule

/** 选中框的固定高度：选项再多再少，粉色框都是这个尺寸。 */
internal val OptionRowHeight = 40.dp

@Composable
internal fun SpeedPanel(
    playback: FullscreenPlaybackState,
    actions: FullscreenActions,
    onClose: () -> Unit,
    accentColor: Color,
    portrait: Boolean,
) {
    if (portrait) {
        val spacing = 4.dp
        val fineHeight = 96.dp
        val height = OptionRowHeight * FullscreenSpeeds.size + spacing * (FullscreenSpeeds.size - 1) + fineHeight + 28.dp
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
            PanelCard(title = "倍速", maxContentHeight = height, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    FineSpeedControl(playback.speed, accentColor, actions.onSpeedSelected)
                    BoxWithConstraints(Modifier.fillMaxWidth().weight(1f, fill = false)) {
                        val rowHeight = ((maxHeight - spacing * (FullscreenSpeeds.size - 1)) / FullscreenSpeeds.size)
                            .coerceIn(1.dp, OptionRowHeight)
                        SpeedOptions(playback, actions, onClose, accentColor, Modifier, Arrangement.spacedBy(spacing), rowHeight)
                    }
                }
            }
        }
    } else PanelCard(title = "倍速") {
        Column(
            modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FineSpeedControl(playback.speed, accentColor, actions.onSpeedSelected)
            SpeedOptions(playback, actions, onClose, accentColor, Modifier, Arrangement.spacedBy(4.dp))
        }
    }
}

@Composable
private fun FineSpeedControl(
    currentSpeed: Float,
    accentColor: Color,
    onSpeedSelected: (Float) -> Unit,
) {
    val context = LocalContext.current
    val view = LocalView.current
    val hapticsEnabled = LocalHapticsEnabled.current
    val haptics = remember(context, hapticsEnabled, view) { VideoActionHaptics(context, hapticsEnabled, view) }
    val clamped = snapPlaybackSpeed(currentSpeed)
    fun commit(next: Float) {
        val snapped = snapPlaybackSpeed(next)
        if (kotlin.math.abs(snapped - clamped) >= 0.005f) {
            haptics.seekTick()
            onSpeedSelected(snapped)
        }
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(Color.White.copy(alpha = 0.07f))
            .border(0.8.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(12.dp))
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("精细调节", color = Color.White.copy(alpha = 0.72f), fontSize = 11.5.sp)
            Spacer(Modifier.weight(1f))
            Text("${trimSpeed(clamped)}×", color = accentColor, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            FineSpeedStepPill("-0.05") { commit(clamped - 0.05f) }
            Slider(
                value = clamped,
                onValueChange = ::commit,
                valueRange = 0.25f..3.0f,
                steps = 54,
                modifier = Modifier.weight(1f).height(28.dp),
                colors = SliderDefaults.colors(
                    thumbColor = accentColor,
                    activeTrackColor = accentColor,
                    inactiveTrackColor = Color.White.copy(alpha = 0.25f),
                    activeTickColor = Color.Transparent,
                    inactiveTickColor = Color.Transparent,
                ),
            )
            FineSpeedStepPill("+0.05") { commit(clamped + 0.05f) }
        }
    }
}

@Composable
private fun FineSpeedStepPill(label: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(Capsule())
            .background(Color.White.copy(alpha = 0.10f))
            .clickable(interactionSource = null, indication = null, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 4.dp),
    ) {
        Text(label, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun SpeedOptions(
    playback: FullscreenPlaybackState, actions: FullscreenActions, onClose: () -> Unit, accentColor: Color,
    modifier: Modifier, arrangement: Arrangement.Vertical,
    rowHeight: androidx.compose.ui.unit.Dp = OptionRowHeight,
) {
    Column(
        modifier = Modifier.fillMaxWidth().then(modifier),
        verticalArrangement = arrangement,
    ) {
        FullscreenSpeeds.forEach { speed ->
            val active = kotlin.math.abs(speed - playback.speed) < 0.001f
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(rowHeight)
                    .clip(RoundedCornerShape(12.dp))
                    .background(
                        if (active) accentColor.copy(alpha = 0.18f) else Color.Transparent,
                    )
                    .clickable(interactionSource = null, indication = null) {
                        actions.onSpeedSelected(speed)
                        onClose()
                    }
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "${trimSpeed(speed)}×",
                    color = if (active) accentColor else Color.White,
                    fontSize = 16.sp,
                    fontWeight = if (active) FontWeight.Medium else FontWeight.Normal,
                )
                Spacer(Modifier.weight(1f))
                if (active) CheckGlyph(accentColor)
            }
        }
    }
}

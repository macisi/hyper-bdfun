package com.aritxonly.bdfun.ui

import com.aritxonly.teakui.icons.AdaptiveTeakUIIcons.Companion.current as teakIcons
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aritxonly.teakui.icons.AppGlyph
import com.kyant.shapes.Capsule
import kotlin.math.abs
import top.yukonga.miuix.kmp.theme.MiuixTheme
import com.aritxonly.bdfun.design.HyperCornerShape

internal val HALF_SPEEDS = listOf(3f, 2f, 1.5f, 1.25f, 1f)

@Composable
internal fun HalfSpeedRow(speed: Float, onSelect: (Float) -> Unit, accentColor: Color) {
    val colors = MiuixTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SpeedGlyph(colors.onBackground)
        Spacer(Modifier.width(12.dp))
        Text("倍速", color = colors.onBackground, fontSize = 14.sp)
        Spacer(Modifier.weight(1f))
        Row(
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            HALF_SPEEDS.forEach { value ->
                val active = abs(speed - value) < 0.01f
                MoreTonalCapsule(
                    label = if (value % 1f == 0f) value.toInt().toString() else value.toString(),
                    selected = active,
                    accentColor = accentColor,
                    minWidth = 36.dp,
                    horizontalPadding = 9.dp,
                    onClick = { onSelect(value) },
                )
            }
        }
    }
}

@Composable
internal fun HalfQuickAction(
    label: String,
    tint: Color,
    onClick: () -> Unit,
) {

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(HyperCornerShape(10.dp))
            .clickable(interactionSource = null, indication = null, onClick = onClick)
            .padding(horizontal = 2.dp, vertical = 4.dp),
    ) {
        Box(
            modifier = Modifier
                .size(46.dp)
                .clip(HyperCornerShape(14.dp))
                .background(tint.copy(alpha = 0.06f)),
            contentAlignment = Alignment.Center,
        ) {
            when (label) {
                "不感兴趣" -> DislikeGlyph(tint)
                "稍后再看" -> androidx.compose.material3.Icon(teakIcons.SearchDevice, null, Modifier.size(24.dp), tint = tint)
                "缓存" -> androidx.compose.material3.Icon(teakIcons.Download, null, Modifier.size(24.dp), tint = tint)
                "小窗播放" -> PipGlyphSmall(tint)
                else -> CastGlyphSmall(tint)
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(text = label, color = tint.copy(alpha = 0.8f), fontSize = 10.5.sp)
    }
}

@Composable
internal fun HalfMoreSwitchRow(
    label: String,
    checked: Boolean,
    accentColor: Color,
    glyph: @Composable () -> Unit,
    onToggle: () -> Unit,
) {

    val colors = MiuixTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(interactionSource = null, indication = null, onClick = onToggle)
            .padding(horizontal = 4.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        glyph()
        Spacer(Modifier.width(12.dp))
        Text(text = label, color = colors.onBackground, fontSize = 14.sp)
        Spacer(Modifier.weight(1f))
        Box(
            modifier = Modifier
                .width(40.dp)
                .height(22.dp)
                .clip(Capsule())
                .background(if (checked) accentColor else colors.onBackgroundVariant.copy(alpha = 0.22f)),
        ) {
            Box(
                modifier = Modifier
                    .padding(start = if (checked) 20.dp else 2.dp, top = 2.dp)
                    .size(18.dp)
                    .clip(Capsule())
                    .background(Color.White),
            )
        }
    }
}

@Composable
internal fun HalfLoopRow(loopMode: Int, onSelect: (Int) -> Unit, accentColor: Color) {
    val colors = MiuixTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LoopGlyph(colors.onBackground)
        Spacer(Modifier.width(12.dp))
        Text("循环播放", color = colors.onBackground, fontSize = 14.sp)
        Spacer(Modifier.weight(1f))
        Row(
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            listOf("单集循环", "列表循环", "不循环").forEachIndexed { index, label ->
                val targetMode = if (index == 2) 0 else index + 1
                MoreTonalCapsule(
                    label = label,
                    selected = loopMode == targetMode,
                    accentColor = accentColor,
                    minWidth = 52.dp,
                    horizontalPadding = 10.dp,
                    onClick = { onSelect(targetMode) },
                )
            }
        }
    }
}

@Composable
private fun MoreTonalCapsule(
    label: String,
    selected: Boolean,
    accentColor: Color,
    minWidth: Dp,
    horizontalPadding: Dp,
    onClick: () -> Unit,
) {
    val colors = MiuixTheme.colorScheme
    val containerColor = if (selected) {
        accentColor.copy(alpha = 0.16f)
    } else {
        colors.onBackground.copy(alpha = 0.06f)
    }
    val labelColor = if (selected) accentColor else colors.onBackgroundVariant
    Box(
        modifier = Modifier
            .defaultMinSize(minWidth = minWidth, minHeight = 32.dp)
            .clip(Capsule())
            .background(containerColor)
            .clickable(
                interactionSource = null,
                indication = null,
                role = Role.RadioButton,
                onClick = onClick,
            )
            .padding(horizontal = horizontalPadding, vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = labelColor,
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = 1,
        )
    }
}

@Composable
internal fun HalfMoreChoiceRow(
    label: String,
    value: String,
    glyph: @Composable () -> Unit,
    onClick: () -> Unit,
) {

    val colors = MiuixTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(interactionSource = null, indication = null, onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        glyph()
        Spacer(Modifier.width(12.dp))
        Text(text = label, color = colors.onBackground, fontSize = 14.sp)
        Spacer(Modifier.weight(1f))
        if (value.isNotBlank()) {
            Text(text = value, color = colors.onBackgroundVariant, fontSize = 12.sp)
            Spacer(Modifier.width(4.dp))
        }
        AppGlyph(teakIcons.ArrowRight, size = 16.dp, tint = colors.onBackgroundVariant)
    }
}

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
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aritxonly.bdfun.design.HyperCornerShape
import com.aritxonly.bdfun.design.hyperSheetCardColor
import com.aritxonly.teakui.icons.AppGlyph
import com.kyant.shapes.Capsule
import kotlin.math.abs
import top.yukonga.miuix.kmp.basic.Switch
import top.yukonga.miuix.kmp.basic.SwitchDefaults
import top.yukonga.miuix.kmp.theme.MiuixTheme

internal val HALF_SPEEDS = listOf(3f, 2f, 1.5f, 1.25f, 1f)

@Composable
internal fun HalfSpeedRow(speed: Float, onSelect: (Float) -> Unit, accentColor: Color) {
    val colors = MiuixTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 54.dp)
            .padding(horizontal = 16.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SpeedGlyph(colors.onBackground)
        Spacer(Modifier.width(12.dp))
        Text("倍速", color = colors.onBackground, fontSize = 14.5.sp, fontWeight = FontWeight.Medium)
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
    glyph: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val colors = MiuixTheme.colorScheme
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .clip(HyperCornerShape(12.dp))
            .clickable(interactionSource = null, indication = null, onClick = onClick)
            .padding(vertical = 4.dp),
    ) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(HyperCornerShape(16.dp))
                .background(hyperSheetCardColor()),
            contentAlignment = Alignment.Center,
        ) {
            glyph()
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = label,
            color = colors.onBackgroundVariant,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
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
            .defaultMinSize(minHeight = 54.dp)
            .clickable(interactionSource = null, indication = null, onClick = onToggle)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        glyph()
        Spacer(Modifier.width(12.dp))
        Text(text = label, color = colors.onBackground, fontSize = 14.5.sp, fontWeight = FontWeight.Medium, maxLines = 1)
        Spacer(Modifier.weight(1f))
        Switch(
            checked = checked,
            onCheckedChange = { onToggle() },
            colors = SwitchDefaults.switchColors(
                checkedThumbColor = Color.White,
                uncheckedThumbColor = Color.White.copy(alpha = 0.94f),
                checkedTrackColor = accentColor,
                uncheckedTrackColor = colors.onSurface.copy(alpha = 0.16f),
            ),
        )
    }
}

@Composable
internal fun HalfLoopRow(loopMode: Int, onSelect: (Int) -> Unit, accentColor: Color) {
    val colors = MiuixTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 54.dp)
            .padding(horizontal = 16.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LoopGlyph(colors.onBackground)
        Spacer(Modifier.width(12.dp))
        Text("循环播放", color = colors.onBackground, fontSize = 14.5.sp, fontWeight = FontWeight.Medium)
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
            style = TextStyle(
                fontSize = 12.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                fontFeatureSettings = "tnum",
            ),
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
            .defaultMinSize(minHeight = 54.dp)
            .clickable(interactionSource = null, indication = null, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        glyph()
        Spacer(Modifier.width(12.dp))
        Text(text = label, color = colors.onBackground, fontSize = 14.5.sp, fontWeight = FontWeight.Medium, maxLines = 1)
        Spacer(Modifier.weight(1f))
        if (value.isNotBlank()) {
            Text(
                text = value,
                color = colors.onBackgroundVariant,
                fontSize = 12.5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.width(4.dp))
        }
        AppGlyph(teakIcons.ArrowRight, size = 16.dp, tint = colors.onBackgroundVariant)
    }
}

package com.aritxonly.bdfun.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aritxonly.bdfun.design.HyperCornerShape
import com.aritxonly.teakui.settings.TeakSettingsSwitchRow
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
internal fun NeoThemeModePicker(mode: Int, onSelectMode: (Int) -> Unit) {
    val systemDark = isSystemInDarkTheme()
    val effectiveDark = when (mode) {
        1 -> false
        2 -> true
        else -> systemDark
    }
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            NeoSettingsPreviewTile(
                label = "浅色模式",
                selected = !effectiveDark,
                onClick = { onSelectMode(1) },
                previewHeight = 132.dp,
                modifier = Modifier.weight(1f),
            ) {
                NeoThemePreviewArtwork(darkPreview = false)
            }
            NeoSettingsPreviewTile(
                label = "深色模式",
                selected = effectiveDark,
                onClick = { onSelectMode(2) },
                previewHeight = 132.dp,
                modifier = Modifier.weight(1f),
            ) {
                NeoThemePreviewArtwork(darkPreview = true)
            }
        }
        TeakSettingsSwitchRow(
            title = "跟随系统",
            checked = mode == 0,
            onCheckedChange = { follow ->
                onSelectMode(if (follow) 0 else if (systemDark) 2 else 1)
            },
        )
    }
}

@Composable
internal fun NeoSettingsPreviewTile(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    previewHeight: Dp,
    modifier: Modifier = Modifier,
    artwork: @Composable () -> Unit,
) {
    val colors = MiuixTheme.colorScheme
    val outerShape = HyperCornerShape(18.dp)
    val innerShape = HyperCornerShape(15.dp)
    val borderModifier = if (selected) Modifier.border(2.5.dp, colors.primary, outerShape) else Modifier
    Column(
        modifier = modifier.clickable(interactionSource = null, indication = null, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(previewHeight)
                .then(borderModifier)
                .padding(4.dp)
                .clip(innerShape),
        ) {
            artwork()
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text = label,
            fontSize = 13.5.sp,
            fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
            color = if (selected) colors.primary else colors.onBackground,
            maxLines = 1,
        )
    }
}

@Composable
private fun NeoThemePreviewArtwork(darkPreview: Boolean) {
    val gradient = if (darkPreview) {
        listOf(Color(0xFF20293B), Color(0xFF151C2B))
    } else {
        listOf(Color(0xFFEDF2FD), Color(0xFFD9E6FC))
    }
    val cardColor = if (darkPreview) Color(0xFF2B3548) else Color.White
    val primaryBar = if (darkPreview) Color(0xFF6B7487) else Color(0xFFB5C2D6)
    val secondaryBar = if (darkPreview) Color(0xFF474F61) else Color(0xFFD6E0EE)
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(gradient))
            .padding(horizontal = 12.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        repeat(2) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .clip(RoundedCornerShape(10.dp))
                    .background(cardColor)
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterVertically),
            ) {
                Box(Modifier.fillMaxWidth(0.72f).height(4.dp).clip(RoundedCornerShape(2.dp)).background(primaryBar))
                Box(Modifier.fillMaxWidth(0.46f).height(4.dp).clip(RoundedCornerShape(2.dp)).background(secondaryBar))
            }
        }
    }
}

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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aritxonly.bdfun.design.HyperCornerShape
import com.aritxonly.bdfun.design.LocalBdFunTokens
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
    val reveal = LocalThemeRevealController.current
    var lightCenter by remember { mutableStateOf<Offset?>(null) }
    var darkCenter by remember { mutableStateOf<Offset?>(null) }
    var followCenter by remember { mutableStateOf<Offset?>(null) }

    fun selectWithReveal(next: Int, origin: Offset?) {
        val nextDark = when (next) {
            1 -> false
            2 -> true
            else -> systemDark
        }
        if (nextDark != effectiveDark && reveal != null) {
            reveal.transition(origin) { onSelectMode(next) }
        } else {
            onSelectMode(next)
        }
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
                onClick = { selectWithReveal(1, lightCenter) },
                previewHeight = 132.dp,
                modifier = Modifier
                    .weight(1f)
                    .onGloballyPositioned { coords ->
                        val topLeft = coords.positionInRoot()
                        lightCenter = Offset(topLeft.x + coords.size.width * 0.5f, topLeft.y + coords.size.height * 0.5f)
                    },
            ) {
                NeoThemePreviewArtwork(darkPreview = false)
            }
            NeoSettingsPreviewTile(
                label = "深色模式",
                selected = effectiveDark,
                onClick = { selectWithReveal(2, darkCenter) },
                previewHeight = 132.dp,
                modifier = Modifier
                    .weight(1f)
                    .onGloballyPositioned { coords ->
                        val topLeft = coords.positionInRoot()
                        darkCenter = Offset(topLeft.x + coords.size.width * 0.5f, topLeft.y + coords.size.height * 0.5f)
                    },
            ) {
                NeoThemePreviewArtwork(darkPreview = true)
            }
        }
        Box(
            modifier = Modifier.onGloballyPositioned { coords ->
                val topLeft = coords.positionInRoot()
                followCenter = Offset(topLeft.x + coords.size.width * 0.85f, topLeft.y + coords.size.height * 0.5f)
            },
        ) {
            TeakSettingsSwitchRow(
                title = "跟随系统",
                checked = mode == 0,
                onCheckedChange = { follow ->
                    val next = if (follow) 0 else if (systemDark) 2 else 1
                    selectWithReveal(next, followCenter)
                },
            )
        }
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
    val tokens = LocalBdFunTokens.current
    val outerShape = HyperCornerShape(18.dp)
    val innerShape = HyperCornerShape(15.dp)
    val borderModifier = if (selected) Modifier.border(2.5.dp, tokens.brandCore, outerShape) else Modifier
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
            color = if (selected) tokens.brandText else colors.onBackground,
            maxLines = 1,
        )
    }
}

@Composable
private fun NeoThemePreviewArtwork(darkPreview: Boolean) {
    val tokens = LocalBdFunTokens.current
    val palette = if (darkPreview) tokens.previewDarkPalette else tokens.previewLightPalette
    val gradient = listOf(palette.backgroundStart, palette.backgroundEnd)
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
                    .background(palette.cardSurface)
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterVertically),
            ) {
                Box(
                    Modifier
                        .fillMaxWidth(0.72f)
                        .height(4.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(palette.accentBarPrimary),
                )
                Box(
                    Modifier
                        .fillMaxWidth(0.46f)
                        .height(4.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(palette.accentBarSecondary),
                )
            }
        }
    }
}

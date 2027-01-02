package com.aritxonly.bdfun.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aritxonly.bdfun.R
import com.aritxonly.bdfun.core.domain.AppIconPolicy
import com.aritxonly.bdfun.core.domain.AppIconVariant
import com.aritxonly.bdfun.core.model.settings.Setting
import com.aritxonly.bdfun.core.model.settings.SettingValue
import com.aritxonly.bdfun.design.HyperCornerShape
import com.aritxonly.teakui.settings.TeakSettingsSwitchRow
import top.yukonga.miuix.kmp.theme.MiuixTheme

private data class AppIconPreviewSpec(
    val backdrop: List<Color>,
    val backgroundRes: Int,
    val foregroundRes: Int,
)

private fun appIconPreviewSpec(variant: AppIconVariant, dark: Boolean): AppIconPreviewSpec = when (variant) {
    AppIconVariant.HyperBlue -> AppIconPreviewSpec(
        backdrop = if (dark) listOf(Color(0xFF1E283D), Color(0xFF151C2B))
        else listOf(Color(0xFFEDF2FD), Color(0xFFD9E6FC)),
        backgroundRes = R.drawable.ic_launcher_blue_adaptive_background,
        foregroundRes = R.drawable.ic_launcher_blue_adaptive_foreground,
    )
    AppIconVariant.BiliPink -> AppIconPreviewSpec(
        backdrop = if (dark) listOf(Color(0xFF2B2028), Color(0xFF1E161D))
        else listOf(Color(0xFFFEF0F4), Color(0xFFFCE2EB)),
        backgroundRes = R.drawable.ic_launcher_adaptive_background,
        foregroundRes = R.drawable.ic_launcher_adaptive_foreground,
    )
}

private fun AppIconVariant.toPolicyValue(): Int = when (this) {
    AppIconVariant.HyperBlue -> AppIconPolicy.HyperBlue
    AppIconVariant.BiliPink -> AppIconPolicy.BiliPink
}

private fun optionTitle(entry: Setting, value: Int, fallback: String): String =
    entry.options.firstOrNull { (it.value as? SettingValue.Number)?.value == value }?.title ?: fallback

@Composable
internal fun NeoAppIconPicker(
    entry: Setting,
    mode: Int,
    colorStyle: Int,
    onSelectMode: (Int) -> Unit,
) {
    val effective = AppIconPolicy.resolve(mode, colorStyle)
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = entry.title,
            fontSize = 15.5.sp,
            fontWeight = FontWeight.Medium,
            color = MiuixTheme.colorScheme.onBackground,
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 10.dp),
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, bottom = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            for (variant in AppIconVariant.entries) {
                val policyValue = variant.toPolicyValue()
                NeoSettingsPreviewTile(
                    label = optionTitle(entry, policyValue, variant.name),
                    selected = effective == variant,
                    onClick = { onSelectMode(policyValue) },
                    previewHeight = 108.dp,
                    modifier = Modifier.weight(1f),
                ) {
                    NeoAppIconPreviewArtwork(variant)
                }
            }
        }
        TeakSettingsSwitchRow(
            title = optionTitle(entry, AppIconPolicy.FollowTheme, "跟随主题"),
            description = entry.subtitle.orEmpty(),
            checked = mode == AppIconPolicy.FollowTheme,
            onCheckedChange = { follow ->
                onSelectMode(if (follow) AppIconPolicy.FollowTheme else effective.toPolicyValue())
            },
        )
    }
}

@Composable
private fun NeoAppIconPreviewArtwork(variant: AppIconVariant) {
    val dark = MiuixTheme.colorScheme.background.luminance() < 0.5f
    val spec = appIconPreviewSpec(variant, dark)
    val iconShape = HyperCornerShape(16.dp)
    val frameStroke = if (dark) Color.White.copy(alpha = 0.10f) else Color.Black.copy(alpha = 0.06f)
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(spec.backdrop)),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(64.dp)
                .clip(iconShape)
                .border(0.75.dp, frameStroke, iconShape),
            contentAlignment = Alignment.Center,
        ) {
            Image(
                painter = painterResource(spec.backgroundRes),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            Image(
                painter = painterResource(spec.foregroundRes),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = 1.48f
                        scaleY = 1.48f
                    },
            )
        }
    }
}

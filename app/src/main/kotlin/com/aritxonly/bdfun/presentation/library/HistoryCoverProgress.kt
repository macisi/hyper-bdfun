package com.aritxonly.bdfun.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
internal fun HistoryCoverProgress(fraction: Float, modifier: Modifier = Modifier) {
    val accent = MiuixTheme.colorScheme.primary
    Box(modifier.fillMaxWidth().height(3.dp).background(Color.White.copy(alpha = 0.28f))) {
        Box(Modifier.fillMaxWidth(fraction.coerceIn(0f, 1f)).height(3.dp).background(accent))
    }
}

package com.aritxonly.bdfun.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.aritxonly.bdfun.design.HyperWindowBottomSheet

@Composable
internal fun LiveDanmakuSettingsOverlay(
    landscape: Boolean,
    fullscreen: Boolean,
    onDismiss: () -> Unit,
) {
    if (!landscape) return
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val panelWidth = (maxWidth.value * 0.41f).dp.coerceAtLeast(360.dp)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.horizontalGradient(
                        0f to Color.Transparent,
                        0.25f to Color.Transparent,
                        0.45f to Color.Black.copy(alpha = 0.25f),
                        0.58f to Color.Black.copy(alpha = 0.74f),
                        0.68f to Color.Black.copy(alpha = 0.95f),
                        1f to Color.Black,
                    ),
                )
                .clickable(interactionSource = null, indication = null, onClick = onDismiss),
        )
        Column(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .width(panelWidth)
                .fillMaxHeight()
                .clickable(interactionSource = null, indication = null) {}
                .navigationBarsPadding()
                .padding(start = 32.dp, end = 30.dp, top = 30.dp, bottom = 18.dp)
                .verticalScroll(rememberScrollState()),
        ) {
            DanmakuSettingsContent(
                fullscreen = fullscreen,
                onInteract = {},
                liveMode = true,
            )
        }
    }
}

@Composable
internal fun LiveDanmakuSettingsPortraitSheet(
    show: Boolean,
    fullscreen: Boolean,
    onDismiss: () -> Unit,
) {
    HyperWindowBottomSheet(
        show = show,
        title = "弹幕设置",
        onDismissRequest = onDismiss,
        maxBodyHeight = 560.dp,
    ) { padding ->
        CompositionLocalProvider(LocalDanmakuPanelPalette provides DarkDanmakuPanelPalette) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(padding)
                    .padding(horizontal = 16.dp, vertical = 12.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                DanmakuSettingsContent(
                    fullscreen = fullscreen,
                    onInteract = {},
                    liveMode = true,
                )
            }
        }
    }
}

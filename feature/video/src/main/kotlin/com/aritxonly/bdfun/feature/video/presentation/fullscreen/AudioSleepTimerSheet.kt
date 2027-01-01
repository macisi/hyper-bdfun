package com.aritxonly.bdfun.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aritxonly.bdfun.core.domain.SLEEP_TIMER_PRESET_MINUTES
import com.aritxonly.bdfun.core.domain.SleepTimerMode
import com.aritxonly.bdfun.core.domain.SleepTimerState
import com.aritxonly.bdfun.design.HyperActionSheet
import com.aritxonly.bdfun.design.HyperCornerShape
import com.aritxonly.bdfun.design.hyperSheetCardColor
import com.aritxonly.teakui.icons.AdaptiveTeakUIIcons.Companion.current as teakIcons
import com.aritxonly.teakui.icons.AppGlyph
import com.aritxonly.teakui.material.LocalTeakBackdrop
import kotlinx.coroutines.delay
import top.yukonga.miuix.kmp.basic.Icon

private class SleepTimerClockStateHolder {
    val nowMs = mutableLongStateOf(System.currentTimeMillis())
}

@Composable
internal fun AudioSleepTimerSheet(
    visible: Boolean,
    sleepTimer: SleepTimerState,
    port: AudioSleepTimerPort,
    accentColor: Color,
    onDismiss: () -> Unit,
    maxBodyHeight: Dp? = null,
) {
    val clock = remember { SleepTimerClockStateHolder() }
    BindSleepTimerClock(visible, sleepTimer, clock)
    val overlayColors = audioOverlayColors(fullscreen = false)
    HyperActionSheet(
        visible = visible,
        onDismiss = onDismiss,
        title = "睡眠定时关闭",
        maxBodyHeight = maxBodyHeight,
        enableWindowBlur = (maxBodyHeight == null),
        wrapContent = true,
        contentFadeHeight = 12.dp,
    ) {
        val cardColor = hyperSheetCardColor()
        CompositionLocalProvider(
            LocalTeakBackdrop provides null,
            LocalAudioOverlayColors provides overlayColors,
        ) {
            AudioSleepTimerOptions(
                sleepTimer = sleepTimer,
                nowMs = clock.nowMs.longValue,
                port = port,
                accentColor = accentColor,
                onDismiss = onDismiss,
                unselectedRowColor = cardColor,
            )
        }
    }
}

@Composable
internal fun SleepTimerPanel(
    sleepTimer: SleepTimerState,
    port: AudioSleepTimerPort,
    accentColor: Color,
    onClose: () -> Unit,
) {
    val clock = remember { SleepTimerClockStateHolder() }
    BindSleepTimerClock(visible = true, sleepTimer = sleepTimer, clock = clock)
    CompositionLocalProvider(
        LocalTeakBackdrop provides null,
        LocalAudioOverlayColors provides audioOverlayColors(fullscreen = true),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState()),
        ) {
            PanelHeader("睡眠定时关闭", onClose)
            Spacer(Modifier.height(10.dp))
            AudioSleepTimerOptions(sleepTimer, clock.nowMs.longValue, port, accentColor, onClose)
        }
    }
}

@Composable
internal fun AudioSleepTimerControlPill(
    sleepTimer: SleepTimerState,
    accentColor: Color,
    onClick: () -> Unit,
) {
    val clock = remember { SleepTimerClockStateHolder() }
    LaunchedEffect(sleepTimer.mode, sleepTimer.deadlineMs) {
        clock.nowMs.longValue = System.currentTimeMillis()
        while (sleepTimer.mode == SleepTimerMode.Countdown && sleepTimer.deadlineMs > clock.nowMs.longValue) {
            delay(15_000L)
            clock.nowMs.longValue = System.currentTimeMillis()
        }
    }
    val now = clock.nowMs.longValue
    val active = sleepTimer.isActive(now)
    AudioControlPill(
        drawable = teakIcons.drawables.Timer,
        label = if (active) sleepTimer.summaryLabel(now) else "定时",
        active = active,
        accentColor = accentColor,
        onClick = onClick,
    )
}

@Composable
private fun BindSleepTimerClock(
    visible: Boolean,
    sleepTimer: SleepTimerState,
    clock: SleepTimerClockStateHolder,
) {
    LaunchedEffect(visible, sleepTimer.mode, sleepTimer.deadlineMs) {
        if (!visible) return@LaunchedEffect
        clock.nowMs.longValue = System.currentTimeMillis()
        while (sleepTimer.mode == SleepTimerMode.Countdown && sleepTimer.deadlineMs > clock.nowMs.longValue) {
            delay(1_000L)
            clock.nowMs.longValue = System.currentTimeMillis()
        }
    }
}

@Composable
private fun AudioSleepTimerOptions(
    sleepTimer: SleepTimerState,
    nowMs: Long,
    port: AudioSleepTimerPort,
    accentColor: Color,
    onDismiss: () -> Unit,
    unselectedRowColor: Color = Color.Unspecified,
) {
    val overlay = LocalAudioOverlayColors.current
    Text(
        text = "当前：${sleepTimer.summaryLabel(nowMs)} · 到期前 15 秒平滑渐弱音量",
        color = overlay.textSecondary,
        fontSize = 12.5.sp,
    )
    Spacer(Modifier.height(10.dp))
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SleepTimerOptionRow("不开启", selected = !sleepTimer.isActive(nowMs), accentColor = accentColor, unselectedRowColor = unselectedRowColor) {
            port.clear()
            onDismiss()
        }
        SLEEP_TIMER_PRESET_MINUTES.forEach { mins ->
            val selected = sleepTimer.mode == SleepTimerMode.Countdown &&
                sleepTimer.remainingMinutesCeil(nowMs) in (mins - 1)..mins
            SleepTimerOptionRow("${mins} 分钟", selected = selected, accentColor = accentColor, unselectedRowColor = unselectedRowColor) {
                port.setCountdown(System.currentTimeMillis() + mins * 60_000L)
                onDismiss()
            }
        }
        SleepTimerOptionRow(
            label = "播完当前这首",
            selected = sleepTimer.mode == SleepTimerMode.AfterCurrentTrack,
            accentColor = accentColor,
            unselectedRowColor = unselectedRowColor,
        ) {
            port.setMode(SleepTimerMode.AfterCurrentTrack, 0L)
            onDismiss()
        }
        SleepTimerOptionRow(
            label = "播完当前分 P",
            selected = sleepTimer.mode == SleepTimerMode.AfterCurrentPart,
            accentColor = accentColor,
            unselectedRowColor = unselectedRowColor,
        ) {
            port.setMode(SleepTimerMode.AfterCurrentPart, 0L)
            onDismiss()
        }
    }
}

@Composable
private fun SleepTimerOptionRow(
    label: String,
    selected: Boolean,
    accentColor: Color,
    unselectedRowColor: Color = Color.Unspecified,
    onClick: () -> Unit,
) {
    val overlay = LocalAudioOverlayColors.current
    val baseColor = if (unselectedRowColor != Color.Unspecified) unselectedRowColor else overlay.rowSurface
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(HyperCornerShape(14.dp))
            .background(if (selected) accentColor.copy(alpha = 0.16f) else baseColor)
            .clickable(interactionSource = null, indication = null, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AppGlyph(teakIcons.drawables.Timer, if (selected) accentColor else overlay.iconNormal, size = 18.dp)
        Spacer(Modifier.size(10.dp))
        Text(
            text = label,
            color = if (selected) accentColor else overlay.textPrimary,
            fontSize = 14.5.sp,
            fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
        )
        Spacer(Modifier.weight(1f))
        if (selected) {
            Icon(teakIcons.Ok, contentDescription = null, tint = accentColor, modifier = Modifier.size(16.dp))
        }
    }
}

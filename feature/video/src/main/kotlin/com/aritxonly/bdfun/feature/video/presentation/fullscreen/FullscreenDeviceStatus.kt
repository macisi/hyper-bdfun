package com.aritxonly.bdfun.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aritxonly.teakui.icons.AppGlyph
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.*
import top.yukonga.miuix.kmp.symbol.VariableSymbol

/**
 * 全屏顶栏右侧的网络与电量。
 *
 * 只占一行 20dp，字号 11sp：横屏标题是 `weight(1f)`，再宽就会把标题挤成省略号。
 * 状态由 app 侧订阅系统广播/回调后以 [FullscreenDeviceStatus] 传入，这里不碰 Android 服务。
 */
@Composable
internal fun FullscreenDeviceStatusBadge(status: FullscreenDeviceStatus, modifier: Modifier = Modifier) {
    if (status.network == null && status.batteryPercent < 0) return
    val tint = Color.White.copy(alpha = 0.92f)
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        status.network?.let { network ->
            QualityBadge(
                text = when (network) {
                    FullscreenNetwork.WiFi -> "WiFi"
                    FullscreenNetwork.Cellular -> "移动网络"
                },
                // 比画质角标大 10%：7sp → 7.7sp，行高同比。
                fontSize = 7.7.sp,
                lineHeight = 8.8.sp,
            )
        }
        if (status.batteryPercent >= 0) {
            AppGlyph(
                symbol = batterySymbol(status.batteryPercent, status.charging),
                tint = tint,
                size = 16.5.dp,
            )
        }
    }
}

/** 图标集按 10% 一档提供；向下取档，99% 不会画成满电，0~9% 落到 BatteryNew10。 */
private fun batterySymbol(percent: Int, charging: Boolean): VariableSymbol {
    val level = ((percent / 10).coerceIn(1, 10)) * 10
    return when (level) {
        10 -> if (charging) MiuixIcons.Symbol.BatteryNew10Charging else MiuixIcons.Symbol.BatteryNew10Normal
        20 -> if (charging) MiuixIcons.Symbol.BatteryNew20Charging else MiuixIcons.Symbol.BatteryNew20Normal
        30 -> if (charging) MiuixIcons.Symbol.BatteryNew30Charging else MiuixIcons.Symbol.BatteryNew30Normal
        40 -> if (charging) MiuixIcons.Symbol.BatteryNew40Charging else MiuixIcons.Symbol.BatteryNew40Normal
        50 -> if (charging) MiuixIcons.Symbol.BatteryNew50Charging else MiuixIcons.Symbol.BatteryNew50Normal
        60 -> if (charging) MiuixIcons.Symbol.BatteryNew60Charging else MiuixIcons.Symbol.BatteryNew60Normal
        70 -> if (charging) MiuixIcons.Symbol.BatteryNew70Charging else MiuixIcons.Symbol.BatteryNew70Normal
        80 -> if (charging) MiuixIcons.Symbol.BatteryNew80Charging else MiuixIcons.Symbol.BatteryNew80Normal
        90 -> if (charging) MiuixIcons.Symbol.BatteryNew90Charging else MiuixIcons.Symbol.BatteryNew90Normal
        else -> if (charging) MiuixIcons.Symbol.BatteryNew100Charging else MiuixIcons.Symbol.BatteryNew100Normal
    }
}

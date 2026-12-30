@file:OptIn(com.aritxonly.teakui.adapter.ThemeImplementation::class)

package com.aritxonly.teakui

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.aritxonly.teakui.adapter.ThemeAdapter
import com.aritxonly.teakui.hyper.HyperAdapter
import java.util.Collections

/** 注册项同时提供控件实现和宿主；可用主题名单从同一张表读取。 */
internal class RegisteredTheme(
    val adapter: ThemeAdapter,
    val provide: @Composable (dark: Boolean, accent: Color, blurEnabled: Boolean, content: @Composable () -> Unit) -> Unit,
)

private val themes = mapOf(
    ThemeMode.Hyper to RegisteredTheme(HyperAdapter) { _, _, _, content -> content() },
)

internal val registeredModes: Set<ThemeMode> = Collections.unmodifiableSet(themes.keys)

internal fun registeredTheme(mode: ThemeMode): RegisteredTheme = themes[mode] ?: error("Unsupported theme: $mode")

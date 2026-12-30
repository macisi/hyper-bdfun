package com.aritxonly.teakui

import android.os.Build
import androidx.compose.runtime.staticCompositionLocalOf

fun deviceThemeMode(manufacturer: String = Build.MANUFACTURER): ThemeMode = ThemeMode.Hyper

val LocalTeakThemeMode = staticCompositionLocalOf { deviceThemeMode() }

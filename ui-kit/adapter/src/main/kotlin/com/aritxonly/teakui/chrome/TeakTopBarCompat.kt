package com.aritxonly.teakui.chrome

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.RowScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp

@Composable
fun teakPinnedTitleBarHeight(hyperHeight: Dp = Dp.Unspecified): Dp = com.aritxonly.teakui.teakPinnedTitleBarHeight(hyperHeight)

@Composable
fun TeakTopBarSurface(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) =
    com.aritxonly.teakui.TeakTopBarSurface(modifier, content)

@Composable
fun TeakActionTopBar(modifier: Modifier = Modifier, actions: @Composable RowScope.() -> Unit) =
    com.aritxonly.teakui.TeakActionTopBar(modifier, actions)

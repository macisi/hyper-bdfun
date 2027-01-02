package com.aritxonly.bdfun

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.navigationevent.NavigationEvent
import com.aritxonly.bdfun.ui.fingerBackProgress
import top.yukonga.miuix.kmp.nav.gesture.LocalNavBackDistance

@Composable
internal fun FingerBackPane(modifier: Modifier, content: @Composable (Modifier) -> Unit) {
    val width = remember { mutableIntStateOf(0) }
    val distance = remember {
        { start: NavigationEvent, event: NavigationEvent -> fingerBackProgress(start, event, width.intValue) }
    }
    CompositionLocalProvider(LocalNavBackDistance provides distance) {
        content(modifier.onSizeChanged { width.intValue = it.width })
    }
}

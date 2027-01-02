package com.aritxonly.bdfun.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged

/** 手势位移扣除键盘已经移动的距离，避免返回提交时重复下移。 */
@Composable
internal fun Modifier.commentComposerBackMotion(imeBottom: Int): Modifier {
    val page = LocalVideoPageState.current
    var bodyHeight by remember { mutableIntStateOf(0) }
    var peakIme by remember { mutableIntStateOf(0) }
    SideEffect {
        if (page.replyEditing && page.replyAuxiliary && imeBottom == 0) peakIme = 0
        else if (page.replyEditing) peakIme = maxOf(peakIme, imeBottom)
        else if (imeBottom == 0) peakIme = 0
    }
    return onSizeChanged { bodyHeight = it.height }.graphicsLayer {
        val previewDistance = (bodyHeight - imeBottom).coerceAtLeast(0) * (1f - (page.replyBackProgress ?: 1f))
        val imeDistance = (peakIme - imeBottom).coerceAtLeast(0)
        translationY = (previewDistance - imeDistance).coerceAtLeast(0f)
    }
}

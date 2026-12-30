package com.aritxonly.teakui.adapter

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.Modifier

/** 每个顶栏持有自己的层。先绘制背景，再让前景控件采样正文和本栏刚绘制的材质。 */
@ThemeImplementation
interface ProgressiveTopBarLayers {
    fun targetProgress(scrollProgress: Float?): Float = scrollProgress?.coerceIn(0f, 1f) ?: 0f
    @Composable fun Background(progress: State<Float>, modifier: Modifier)
    @Composable fun Foreground(content: @Composable () -> Unit) = content()
}

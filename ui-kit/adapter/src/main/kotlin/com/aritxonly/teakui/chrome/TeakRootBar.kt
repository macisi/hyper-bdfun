package com.aritxonly.teakui.chrome

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.RowScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/** 固定顶栏与其前景插槽。 */
class TeakRootBar(
    val title: String?, val onBack: () -> Unit,
    val show: Boolean = true, val showBack: Boolean = true, val backRevealed: Boolean? = null,
    val titleAlwaysVisible: Boolean = false, val blurFraction: Float = 1f,
    val materialProgress: Float? = null, val glyphColor: Color? = null,
    val slots: TeakRootBarSlots = TeakRootBarSlots(),
)

class TeakRootBarSlots(
    val leading: @Composable RowScope.() -> Unit = {},
    val center: @Composable BoxScope.() -> Unit = {},
    val actions: @Composable RowScope.() -> Unit = {},
)

/** 页面搜索切换的原始动画参数。 */
data class TeakRootTransition(
    val progress: Float = 0f, val alpha: Float = 1f, val blur: Float = 0f,
    val topBarAlpha: Float = 1f, val searchTitle: String? = null, val searchTitleProgress: Float = 0f,
    /** 列表内独立发起的搜索转场，在绘制时读取最新进度。 */
    val contentSearchProgress: () -> Float = { 0f },
) {
    fun searchProgress(): Float = maxOf(progress, searchTitleProgress, contentSearchProgress()).coerceIn(0f, 1f)
}

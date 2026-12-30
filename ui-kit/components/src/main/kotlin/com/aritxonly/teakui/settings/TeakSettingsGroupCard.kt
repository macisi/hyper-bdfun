package com.aritxonly.teakui.settings

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import com.aritxonly.teakui.TeakForm

/** 一项对应一行。稳定键让增删和排序后的设置项保留自己的状态。 */
class TeakPreferenceGroupScope internal constructor() {
    internal val rows = mutableListOf<Pair<Any, @Composable () -> Unit>>()

    fun item(key: Any, content: @Composable () -> Unit) {
        rows += key to content
    }
}

/** 分组设置卡片。按当前主题绘制卡片、组标题和行间分隔线，透明度只作用于卡片背景。 */
@Composable
fun TeakSettingsGroupCard(
    title: String? = null,
    modifier: Modifier = Modifier,
    containerAlpha: Float = 1f,
    topSpacing: Dp = Dp.Unspecified,
    content: TeakPreferenceGroupScope.() -> Unit,
) {
    val rows = TeakPreferenceGroupScope().apply(content).rows
    SettingsCardFrame(title, modifier, topSpacing, containerAlpha) {
        TeakForm.PreferenceRows(rows)
    }
}

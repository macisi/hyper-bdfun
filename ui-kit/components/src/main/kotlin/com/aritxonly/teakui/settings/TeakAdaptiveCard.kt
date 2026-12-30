package com.aritxonly.teakui.settings

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.aritxonly.teakui.TeakForm

/** 单行设置入口，Hyper 保留原 22dp 圆角，Color 使用官方卡片。 */
@Composable
fun TeakPreferenceCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) =
    TeakForm.PreferenceCard(modifier, content)

/** 设置分组只调整容器 alpha，不改变内部文字和控件。 */
@Composable
fun TeakSettingsSectionSurface(alpha: Float, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) =
    TeakForm.PreferenceSurface(modifier, alpha, content)

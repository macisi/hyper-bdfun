package com.aritxonly.teakui.settings

import com.aritxonly.teakui.TeakOption
import com.aritxonly.teakui.LocalTeakThemeMode
import com.aritxonly.teakui.ThemeMode
import com.aritxonly.teakui.TeakForm
import com.aritxonly.teakui.theme.TeakUiStyle

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.rememberTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import com.aritxonly.teakui.chrome.TeakChromeDefaults
import com.aritxonly.teakui.chrome.TeakLargeTitle
import com.aritxonly.teakui.chrome.TeakMotion
import com.aritxonly.teakui.chrome.TeakPageChrome
import com.aritxonly.teakui.chrome.TeakPageScrollState
import com.aritxonly.teakui.chrome.TrackTeakPageScroll
import com.aritxonly.teakui.material.LocalTeakBackdrop
import com.aritxonly.teakui.material.TeakGlassPanel
import kotlinx.coroutines.delay
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.Switch
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.basic.Surface
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 设置页外壳：滚动大标题 + 返回键进度 + 统一列表间距。
 *
 * 页面内容按 [LazyListScope] 追加；卡片本身用 [TeakSettingsCard]，
 * 行用 [TeakSettingsSwitchRow] / [TeakSettingsDropdownRow] / [TeakSettingsActionRow]。
 */
@Composable
fun TeakSettingsPage(
    title: String,
    modifier: Modifier = Modifier,
    pageState: TeakPageScrollState = com.aritxonly.teakui.chrome.LocalTeakPageScrollState.current,
    subtitle: String? = null,
    contentPadding: PaddingValues = PaddingValues(
        start = TeakUiStyle.design.contentInset(TeakChromeDefaults.ContentHorizontalPadding),
        end = TeakUiStyle.design.contentInset(TeakChromeDefaults.ContentHorizontalPadding),
        top = TeakChromeDefaults.ContentTopPadding,
        bottom = TeakChromeDefaults.ContentBottomPadding,
    ),
    verticalArrangement: Arrangement.Vertical = Arrangement.Top,
    listState: androidx.compose.foundation.lazy.LazyListState = rememberLazyListState(),
    content: LazyListScope.() -> Unit,
) {
    TrackTeakPageScroll(listState, pageState)
    // Miuix 玻璃下拉菜单必须有它自己的 Scaffold 弹出宿主。
    // 这里用透明、无 inset 的 Scaffold，只提供 popupHost，不改变现有排版。
    //
    // 玻璃菜单不能采样包含它自己的整页 backdrop，否则会递归采样、卡死 GPU。
    // 给设置内容单独录一层 backdrop；弹出宿主在录层之外，只采样设置内容。
    val settingsBackground = MiuixTheme.colorScheme.background
    val settingsBackdrop = rememberLayerBackdrop {
        drawRect(settingsBackground)
        drawContent()
    }
    CompositionLocalProvider(LocalTeakBackdrop provides settingsBackdrop) {
        Scaffold(
            containerColor = Color.Transparent,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
        ) {
            LazyColumn(
                state = listState,
                modifier = modifier
                    .fillMaxSize()
                    .layerBackdrop(settingsBackdrop),
                contentPadding = PaddingValues(
                    start = contentPadding.calculateLeftPadding(androidx.compose.ui.platform.LocalLayoutDirection.current),
                    end = contentPadding.calculateRightPadding(androidx.compose.ui.platform.LocalLayoutDirection.current),
                    top = contentPadding.calculateTopPadding() + WindowInsets.statusBars.asPaddingValues().calculateTopPadding(),
                    bottom = contentPadding.calculateBottomPadding(),
                ),
                verticalArrangement = verticalArrangement,
            ) {
                item(key = "teak_settings_header") {
                    TeakLargeTitle(
                        title = title,
                        subtitle = subtitle,
                        pageState = pageState,
                    )
                }
                content()
            }
        }
    }
}

/** 设置分组卡片：保持原来的连续曲率圆角卡片，只让内部每一行使用统一行样式。 */
@Composable
fun TeakSettingsCard(
    title: String? = null,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) = SettingsCardFrame(title, modifier, topSpacing = Dp.Unspecified, containerAlpha = 1f, content = content)

@Composable
fun TeakSettingsCard(
    title: String?, containerAlpha: Float, modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) = SettingsCardFrame(title, modifier, Dp.Unspecified, containerAlpha, content)

@Composable
internal fun SettingsCardFrame(
    title: String?, modifier: Modifier, topSpacing: Dp, containerAlpha: Float,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = MiuixTheme.colorScheme
    val gap = if (topSpacing != Dp.Unspecified) topSpacing else if (TeakUiStyle.isClassic) 8.dp else 12.dp
    Column(modifier = modifier.padding(top = gap)) {
        if (!title.isNullOrBlank()) {
            Text(
                text = title,
                modifier = Modifier.padding(
                    start = TeakUiStyle.design.sectionTitleStart,
                    top = TeakUiStyle.design.sectionTitleTop,
                    bottom = 5.dp,
                ),
                color = colors.onBackgroundVariant,
                fontSize = 11.5.sp,
            )
        }
        TeakSettingsSectionSurface(containerAlpha, Modifier.fillMaxWidth(), content)
    }
}

@Composable
fun TeakSettingsSwitchRow(
    title: String,
    description: String = "",
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    TeakForm.Toggle(title, checked, onCheckedChange, description.takeIf { it.isNotBlank() })
}

@Composable
fun TeakSettingsValueRow(
    title: String,
    value: String,
) = TeakForm.ValueRow(title, value)

@Composable
fun TeakSettingsActionRow(
    title: String,
    trailing: String = "",
    color: Color? = null,
    leading: (@Composable () -> Unit)? = null,
    onClick: () -> Unit,
) = TeakForm.ActionRow(title, trailing, color, leading, onClick)

/** 点击整行打开当前主题的设置选项菜单。 */
@Composable
fun TeakSettingsDropdownRow(
    title: String,
    description: String = "",
    options: List<String>,
    selected: Int,
    onSelected: (Int) -> Unit,
    modifier: Modifier = Modifier,
    accentColor: Color? = null,
    panelWidth: Dp = if (LocalTeakThemeMode.current == ThemeMode.Origin) 160.dp else 220.dp,
    /** 关闭时右侧显示的文字；为空时用当前选项。用于 CDN 这种“收起不显示测速”的场景。 */
    closedValue: String? = null,
    /** 展开瞬间的回调，用于 CDN 这类“打开选择框才测速”的场景。 */
    onOpen: (() -> Unit)? = null,
) {
    if (options.isEmpty()) return
    TeakForm.DropdownRow(title, description, options, selected, onSelected, modifier, accentColor, panelWidth, closedValue, onOpen)
}

/** Optional separator for custom preference sections that manage their own rows. */
@Composable
fun TeakSettingsDivider(visible: Boolean = true, onContainer: Boolean = true) {
    if (visible) {
        val colors = com.aritxonly.teakui.TeakUI.colors
        androidx.compose.material3.HorizontalDivider(
            thickness = 2.dp,
            color = if (onContainer) colors.surface else colors.secondaryContent.copy(alpha = .25f),
        )
    }
}

/** Maps stable preference values to the theme's indexed picker, including a retired saved value. */
@Composable
fun <T> TeakSettingsDropdownRow(
    title: String,
    options: List<TeakOption<T>>,
    selectedValue: T,
    onValueChange: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (options.isEmpty()) return
    TeakSettingsDropdownRow(
        title = title,
        options = options.map { it.label },
        selected = options.indexOfFirst { it.value == selectedValue }.coerceAtLeast(0),
        onSelected = { index ->
            options.getOrNull(index)?.let { if (it.value != selectedValue) onValueChange(it.value) }
        },
        modifier = modifier,
    )
}

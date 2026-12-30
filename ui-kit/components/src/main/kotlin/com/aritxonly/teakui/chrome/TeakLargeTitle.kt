@file:OptIn(com.aritxonly.teakui.adapter.ThemeImplementation::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.aritxonly.teakui.chrome

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.aritxonly.teakui.adapter.LocalThemeAdapter
import com.aritxonly.teakui.search.TeakSearchTransitionDefaults
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 滚动大标题：固定在内容顶部的固定位置（返回键下方 52dp），
 * 随 [TeakPageScrollState.collapse] 淡出并模糊。
 */
@Composable
fun TeakLargeTitle(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    pageState: TeakPageScrollState = LocalTeakPageScrollState.current,
    topSpacer: Dp = TeakChromeDefaults.LargeTitleTopSpacer,
    /** 头图上叠标题时传白色；普通页面默认跟随主题。 */
    titleColor: Color = MiuixTheme.colorScheme.onBackground,
    subtitleColor: Color = MiuixTheme.colorScheme.onBackgroundVariant,
    /** 由 [TeakPinnedLargeTitleHost] 画的那一份：不参与“列表副本隐藏”的判断。 */
    drawnAsPinnedCopy: Boolean = false,
    showOnWide: Boolean = false,
) {
    if (LocalTeakLargeTitleAnchor.current != null && !showOnWide && !drawnAsPinnedCopy &&
        LocalThemeAdapter.current.TitlePlaceholder(title, subtitle, modifier)) return
    // 经典页面不再在内容里画大标题，标题常驻顶栏；这里只保留顶栏占位，让内容从栏下开始。
    if (com.aritxonly.teakui.theme.TeakUiStyle.isClassic && LocalTeakClassicChrome.current) {
        Spacer(Modifier.height(56.dp))
        return
    }
    if (!showOnWide && isWideFoldTopBar()) { Spacer(Modifier.height(TeakChromeDefaults.TopOverlayHeight - 12.dp)); return }
    // 页面外壳会把标题复制到滚动容器外固定绘制；列表里这一份只占位并登记文案。
    // 分段顶栏没有固定标题副本；这一行标题在列表中自行绘制。
    val anchorState = LocalTeakLargeTitleAnchor.current.takeUnless { showOnWide }
    val hosted = anchorState != null && !drawnAsPinnedCopy
    if (anchorState != null && hosted) {
        val next = TeakLargeTitleData(title, subtitle, titleColor, subtitleColor)
        androidx.compose.runtime.SideEffect {
            if (anchorState.data != next) anchorState.data = next
        }
        DisposableEffect(anchorState) {
            anchorState.register()
            onDispose { anchorState.unregister() }
        }
    }
    TeakLargeTitleBody(
        title = title,
        subtitle = subtitle,
        titleColor = titleColor,
        subtitleColor = subtitleColor,
        pageState = pageState,
        topSpacer = topSpacer,
        modifier = modifier,
        hidden = hosted,
    )
}

/**
 * 大标题本体：折叠淡出与折叠模糊都在各自的绘制层里读取，不随滚动重组，
 * 也不会被顶栏 backdrop 二次采样。
 */
@Composable
private fun TeakLargeTitleBody(
    title: String,
    subtitle: String?,
    titleColor: Color,
    subtitleColor: Color,
    pageState: TeakPageScrollState,
    topSpacer: Dp,
    modifier: Modifier,
    hidden: Boolean,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer {
                val p = (pageState.collapse / TeakChromeDefaults.CollapseFadeFraction)
                    .coerceIn(0f, 1f)
                alpha = if (hidden) 0f else 1f - p
                renderEffect = if (!hidden && p > 0.001f) {
                    val radius = TeakChromeDefaults.CollapseBlurRadius.toPx() * p
                    BlurEffect(radius, radius, TileMode.Clamp)
                } else {
                    null
                }
            },
    ) {
        Spacer(Modifier.height(topSpacer))
        Text(
            text = title,
            modifier = Modifier.padding(start = TeakChromeDefaults.LargeTitleStartPadding),
            color = titleColor,
            fontSize = if (isCompactPortraitTopBar()) TeakChromeDefaults.CompactLargeTitleFontSize else TeakChromeDefaults.LargeTitleFontSize,
            fontWeight = FontWeight.Normal,
        )
        if (!subtitle.isNullOrBlank()) {
            Spacer(Modifier.height(TeakChromeDefaults.TitleSubtitleGap))
            Text(
                text = subtitle,
                modifier = Modifier.padding(start = TeakChromeDefaults.SubtitleStartPadding),
                color = subtitleColor,
                fontSize = if (isCompactPortraitTopBar()) TeakChromeDefaults.CompactSubtitleFontSize else TeakChromeDefaults.SubtitleFontSize,
            )
        }
    }
}

/**
 * 顶栏前景里的大标题：与 MIUIX 一致，标题属于顶栏前景而不是页面录制层，
 * 因此只会被自己的折叠模糊处理一次，不会被顶栏的 progressive blur 二次采样。
 *
 * 位移、折叠进度、以及页面自己登记的一镜到底退让（[TeakLargeTitleSearchUnderlay]）
 * 全部在绘制阶段读取：滚动 / 搜索动画期间只失效绘制层，不重组。
 */
@Composable
fun HasTeakTitleForeground(): Boolean = (LocalTeakLargeTitleAnchor.current?.present ?: 0) > 0

@Composable
fun TeakLargeTitleForeground(pageState: TeakPageScrollState, transition: TeakRootTransition) {
    val state = LocalTeakLargeTitleAnchor.current ?: return
    val topInset = WindowInsets.statusBarsIgnoringVisibility.asPaddingValues().calculateTopPadding() + TeakChromeDefaults.ContentTopPadding
    val underlayProgress = transition.progress
    val underlayAlpha = transition.alpha
    val underlayBlurProgress = transition.blur
    if (state.present <= 0) return
    val data = state.data ?: return
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer {
                // 大标题不跟着内容上移：一镜到底期间它留在原位，只向自己的中心收缩并淡出。
                // 内容层照旧上移 106dp（[TeakSearchTransitionDefaults.ContentLift]），
                // 标题若也跟着抬走，看起来就像"标题被顶出去了"，而不是这次转场的主体。
                val motion = maxOf(
                    underlayProgress,
                    state.searchUnderlayProgress.floatValue,
                ).coerceIn(0f, 1f)
                translationY = -currentScrollOffsetPx(pageState)
                val shrink = 1f - TeakSearchTransitionDefaults.LargeTitleShrink * motion
                scaleX = shrink
                scaleY = shrink
                transformOrigin = TransformOrigin(0.5f, 0.5f)
                alpha = underlayAlpha * state.searchUnderlayAlpha.floatValue
                val blurProgress = maxOf(
                    underlayBlurProgress,
                    state.searchUnderlayBlur.floatValue,
                )
                renderEffect = if (blurProgress > 0.001f) {
                    val radius = TeakSearchTransitionDefaults.UnderlayBlurPx * blurProgress
                    BlurEffect(radius, radius, TileMode.Clamp)
                } else {
                    null
                }
            },
    ) {
        TeakLargeTitleBody(
            title = data.title,
            subtitle = data.subtitle,
            titleColor = data.titleColor,
            subtitleColor = data.subtitleColor,
            pageState = pageState,
            topSpacer = TeakChromeDefaults.LargeTitleTopSpacer,
            modifier = Modifier.padding(
                start = TeakChromeDefaults.ContentHorizontalPadding,
                end = TeakChromeDefaults.ContentHorizontalPadding,
                top = topInset,
            ),
            hidden = false,
        )
    }
}

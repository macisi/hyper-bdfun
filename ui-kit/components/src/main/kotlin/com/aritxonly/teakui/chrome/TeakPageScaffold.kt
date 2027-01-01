@file:OptIn(com.aritxonly.teakui.adapter.ThemeImplementation::class)

package com.aritxonly.teakui.chrome

import com.aritxonly.teakui.LocalTeakThemeMode
import com.aritxonly.teakui.ThemeMode
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.RowScope
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import com.aritxonly.teakui.material.reader
import com.aritxonly.teakui.material.rememberGlassSample
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aritxonly.teakui.material.LocalTeakBackdrop
import com.aritxonly.teakui.material.LocalTeakMaterialSpec
import top.yukonga.miuix.kmp.blur.BlendColorEntry
import top.yukonga.miuix.kmp.blur.BlurDefaults
import top.yukonga.miuix.kmp.blur.ProgressiveBlur
import top.yukonga.miuix.kmp.blur.progressiveTextureBlur
import top.yukonga.miuix.kmp.blur.textureBlur
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** 只有页面级 chrome 才会把大标题换成顶栏占位，引导页等内容页不受影响。 */
internal val LocalTeakClassicChrome = compositionLocalOf { false }

/** 紧凑竖屏（手机）：尺寸向 Miuix 靠拢；宽屏/折叠保持现有布局。 */
@Composable
fun isCompactPortraitTopBar(): Boolean {
    val configuration = androidx.compose.ui.platform.LocalConfiguration.current
    return configuration.smallestScreenWidthDp < 600 &&
        configuration.orientation == android.content.res.Configuration.ORIENTATION_PORTRAIT
}

/**
 * 页面 chrome 的统一尺寸 / 动画常量。
 *
 * 这些值决定了“大标题在内容里的固定位置”和“小标题收进顶栏后的固定位置”，
 * 所有使用 TeakCommonModule 的页面共享同一套视觉节奏。
 */
object TeakChromeDefaults {
    /** 顶栏内容高度（不含状态栏）。 */
    val TopBarHeight: Dp = 64.dp

    /** 页面内容的标准水平内边距。 */
    val ContentHorizontalPadding: Dp = 16.dp

    /** 页面内容的标准顶部 / 底部内边距。 */
    val ContentTopPadding: Dp = 8.dp
    val ContentBottomPadding: Dp = 40.dp

    /** 大标题上方留白：让大标题落在返回键下方。 */
    val LargeTitleTopSpacer: Dp = 52.dp

    /** 大标题 / 副标题相对内容区的左边距，以及两者间距。 */
    val LargeTitleStartPadding: Dp = 10.dp
    val SubtitleStartPadding: Dp = 12.dp
    val TitleSubtitleGap: Dp = 6.dp

    val LargeTitleFontSize = 30.sp
    val SmallTitleFontSize = 16.sp
    val SubtitleFontSize = 11.5.sp

    /** 顶部 overlay：返回键 / 操作按钮所在这一行的高度与内边距。 */
    val TopBarButtonSize: Dp = 42.dp
    val TopBarIconSize: Dp = 22.dp
    val currentTopBarButtonSize: Dp
        @Composable get() = if (LocalTeakThemeMode.current == ThemeMode.Origin) 38.dp else TopBarButtonSize
    val currentTopBarIconSize: Dp
        @Composable get() = if (LocalTeakThemeMode.current == ThemeMode.Origin) 20.dp else TopBarIconSize
    val TopOverlayHorizontalPadding: Dp = 12.dp
    val TopOverlayVerticalPadding: Dp = 8.dp
    val TopOverlayHeight: Dp = TopBarButtonSize + TopOverlayVerticalPadding * 2
    val TopOverlayItemSpacing: Dp = 8.dp

    /** 大标题开始折叠到完全消失时对应的滚动比例。 */
    const val CollapseFadeFraction = 0.65f

    /** 大标题折叠时的最大模糊半径。 */
    val CollapseBlurRadius: Dp = 12.dp

    /** 小标题在折叠进度超过该阈值后出现。 */
    const val SmallTitleThreshold = 0.35f

    /** 小标题出现动画固定 260ms，不随手指滚动速度变化。 */
    const val SmallTitleRevealDurationMs = 260f

    /** 小标题未完全出现时的最大模糊半径。 */
    val SmallTitleBlurRadius: Dp = 4.dp

    /** 紧凑竖屏（手机）按 Miuix 官方顶栏的字号；宽屏/折叠仍用上面那组。 */
    val CompactLargeTitleFontSize = 32.sp
    val CompactSmallTitleFontSize = 18.sp
    val CompactSubtitleFontSize = 13.sp

    /** 小标题出现时从下方上移的距离。 */
    val SmallTitleRise: Dp = 7.dp

    /** 小标题相对顶栏视觉中心再上移的距离。 */
    val SmallTitleLift: Dp = 3.dp

    /** 渐进顶栏使用 Deadliner 的顶部模糊和表面染色参数。 */
    const val BarBlurRadius = 8f
    const val BarTintAlpha = 0.94f
    const val BarBlurStartFraction = 0.60f
    const val BarBlurEndFraction = 1f
    const val BarBlurCurve = 1f

    /** 未开启系统导航条时，底栏/视频页回复框额外抬高的距离。 */
    val RaisedBottomBarExtra: Dp = 16.dp

    /** 页面底部内容渐隐与底栏之间的间隙。 */
    val BottomShadeSpacing: Dp = 4.dp

    /** 页面底部内容渐隐在底栏之外再多压的收尾留白。 */
    val BottomShadeTail: Dp = 36.dp
}

internal val TeakBarProgressiveBlur = ProgressiveBlur.Top.copy(
    startFraction = TeakChromeDefaults.BarBlurStartFraction,
    endFraction = TeakChromeDefaults.BarBlurEndFraction,
    curve = TeakChromeDefaults.BarBlurCurve,
)

/** 搜索页顶栏从下方抬进画面的距离：搜索结果面板本身就是从下往上，顶栏跟着同一条方向。 */

private const val ClassicBarBlurRadius = 16f

/**
 * 顶栏渐变模糊：顶栏底部清晰 -> 顶部完全模糊，底部用页面底色染色，
 * 因此顶栏和内容之间没有明显接缝。
 */
@Composable
fun Modifier.teakProgressiveBarBlur(
    color: Color = MiuixTheme.colorScheme.background,
    tintAlpha: Float = TeakChromeDefaults.BarTintAlpha,
    blurRadius: Float = TeakChromeDefaults.BarBlurRadius,
    /**
     * 显式指定采样源：页面内自建的 backdrop（如动态 UP 页把它自己的列表录进去，
     * 让悬浮头像栏能采样下面的卡片）必须从这里传进来。
     * 不传时用页面外壳的 [LocalTeakBackdrop]，行为和原来一致。
     */
    backdropOverride: top.yukonga.miuix.kmp.blur.LayerBackdrop? = null,
    materialProgress: androidx.compose.runtime.State<Float>? = null,
): Modifier {
    if (LocalProgressiveTopBarMaterialHosted.current) return this
    val backdrop = backdropOverride ?: LocalTeakBackdrop.current
    val material = LocalTeakMaterialSpec.current
    val blurColors = BlurDefaults.blurColors(
        blendColors = listOf(BlendColorEntry(color = color.copy(alpha = tintAlpha))),
    )
    val layer = if (materialProgress == null) this else progressiveTopBarEdgeLayer(materialProgress)
    return if (backdrop != null && material.textureBlurEnabled) {
        val sample = rememberGlassSample(backdrop, blurRadius)
        layer.then(sample?.position ?: Modifier).progressiveTextureBlur(
            backdrop = sample?.reader() ?: backdrop,
            shape = RectangleShape,
            blurRadius = blurRadius,
            gradient = TeakBarProgressiveBlur,
            noiseCoefficient = 0f,
            colors = blurColors,
        )
    } else {
        layer.background(color, RectangleShape)
    }
}

/**
 * 经典样式的顶栏底：用 Miuix 自带的玻璃材质整块模糊，不做渐变；
 * 关闭高级材质时退化为平面底色，也不再画分割线。
 */
@Composable
fun Modifier.teakClassicBarGlass(): Modifier {
    val material = LocalTeakMaterialSpec.current
    val backdrop = LocalTeakBackdrop.current
    val colors = MiuixTheme.colorScheme
    val tint = colors.surfaceContainer
    val blurColors = BlurDefaults.blurColors(
        blendColors = listOf(BlendColorEntry(color = tint.copy(alpha = 0.35f))),
    )
    return if (backdrop != null && material.enabled && material.blurEnabled) {
        // Miuix 的整块纹理模糊：整个栏统一模糊，不做上下渐变。
        textureBlur(
            backdrop = backdrop,
            shape = RectangleShape,
            blurRadius = ClassicBarBlurRadius,
            noiseCoefficient = 0f,
            colors = blurColors,
        )
    } else {
        background(tint)
    }
}

/**
 * 通用页面外壳：主题外部注入，这里负责
 * 1. 建立玻璃 backdrop 采样层；
 * 2. 固定顶栏的渐变模糊与小标题；
 * 3. 左上角玻璃返回键；
 * 4. 独立的 overlay 层（可安全读取 backdrop 做真模糊）。
 *
 * [content] 在采集层内；[overlay] 与返回键在采集层外。
 */
@Composable
fun TeakPageScaffold(
    title: String?,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    pageState: TeakPageScrollState = LocalTeakPageScrollState.current,
    backRevealed: Boolean? = null,
    showBackButton: Boolean = true,
    backgroundColor: Color = MaterialTheme.colorScheme.background,
    contentModifier: Modifier = Modifier,
    limitContentWidth: Boolean = true,
    showTopBar: Boolean = true,
    topBarLeading: @Composable RowScope.() -> Unit = {},
    topBarCenter: @Composable BoxScope.() -> Unit = {},
    topBarActions: @Composable RowScope.() -> Unit = {},
    /** 顶栏三个图标的自定义颜色；null 时跟随主题。 */
    topBarGlyphColor: Color? = null,
    overlay: @Composable BoxScope.() -> Unit = {},
    /** 画在顶栏按钮之上的浮层，给需要盖住顶栏的玻璃菜单用。 */
    menuOverlay: @Composable BoxScope.() -> Unit = {},
    /** 最顶层全屏覆盖，画在顶栏之后；媒体库搜索等整页转场用。 */
    topOverlay: @Composable BoxScope.() -> Unit = {},
    /**
     * 整页搜索的「一镜到底」：0 = 正常，1 = 页面已退到底。
     *
     * 只作用在内容采集层（含吸顶大标题），overlay / 顶栏不在其中：
     * 顶栏按 [topBarAlpha] 单独淡出，并用同样的位移和模糊补偿采样。
     */
    underlayProgress: Float = 0f,
    underlayAlpha: Float = 1f,
    underlayBlurProgress: Float = 0f,
    /** 顶栏整体透明度；一镜到底期间和内容同步淡出。 */
    topBarAlpha: Float = 1f,
    titleAlwaysVisible: Boolean = false,
    /** 顶栏渐变模糊的显隐：0 = 完全透明，1 = 正常显示。 */
    barBlurFraction: Float = 1f,
    /** 聊天等没有折叠标题的页面可固定顶栏材质强度。 */
    topBarMaterialProgress: Float? = null,
    /**
     * 搜索覆盖层自己的顶栏文案（可以为空串：搜索页没有标题，只留返回键）。
     *
     * 非 null 时外壳会多画一份"搜索页 chrome"：旧页顶栏缩进淡出，这一份从下方抬进来。
     * 不这么做的话，开到一半的页面小标题会先换成搜索标题再消失。
     */
    searchTitle: String? = null,
    /** 搜索页 chrome 是否已接管（1 = 已落定）：只在落定后读折叠进度，避免进场闪一下小标题。 */
    searchTitleProgress: Float = 0f,
    background: @Composable () -> Unit = {},
    content: @Composable () -> Unit,
) {
    val bar = TeakRootBar(title, onBack, showTopBar, showBackButton, backRevealed, titleAlwaysVisible,
        barBlurFraction, topBarMaterialProgress, topBarGlyphColor, TeakRootBarSlots(topBarLeading, topBarCenter, topBarActions))
    val transition = TeakRootTransition(underlayProgress, underlayAlpha, underlayBlurProgress, topBarAlpha, searchTitle, searchTitleProgress)
    TeakRootPageLayout(bar, transition, TeakRootOverlays(overlay, menuOverlay, topOverlay), pageState, contentModifier,
        backgroundColor, limitContentWidth, modifier, background, content)
}

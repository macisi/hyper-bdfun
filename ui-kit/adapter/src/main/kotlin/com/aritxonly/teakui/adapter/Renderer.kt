package com.aritxonly.teakui.adapter

import androidx.compose.foundation.background
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import com.aritxonly.teakui.TeakAction
import com.aritxonly.teakui.TeakTab

@RequiresOptIn(message = "AdaptiveTeakUI theme implementation contract")
annotation class ThemeImplementation

@ThemeImplementation
object TeakPalette {
    val HyperBlue = androidx.compose.ui.graphics.Color(0xFF3482FF)
}

@ThemeImplementation
interface PageRenderer {
    val colors: com.aritxonly.teakui.TeakColors @Composable get
    val body: androidx.compose.ui.text.TextStyle @Composable get
    @Composable fun CustomPage(title: String, scroll: com.aritxonly.teakui.TeakPageScroll?, back: (() -> Unit)?, content: @Composable (androidx.compose.foundation.layout.PaddingValues) -> Unit,
        background: @Composable () -> Unit = {})
    @Composable fun Page(title: String, back: (() -> Unit)?, dock: @Composable () -> Unit, overlays: @Composable () -> Unit, action: com.aritxonly.teakui.TeakBarAction?, segments: com.aritxonly.teakui.TeakHeaderSegments?, listState: androidx.compose.foundation.lazy.LazyListState?, content: LazyListScope.() -> Unit,
        background: @Composable () -> Unit = {}, edgeToEdgeContent: Boolean = false)
}

@ThemeImplementation
interface PreferenceRenderer {
    @Composable fun Action(title: String, value: String, click: () -> Unit)
    @Composable fun Group(title: String, rows: List<@Composable () -> Unit>)
    @Composable fun Switch(title: String, description: String?, checked: Boolean, change: (Boolean) -> Unit)
    @Composable fun Picker(title: String, labels: List<String>, index: Int, change: (Int) -> Unit)
    @Composable fun Row(title: String, value: String, click: (() -> Unit)?, leading: (@Composable () -> Unit)? = null)
    @Composable fun Input(title: String, value: String, change: (String) -> Unit)
}

@ThemeImplementation
interface NavigationRenderer {
    /** 用主题 Segment 承载原有分页和频道栏。Hyper 沿用原版式的宽度和进度动画。 */
    val useSegmentForPagerTabs: Boolean get() = true
    fun backIcon(fallback: androidx.compose.ui.graphics.vector.ImageVector): androidx.compose.ui.graphics.vector.ImageVector = fallback
    @Composable fun Segment(labels: List<String>, selected: Int, select: (Int) -> Unit,
        modifier: androidx.compose.ui.Modifier, material: Boolean, position: androidx.compose.runtime.State<Float>?, overflowSlots: Int?)

    @Composable fun Segment(labels: List<String>, selected: Int, select: (Int) -> Unit,
        modifier: androidx.compose.ui.Modifier, material: Boolean, position: androidx.compose.runtime.State<Float>?, overflowSlots: Int?,
        fullWidth: Boolean) = Segment(labels, selected, select, modifier, material, position, overflowSlots.takeUnless { fullWidth })

    @Composable fun AdaptiveDock(items: List<com.aritxonly.teakui.AdaptiveDockItem>, selected: String, select: (String) -> Unit, modifier: androidx.compose.ui.Modifier, selectedColor: androidx.compose.ui.graphics.Color, action: (@Composable () -> Unit)?)
    @Composable fun AdaptiveDock(items: List<com.aritxonly.teakui.AdaptiveDockItem>, selected: String, select: (String) -> Unit, modifier: androidx.compose.ui.Modifier, selectedColor: androidx.compose.ui.graphics.Color, dragSelect: (String) -> Unit, action: (@Composable () -> Unit)?) =
        AdaptiveDock(items, selected, select, modifier, selectedColor, action)
    @Composable fun Rail(tabs: List<TeakTab>, selected: String, select: (String) -> Unit, action: TeakAction?)
    @Composable fun Dock(tabs: List<TeakTab>, selected: String, select: (String) -> Unit, action: TeakAction?)
}

@ThemeImplementation
interface MaterialRenderer : PageMaterialRenderer {
    @Composable fun systemMaterialShadow(
        shape: androidx.compose.ui.graphics.Shape,
        alpha: Float = 1f,
        alphaProvider: (() -> Float)? = null,
    ): androidx.compose.ui.Modifier = androidx.compose.ui.Modifier
    /** 非空时，操作菜单的材质、圆角和内容边距由当前主题接管。 */
    val actionMenuCornerRadius: androidx.compose.ui.unit.Dp? get() = null
    @Composable fun actionMenuSurface(shape: androidx.compose.ui.graphics.Shape, useMaterial: Boolean): androidx.compose.ui.Modifier = androidx.compose.ui.Modifier
    /** 有独立采样源的页内玻璃。空源表示宿主禁止采样，防止读回自身。 */
    @Composable fun glassSurface(
        shape: androidx.compose.ui.graphics.Shape, source: TeakPageMaterialSource?,
        tint: androidx.compose.ui.graphics.Color?, neutral: Boolean, panel: Boolean,
        recipe: @Composable () -> androidx.compose.ui.Modifier,
    ): androidx.compose.ui.Modifier
    /** 视频 SurfaceView 独立合成，白色控件需要可透视的深色面板。 */
    @Composable fun videoOverlaySurface(shape: androidx.compose.ui.graphics.Shape, scrim: androidx.compose.ui.graphics.Color): androidx.compose.ui.Modifier =
        androidx.compose.ui.Modifier.background(scrim, shape)
    @Composable fun systemMaterialSurface(): androidx.compose.ui.Modifier
    @Composable fun interactiveSystemMaterialSurface(): androidx.compose.ui.Modifier =
        systemMaterialInteraction().then(systemMaterialSurface())
    @Composable fun systemMaterialSurface(
        shape: androidx.compose.ui.graphics.Shape,
        interactive: Boolean,
    ): androidx.compose.ui.Modifier = androidx.compose.ui.Modifier.clip(shape)
        .then(if (interactive) interactiveSystemMaterialSurface() else systemMaterialSurface())
    @Composable fun topBarToolMaterial(interactive: Boolean): androidx.compose.ui.Modifier =
        if (interactive) interactiveSystemMaterialSurface() else systemMaterialSurface()
    @Composable fun systemMaterialInteraction(): androidx.compose.ui.Modifier = androidx.compose.ui.Modifier
}

@ThemeImplementation
interface ThemeAdapter : TopBarRenderer, com.aritxonly.teakui.TeakFormControls, MaterialRenderer, PageRenderer, PreferenceRenderer, NavigationRenderer, ControlRenderer, OverlayRenderer

@ThemeImplementation
val LocalThemeAdapter = staticCompositionLocalOf<ThemeAdapter> { error("Wrap this page in TeakUITheme") }


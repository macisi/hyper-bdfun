@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.aritxonly.teakui.chrome

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.aritxonly.teakui.LocalTeakThemeMode
import com.aritxonly.teakui.topBarMaterialProgress
import com.aritxonly.teakui.adapter.LocalThemeAdapter
import com.aritxonly.teakui.adapter.ThemeImplementation
import com.aritxonly.teakui.material.TopBarGlassShadowHost
import kotlin.math.ceil
import kotlin.math.max

internal const val ProgressiveTopBarContentEndFraction = 0.75f
internal const val ProgressiveTopBarMinimumContentHeightDp = 56f
internal const val ProgressiveTopBarMaterialHeightTrimDp = 6f

/** Extra visual clearance below the fully transparent end of the progressive material. */
internal const val ProgressiveTopBarBottomClearanceDp = 12f

internal data class ProgressiveTopBarHeightMetrics(
    val occupiedHeightPx: Int,
    val materialHeightPx: Int,
)

internal fun resolveProgressiveTopBarHeightMetrics(
    measuredTopBarHeightPx: Int,
    statusBarHeightPx: Int,
    minimumContentHeightPx: Int,
    contentEndFraction: Float = ProgressiveTopBarContentEndFraction,
    materialHeightTrimPx: Int = 0,
): ProgressiveTopBarHeightMetrics {
    if (measuredTopBarHeightPx <= 0) {
        return ProgressiveTopBarHeightMetrics(
            occupiedHeightPx = 0,
            materialHeightPx = 0,
        )
    }
    val occupiedHeight = max(
        measuredTopBarHeightPx.coerceAtLeast(0),
        statusBarHeightPx.coerceAtLeast(0) + minimumContentHeightPx.coerceAtLeast(0),
    )
    val safeContentEndFraction = contentEndFraction.coerceIn(0.01f, 1f)
    val untrimmedMaterialHeight = ceil(occupiedHeight / safeContentEndFraction).toInt()
    return ProgressiveTopBarHeightMetrics(
        occupiedHeightPx = occupiedHeight,
        materialHeightPx = (untrimmedMaterialHeight - materialHeightTrimPx.coerceAtLeast(0))
            .coerceAtLeast(occupiedHeight),
    )
}

/**
 * 按主题选择渐进材质。背景与前景分开测量，两个主题共用正文避让和边缘留白。
 *
 * 实现要点：内容只组合、测量一次；顶部渐显由 [State] 在 draw 阶段读取。
 * 这样滚动渐显期间不会重新 subcompose，也不会重新测量顶栏（对齐 MIUIX GlassTopAppBar 的结构）。
 */
@OptIn(ThemeImplementation::class)
@Composable
fun ProgressiveTopBarMaterial(
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
    /** 位于播放器下方的顶栏不占用状态栏，不应重复补足该高度。 */
    includeStatusBar: Boolean = true,
    /**
     * 材质实际绘制高度（px），测量完成后回调一次。
     *
     * 材质比顶栏内容高三分之一，是为了让底部那段模糊慢慢收尾；但调用方常在外层套
     * `graphicsLayer { alpha < 1 }`（淡出、换页、进 UP 页）。HWUI 渲染半透明层时按
     * **外层节点边界**裁剪，裁口正好落在渐变还有强度的地方，滚动的画面穿过它就成了
     * 一条硬边。调用方拿这个高度把半透明层撑到材质那么高，裁口就落到渐变已经为 0 的
     * 位置：观感与裁剪无关，配方（半径/染色/起止）一个参数都不动。
     */
    onMaterialHeightPx: ((Int) -> Unit)? = null,
    /**
     * 背景材质的高度上限（顶栏内容高度，含状态栏，dp）。
     *
     * 顶栏同时包含标题或搜索栏与单独一行分段时，可按主行的高度限制材质区。
     * 多行内容仍能使用与单行顶栏一致的渐进模糊范围。
     * 只限制背景，前景内容仍按完整高度测量、绘制。
     */
    materialContentHeightLimit: Dp? = null,
    scrollProgress: Float? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    if (!enabled) { Box(modifier, content = content); return }
    val layers = LocalThemeAdapter.current.progressiveTopBarLayers()
    val pageProgress = scrollProgress ?: LocalTopBarScrollProgress.current
    val progress = LocalTeakThemeMode.current.topBarMaterialProgress(pageProgress)
    val materialTarget = layers.targetProgress(progress).coerceIn(0f, 1f)
    val materialProgress = rememberTopBarEdgeProgress(materialTarget)
    val toolProgress = if (LocalThemeAdapter.current.toolMaterialFollowsScroll) materialProgress
        else remember { androidx.compose.runtime.mutableFloatStateOf(1f) }
    val density = LocalDensity.current
    val statusBarHeightPx = if (includeStatusBar) WindowInsets.statusBarsIgnoringVisibility.getTop(density) else 0
    val minimumContentHeightPx = with(density) {
        ProgressiveTopBarMinimumContentHeightDp.dp.roundToPx()
    }
    val materialHeightTrimPx = with(density) {
        (ProgressiveTopBarMaterialHeightTrimDp + ProgressiveTopBarBottomClearanceDp)
            .dp
            .roundToPx()
    }
    // 只在高度真的变了才回调：调用方据此调整半透明层高度，重复上报会让测量来回跳。
    val reportedMaterialHeightPx = remember { intArrayOf(-1) }

    Layout(
        modifier = modifier,
        content = {
            Box { layers.Background(materialProgress, Modifier.matchParentSize()) }
            Box {
                CompositionLocalProvider(
                    LocalTopBarScrollProgress provides pageProgress,
                    LocalProgressiveTopBarMaterialHosted provides true,
                    LocalTopBarButtonMaterialProgress provides toolProgress,
                ) {
                    layers.Foreground {
                        // 前景和阴影绘制在背景录制层之外。
                        TopBarGlassShadowHost { Box(Modifier.fillMaxWidth(), content = content) }
                    }
                }
            }
        },
    ) { measurables, constraints ->
        val contentPlaceable = measurables[1].measure(constraints.copy(minHeight = 0))
        val width = contentPlaceable.width.coerceIn(constraints.minWidth, constraints.maxWidth)
        val height = contentPlaceable.height.coerceIn(constraints.minHeight, constraints.maxHeight)
        val heightMetrics = resolveProgressiveTopBarHeightMetrics(
            measuredTopBarHeightPx = height,
            statusBarHeightPx = statusBarHeightPx,
            minimumContentHeightPx = minimumContentHeightPx,
            materialHeightTrimPx = materialHeightTrimPx,
        )
        // 多行顶栏只让背景按上限铺；前景仍按完整内容高度，避免把分段条裁掉。
        val backgroundHeightPx = materialContentHeightLimit?.let { limit ->
            resolveProgressiveTopBarHeightMetrics(
                measuredTopBarHeightPx = with(density) { limit.roundToPx() }.coerceAtMost(height),
                statusBarHeightPx = statusBarHeightPx,
                minimumContentHeightPx = minimumContentHeightPx,
                materialHeightTrimPx = materialHeightTrimPx,
            ).materialHeightPx
        } ?: heightMetrics.materialHeightPx
        // 上报放在测量之后：高度由内容决定，调用方只是把外层半透明层撑高，不会反过来改内容。
        if (onMaterialHeightPx != null &&
            reportedMaterialHeightPx[0] != heightMetrics.materialHeightPx
        ) {
            reportedMaterialHeightPx[0] = heightMetrics.materialHeightPx
            onMaterialHeightPx(heightMetrics.materialHeightPx)
        }
        val backgroundPlaceable = measurables[0].measure(Constraints.fixed(width, backgroundHeightPx))
        layout(width, height) {
            backgroundPlaceable.placeRelative(0, 0)
            contentPlaceable.placeRelative(0, 0)
        }
    }
}

@file:OptIn(ThemeImplementation::class)
package com.aritxonly.teakui

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.Shape
import com.aritxonly.teakui.adapter.LocalThemeAdapter
import com.aritxonly.teakui.adapter.ThemeImplementation

// 普通容器直接绘制材质；自带表面的控件可消费标记，避免双层模糊和阴影。
private val systemMaterialElement = Modifier.composed { LocalThemeAdapter.current.systemMaterialSurface() }
private val interactiveMaterialElement = Modifier.composed {
    LocalThemeAdapter.current.interactiveSystemMaterialSurface()
}
private val materialMotionElement = Modifier.composed { LocalThemeAdapter.current.systemMaterialInteraction() }

fun Modifier.systemMaterial(): Modifier = systemMaterial(interactive = false)

/** 放在视频上方的控件面板。视频与 Compose 分层时无需录制视频帧。 */
@Composable
fun Modifier.teakVideoOverlaySurface(shape: Shape): Modifier = then(LocalThemeAdapter.current.videoOverlaySurface(shape, androidx.compose.ui.graphics.Color.Transparent))

/** COUI 可启用按压形变与跟手光斑，点击动作由控件负责。 */
fun Modifier.systemMaterial(interactive: Boolean): Modifier {
    if (any { it === interactiveMaterialElement }) return this
    if (!any { it === systemMaterialElement }) return then(if (interactive) interactiveMaterialElement else systemMaterialElement)
    if (!interactive) return this
    return foldIn<Modifier>(Modifier) { chain, element ->
        chain.then(if (element === systemMaterialElement) interactiveMaterialElement else element)
    }
}

@ThemeImplementation
fun Modifier.requestsSystemMaterial(): Boolean = any { it === systemMaterialElement || it === interactiveMaterialElement }

@ThemeImplementation
fun Modifier.requestsInteractiveSystemMaterial(): Boolean = any { it === interactiveMaterialElement }

/** 供自绘组件把材质外阴影放在裁剪层之外，透明度只影响投影。 */
@ThemeImplementation
@Composable
fun Modifier.systemMaterialShadow(
    shape: Shape,
    alpha: Float = 1f,
    alphaProvider: (() -> Float)? = null,
): Modifier = then(LocalThemeAdapter.current.systemMaterialShadow(shape, alpha, alphaProvider))

@ThemeImplementation
fun Modifier.consumeSystemMaterial(motionEnabled: Boolean = true): Modifier {
    if (!requestsSystemMaterial()) return this
    return foldIn<Modifier>(Modifier) { chain, element ->
        when {
            element === systemMaterialElement -> chain
            element === interactiveMaterialElement -> if (motionEnabled) chain.then(materialMotionElement) else chain
            else -> chain.then(element)
        }
    }
}

/**
 * 默认显示全部标签。设置可见项上限时使用正奇数。选项超过上限后，分段条支持拖动，并可通过 position 跟随分页进度。
 * [fullWidth] 让分段条铺满父级约束的宽度、按宽度分配所有标签，并忽略 [maxDisplay]。
 */
@Composable
fun TeakSegmentedBar(
    labels: List<String>,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    position: State<Float>? = null,
    maxDisplay: SegmentMaxDisplay = SegmentMaxDisplay.All,
    fullWidth: Boolean = false,
) {
    require(labels.size >= 2 && selected in labels.indices)
    val material = modifier.requestsSystemMaterial()
    val layout = modifier.consumeSystemMaterial().then(if (fullWidth) Modifier.fillMaxWidth() else Modifier)
    val overflow = maxDisplay.count.takeIf { !fullWidth && it < labels.size }
    LocalThemeAdapter.current.Segment(labels, selected, onSelect, layout, material, position, overflow, fullWidth)
}

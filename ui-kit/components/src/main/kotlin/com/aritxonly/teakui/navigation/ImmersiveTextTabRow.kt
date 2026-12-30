// 移植自 Deadliner 的 ImmersiveTextTabRow，保留首页指示器、材质渐变与点击反馈。
package com.aritxonly.teakui.navigation

import com.aritxonly.teakui.material.DefaultClickFeedback
import androidx.compose.runtime.getValue
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.sp
import com.aritxonly.teakui.material.TeakGlassRecipes
import com.aritxonly.teakui.chrome.LocalTopBarButtonMaterialProgress
import com.aritxonly.teakui.chrome.LocalTopBarScrollProgress
import com.aritxonly.teakui.material.HyperSegmentCapsule
import com.aritxonly.teakui.material.TeakGlassSurface
import com.aritxonly.teakui.material.teakGlassShadow
import com.aritxonly.teakui.material.LocalTeakBackdrop
import com.aritxonly.teakui.material.LocalTeakMaterialSpec
import top.yukonga.miuix.kmp.blur.Backdrop
import top.yukonga.miuix.kmp.theme.MiuixTheme

internal object ImmersiveTextTabRowDefaults {
    val Height = 42.dp
    val MaximumWidth = 420.dp
    val ContentPadding = 3.dp
}

internal fun resolveImmersiveTextTabIndex(
    selectedTabIndex: Int,
    tabCount: Int,
): Int = if (tabCount <= 0) 0 else selectedTabIndex.coerceIn(0, tabCount - 1)

internal fun resolveImmersiveTextTabMaterialProgress(
    explicitProgress: Float?,
    topBarProgress: Float,
    scrollProgress: Float?,
): Float {
    return (explicitProgress ?: maxOf(topBarProgress, scrollProgress ?: 0f)).coerceIn(0f, 1f)
}

internal fun resolveImmersiveTextTabContainerAlpha(
    isDark: Boolean,
    materialProgress: Float,
): Float {
    val restingAlpha = if (isDark) 0.74f else 0.82f
    return restingAlpha * (1f - materialProgress.coerceIn(0f, 1f) * 0.62f)
}

/** MIUIX text tabs that reveal soft glass in immersive mode and retain a container fallback. */
@Composable
fun ImmersiveTextTabRow(
    tabs: List<String>,
    selectedTabIndex: Int,
    onTabSelected: (Int) -> Unit,
    modifier: Modifier = Modifier,
    materialProgress: Float? = null,
    backdrop: Backdrop? = LocalTeakBackdrop.current,
    leadingControl: (@Composable () -> Unit)? = null,
) = ImmersiveTextTabRow(
    tabs, selectedTabIndex, onTabSelected, modifier, materialProgress, backdrop,
    fullWidth = false, leadingControl = leadingControl,
)

@Composable
fun ImmersiveTextTabRow(
    tabs: List<String>,
    selectedTabIndex: Int,
    onTabSelected: (Int) -> Unit,
    modifier: Modifier = Modifier,
    materialProgress: Float? = null,
    backdrop: Backdrop? = LocalTeakBackdrop.current,
    fullWidth: Boolean,
    position: State<Float>? = null,
    leadingControl: (@Composable () -> Unit)? = null,
) {
    if (tabs.isEmpty()) return

    val advancedMaterial = LocalTeakMaterialSpec.current
    val contentColor = MiuixTheme.colorScheme.onSurfaceContainer
    val isDark = contentColor.luminance() > 0.5f
    val selection = chromeSegmentSelection(contentColor)
    val resolvedMaterialProgress = com.aritxonly.teakui.chrome.topBarToolMaterialProgress(resolveImmersiveTextTabMaterialProgress(
        explicitProgress = materialProgress,
        topBarProgress = LocalTopBarButtonMaterialProgress.current.value,
        scrollProgress = LocalTopBarScrollProgress.current,
    ))
    val containerColor = MiuixTheme.colorScheme.surfaceContainer.copy(
        alpha = resolveImmersiveTextTabContainerAlpha(isDark, resolvedMaterialProgress),
    )
    val resolvedSelectedIndex = resolveImmersiveTextTabIndex(selectedTabIndex, tabs.size)
    val selectionPosition = position ?: animateFloatAsState(
        targetValue = resolvedSelectedIndex.toFloat(),
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioLowBouncy,
            stiffness = Spring.StiffnessMediumLow,
        ),
        label = "immersive_text_tab_selection_position",
    )

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(ImmersiveTextTabRowDefaults.Height),
        contentAlignment = Alignment.Center,
    ) {
        val trackWidth = if (fullWidth && constraints.hasBoundedWidth) Modifier
            else Modifier.widthIn(max = ImmersiveTextTabRowDefaults.MaximumWidth)
        Box(
            modifier = trackWidth
                .fillMaxWidth()
                .height(ImmersiveTextTabRowDefaults.Height),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(HyperSegmentCapsule)
                    .background(containerColor),
            )
            TeakGlassSurface(
                modifier = Modifier
                    .fillMaxSize()
                    .teakGlassShadow(
                        shape = HyperSegmentCapsule,
                        isDark = isDark,
                        alpha = resolvedMaterialProgress,
                    ),
                shape = HyperSegmentCapsule,
                recipe = TeakGlassRecipes.floatingNavigation(advancedMaterial.fineTuning),
                materialAlpha = resolvedMaterialProgress,
                backdrop = backdrop,
            ) {
                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(ImmersiveTextTabRowDefaults.ContentPadding),
                ) {
                    val leadingWidth = if (leadingControl == null) 0.dp else 42.dp
                    val itemWidth = (maxWidth - leadingWidth).coerceAtLeast(0.dp) / tabs.size
                    val indicatorColor = selection.indicator

                    Box(
                        modifier = Modifier
                            .offset {
                                val x = leadingWidth + itemWidth * selectionPosition.value
                                IntOffset(x.roundToPx(), 0)
                            }
                            .width(itemWidth)
                            .fillMaxHeight()
                            .clip(HyperSegmentCapsule)
                            .background(indicatorColor),
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .selectableGroup(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (leadingControl != null) Box(Modifier.width(leadingWidth), contentAlignment = Alignment.Center) { leadingControl() }
                        tabs.forEachIndexed { index, title ->
                            val selected = index == resolvedSelectedIndex
                            val textColor by animateColorAsState(
                                targetValue = if (selected) {
                                    selection.label
                                } else {
                                    contentColor.copy(alpha = 0.50f)
                                },
                                label = "immersive_text_tab_color_$index",
                            )
                            val interactionSource = remember { MutableInteractionSource() }

                            Box(
                                modifier = (if (fullWidth) Modifier.weight(1f) else Modifier.width(itemWidth))
                                    .fillMaxHeight()
                                    .clip(HyperSegmentCapsule)
                                    .selectable(
                                        selected = selected,
                                        role = Role.Tab,
                                        interactionSource = interactionSource,
                                        indication = DefaultClickFeedback,
                                        onClick = { onTabSelected(index) },
                                    ),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = title,
                                    color = textColor,
                                    style = MaterialTheme.typography.labelLarge.copy(
                                        fontSize = 14.sp,
                                        lineHeight = 16.sp,
                                    ),
                                    fontWeight = if (selected) {
                                        FontWeight.Medium
                                    } else {
                                        FontWeight.Normal
                                    },
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

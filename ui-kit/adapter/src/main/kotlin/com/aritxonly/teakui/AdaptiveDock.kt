@file:OptIn(com.aritxonly.teakui.adapter.ThemeImplementation::class)
package com.aritxonly.teakui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.dp
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import com.aritxonly.teakui.adapter.LocalThemeAdapter

val LocalAdaptiveDockHeight = staticCompositionLocalOf { 52.dp }

/** 首页导航项；badge 为 null 时隐藏，为空时显示圆点。 */
data class AdaptiveDockItem(
    val key: String,
    val label: String,
    val icon: ImageVector,
    val selectedIcon: ImageVector = icon,
    val enabled: Boolean = true,
    val badge: String? = null,
    val iconScale: Float = 1f,
)

@Composable
fun AdaptiveDock(
    items: List<AdaptiveDockItem>, selectedKey: String, onSelect: (String) -> Unit,
    modifier: Modifier = Modifier, selectedColor: Color = Color.Unspecified,
    action: (@Composable () -> Unit)? = null,
) {
    // 导航胶囊和独立按钮各自持有表面；整行只传布局修饰符，保留两者之间的透明间隙。
    LocalThemeAdapter.current.AdaptiveDock(items, selectedKey, onSelect,
        modifier.consumeSystemMaterial(motionEnabled = false), selectedColor, action)
}

/** 分别处理点击和拖动选择；旧入口仍将两者交给 onSelect。 */
@Composable
fun AdaptiveDock(
    items: List<AdaptiveDockItem>, selectedKey: String, onSelect: (String) -> Unit,
    modifier: Modifier = Modifier, selectedColor: Color = Color.Unspecified,
    onDragSelect: (String) -> Unit, action: (@Composable () -> Unit)? = null,
) {
    LocalThemeAdapter.current.AdaptiveDock(items, selectedKey, onSelect,
        modifier.consumeSystemMaterial(motionEnabled = false), selectedColor, onDragSelect, action)
}

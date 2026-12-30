package com.aritxonly.teakui.hyper

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aritxonly.teakui.chrome.teakClassicBarGlass
import com.aritxonly.teakui.material.TeakGlassSurface
import com.aritxonly.teakui.systemMaterial
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.basic.SearchCleanup
import top.yukonga.miuix.kmp.icon.extended.Search
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
internal fun HyperSearchDock(
    query: String, active: Boolean, hint: String, onActivate: () -> Unit,
    onQueryChange: (String) -> Unit, onSearch: (String) -> Unit, compact: Boolean, modifier: Modifier,
) {
    val input: @Composable () -> Unit = {
        HyperSearchInput(query, active, hint, onActivate, onQueryChange, onSearch, compact,
            Modifier.fillMaxWidth().heightIn(min = if (compact) 44.dp else 48.dp))
    }
    if (compact) {
        Box(modifier) {
            Box(Modifier.matchParentSize().teakClassicBarGlass())
            Box(Modifier.matchParentSize().background(MiuixTheme.colorScheme.surfaceContainer.copy(alpha = 0.62f)))
            Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)) { input() }
        }
    } else {
        TeakGlassSurface(modifier.padding(horizontal = 16.dp, vertical = 8.dp).systemMaterial(), neutralChrome = true) {
            // 尺寸动画自带矩形裁剪，只包住内容，让胶囊的主题投影可以向外绘制。
            Box(Modifier.fillMaxWidth().animateContentSize()) { input() }
        }
    }
}

/** Hyper 保留 bdFun 收起时的按钮语义，以及取得焦点后仍可见的搜索范围提示。 */
@Composable
private fun HyperSearchInput(
    query: String, active: Boolean, hint: String, onActivate: () -> Unit,
    onQueryChange: (String) -> Unit, onSearch: (String) -> Unit, compact: Boolean, modifier: Modifier,
) {
    val colors = MiuixTheme.colorScheme
    Row(
        modifier.then(if (active) Modifier else Modifier.clickable(role = Role.Button, onClick = onActivate))
            .padding(horizontal = if (compact) 4.dp else 18.dp, vertical = if (compact) 0.dp else 12.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(MiuixIcons.Regular.Search, contentDescription = null, modifier = Modifier.size(20.dp), tint = colors.onSurface)
        if (!active) {
            Text(hint, color = colors.onSurfaceVariantSummary)
        } else {
            val focus = remember { FocusRequester() }
            val keyboard = LocalSoftwareKeyboardController.current
            LaunchedEffect(Unit) {
                focus.requestFocus()
                keyboard?.show()
            }
            BasicTextField(
                value = query, onValueChange = onQueryChange, singleLine = true,
                modifier = Modifier.fillMaxWidth().focusRequester(focus),
                textStyle = TextStyle(color = colors.onSurface, fontSize = 16.sp),
                cursorBrush = SolidColor(colors.primary),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { onSearch(query) }),
                decorationBox = { innerTextField ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.weight(1f)) {
                            if (query.isEmpty()) Text(hint, color = colors.onSurfaceVariantSummary)
                            innerTextField()
                        }
                        if (query.isNotEmpty()) {
                            Icon(MiuixIcons.Basic.SearchCleanup, contentDescription = "清空搜索",
                                modifier = Modifier.size(18.dp).clickable(role = Role.Button) { onQueryChange("") },
                                tint = colors.onSurfaceVariantSummary)
                        }
                    }
                },
            )
        }
    }
}

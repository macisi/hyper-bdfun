@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.aritxonly.teakui.chrome

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import top.yukonga.miuix.kmp.basic.ScrollBehavior
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TopAppBarDefaults
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** App-owned fixed variant of MIUIX 0.9.4-rc01; retains the surrounding glass host. */
@Composable
fun WideFoldTopAppBar(
    title: String,
    subtitle: String = "",
    modifier: Modifier = Modifier,
    navigationIcon: (@Composable () -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
    titleColor: Color = MiuixTheme.colorScheme.onSurface,
    subtitleColor: Color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
    titleTextStyle: TextStyle = MiuixTheme.textStyles.title2,
    bottomContent: @Composable () -> Unit = {},
    /** 搜索覆盖层的小标题，与 [title] 按 [overlayTitleProgress] 交叉淡出。 */
    overlayTitle: String? = null,
    overlayTitleProgress: Float = 0f,
) {
    Column(modifier.fillMaxWidth()
        .windowInsetsPadding(WindowInsets.statusBarsIgnoringVisibility.only(WindowInsetsSides.Top))) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = TopAppBarDefaults.CollapsedHeight)
                .padding(start = TopAppBarDefaults.NavigationIconPadding,
                    end = TeakChromeDefaults.TopOverlayHorizontalPadding),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            navigationIcon?.invoke()
            Column(Modifier.weight(1f).padding(horizontal = 12.dp, vertical = 4.dp)) {
                if (title.isNotEmpty() || overlayTitle != null) {
                    val progress = overlayTitleProgress.coerceIn(0f, 1f)
                    Box {
                        if (title.isNotEmpty()) Text(title, color = titleColor, style = titleTextStyle,
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .graphicsLayer { alpha = 1f - progress }
                                .semantics { heading() })
                        if (overlayTitle != null && progress > 0.001f) {
                            Text(overlayTitle, color = titleColor, style = titleTextStyle,
                                maxLines = 1, overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .graphicsLayer { alpha = progress }
                                    .semantics { heading() })
                        }
                    }
                }
                if (subtitle.isNotEmpty()) {
                    Text(subtitle, color = subtitleColor, style = MiuixTheme.textStyles.footnote1,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(TeakChromeDefaults.TopOverlayItemSpacing),
                verticalAlignment = Alignment.CenterVertically, content = actions)
        }
        bottomContent()
    }
}

/** Same call shape used by the modern list, with the upstream compact behavior intact. */
@Composable
fun AdaptiveMiuixTopAppBar(
    title: String,
    largeTitle: String = title,
    modifier: Modifier = Modifier,
    color: Color = MiuixTheme.colorScheme.surface,
    scrollBehavior: ScrollBehavior? = null,
    navigationIcon: @Composable () -> Unit = {},
    actions: @Composable RowScope.() -> Unit = {},
    bottomContent: @Composable () -> Unit = {},
) = AdaptiveMiuixTopAppBar(title, largeTitle, modifier, color, scrollBehavior, navigationIcon, actions, bottomContent, subtitle = "")

@Composable
fun AdaptiveMiuixTopAppBar(
    title: String,
    largeTitle: String = title,
    modifier: Modifier = Modifier,
    color: Color = MiuixTheme.colorScheme.surface,
    scrollBehavior: ScrollBehavior? = null,
    navigationIcon: @Composable () -> Unit = {},
    actions: @Composable RowScope.() -> Unit = {},
    bottomContent: @Composable () -> Unit = {},
    subtitle: String,
) {
    if (isWideFoldTopBar()) {
        WideFoldTopAppBar(title = largeTitle, subtitle = subtitle, modifier = modifier.background(color),
            navigationIcon = navigationIcon, actions = actions, bottomContent = bottomContent)
    } else {
        top.yukonga.miuix.kmp.basic.TopAppBar(title = title, largeTitle = largeTitle, subtitle = subtitle,
            modifier = modifier, color = color, scrollBehavior = scrollBehavior,
            navigationIcon = navigationIcon, actions = actions, bottomContent = bottomContent)
    }
}

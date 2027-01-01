package com.aritxonly.bdfun.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aritxonly.bdfun.feature.mine.application.MinePreviewSection
import com.aritxonly.bdfun.presentation.common.FullBleedRow
import com.aritxonly.bdfun.presentation.pgc.BangumiCardItem
import com.aritxonly.bdfun.presentation.pgc.openBangumi
import com.aritxonly.teakui.icons.AdaptiveTeakUIIcons.Companion.current as teakIcons
import com.aritxonly.teakui.icons.AppGlyph
import com.aritxonly.teakui.teakContainerShape
import com.aritxonly.teakui.theme.TeakUiStyle
import top.yukonga.miuix.kmp.basic.InfiniteProgressIndicator
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** 「我的」页内联追番/追剧预览卡：不采样 layerBackdrop，遵循 MineScreen RenderNode 约束。 */
@Composable
internal fun MinePgcPreviewCard(
    section: MinePreviewSection,
    navigation: MineNavigation,
    onRetry: () -> Unit,
) {
    val colors = MiuixTheme.colorScheme
    val context = LocalContext.current
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    val activeItems = if (selectedTab == 0) section.bangumi else section.cinema
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text("追番与追剧", fontSize = 12.sp, color = colors.onBackgroundVariant)
            MinePgcTabPill(
                label = if (section.bangumiTotal > 0) "追番 ${section.bangumiTotal}" else "追番",
                selected = selectedTab == 0,
            ) { selectedTab = 0 }
            MinePgcTabPill(
                label = if (section.cinemaTotal > 0) "追剧 ${section.cinemaTotal}" else "追剧",
                selected = selectedTab == 1,
            ) { selectedTab = 1 }
            Spacer(Modifier.weight(1f))
            Row(
                modifier = Modifier.clickable(interactionSource = null, indication = null) { navigation.onOpenPgcFollow(selectedTab) },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("查看全部", fontSize = 12.sp, color = colors.onBackgroundVariant)
                Spacer(Modifier.width(4.dp))
                AppGlyph(teakIcons.ChevronForward, colors.onBackgroundVariant, size = 14.dp)
            }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(TeakUiStyle.design.cardShape(teakContainerShape(22.dp)))
                .background(colors.surfaceContainer)
                .padding(vertical = 12.dp),
        ) {
            when {
                section.loading && activeItems.isEmpty() -> Box(
                    Modifier.fillMaxWidth().height(120.dp),
                    contentAlignment = Alignment.Center,
                ) { InfiniteProgressIndicator(size = 22.dp, strokeWidth = 2.dp) }
                section.error != null && activeItems.isEmpty() -> Box(
                    Modifier.fillMaxWidth().height(88.dp).clickable(onClick = onRetry),
                    contentAlignment = Alignment.Center,
                ) { Text("加载失败，点击重试", fontSize = 12.sp, color = colors.onBackgroundVariant) }
                activeItems.isEmpty() -> Box(
                    Modifier.fillMaxWidth().height(72.dp),
                    contentAlignment = Alignment.Center,
                ) { Text(if (selectedTab == 0) "还没有追番" else "还没有追剧", fontSize = 12.sp, color = colors.onBackgroundVariant) }
                else -> FullBleedRow(
                    sidePadding = 12.dp,
                    endPadding = 12.dp,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalPadding = 1.dp,
                ) {
                    items(activeItems, key = { it.seasonId }) { item ->
                        Box(Modifier.width(104.dp)) {
                            BangumiCardItem(item) { openBangumi(context, item.seasonId) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MinePgcTabPill(label: String, selected: Boolean, onClick: () -> Unit) {
    val colors = MiuixTheme.colorScheme
    Text(
        text = label,
        color = if (selected) colors.onPrimary else colors.onBackgroundVariant,
        fontSize = 11.sp,
        fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
        modifier = Modifier
            .clip(CircleShape)
            .background(if (selected) colors.primary else colors.surfaceContainer)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 4.dp),
    )
}

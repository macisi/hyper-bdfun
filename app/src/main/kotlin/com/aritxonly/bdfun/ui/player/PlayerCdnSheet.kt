package com.aritxonly.bdfun.ui

import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aritxonly.bdfun.design.HyperActionSheet
import com.aritxonly.bdfun.design.HyperSheetCard
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 播放器「更多」里的 CDN 设置。
 *
 * 只在这里创建 [com.aritxonly.bdfun.feature.settings.application.CdnSettingsStateHolder]：
 * 打开面板才 probe()，关掉就 close()。所以「更多」本身展开时不会产生任何测速流量。
 */
@Composable
internal fun PlayerCdnSheet(
    visible: Boolean,
    onDismiss: () -> Unit,
    cdn: com.aritxonly.bdfun.feature.settings.application.CdnSettingsStateHolder,
    maxBodyHeight: androidx.compose.ui.unit.Dp = 480.dp,
) {
    val state by cdn.state.collectAsStateWithLifecycle()
    val settings = LocalVideoPageState.current.settings
    val scope = rememberCoroutineScope()
    // 只有用户点开 CDN 设置才测速；1 小时内有结果会直接复用缓存，不重复下载样本。
    LaunchedEffect(visible) { if (visible) cdn.probe() }
    HyperActionSheet(
        visible = visible,
        onDismiss = onDismiss,
        title = "CDN 设置",
        maxBodyHeight = maxBodyHeight,
        enableWindowBlur = false,
        wrapContent = true,
        contentFadeHeight = 12.dp,
    ) {
        Column(Modifier.fillMaxWidth()) {
            Text(
                text = "仅切换下载节点，下一次起播生效。打开本面板才会测速。",
                color = MiuixTheme.colorScheme.onBackgroundVariant,
                fontSize = 12.5.sp,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp),
            )
            Spacer(Modifier.height(6.dp))
            HyperSheetCard {
                val selected = cdn.selectedIndex(settings.cdnService)
                cdn.services.forEachIndexed { index, service ->
                    ActionSheetRow(
                        label = (state.labels.getOrNull(index) ?: service.label) +
                            if (index == selected) "  · 当前" else "",
                    ) {
                        settings.cdnService = service.id
                    }
                }
                ActionSheetRow(label = "重新测速（约 1 分钟）") {
                    scope.launch { cdn.probe(force = true) }
                }
            }
        }
    }
}

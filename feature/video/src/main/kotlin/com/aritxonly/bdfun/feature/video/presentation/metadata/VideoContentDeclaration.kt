package com.aritxonly.bdfun.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aritxonly.bdfun.core.model.video.VideoDetail
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** 内容声明/风险提示行：文案由接口 argue_info 下发（AI 生成、危险行为、医学免责、个人观点等），有说明链接时整行可点。 */
@Composable
internal fun VideoContentDeclaration(detail: VideoDetail?, horizontalPadding: Dp = 0.dp) {
    val declaration = detail?.takeIf { it.argueMsg.isNotBlank() } ?: return
    val uriHandler = LocalUriHandler.current
    val link = declaration.argueLink.takeIf {
        it.startsWith("https://") || it.startsWith("http://")
    }
    Text(
        text = declaration.argueMsg,
        color = MiuixTheme.colorScheme.onBackgroundVariant,
        fontSize = 12.sp,
        modifier = Modifier
            .padding(horizontal = horizontalPadding, vertical = 2.dp)
            .then(
                if (link != null) {
                    Modifier.clickable(
                        interactionSource = null,
                        indication = null,
                    ) { runCatching { uriHandler.openUri(link) } }
                } else {
                    Modifier
                },
            ),
    )
}

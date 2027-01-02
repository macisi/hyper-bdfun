package com.aritxonly.bdfun.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aritxonly.bdfun.core.model.video.VideoDetail
import com.aritxonly.teakui.icons.AppGlyph
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Report
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** 内容声明/风险提示：挂在 BV 号右侧，文案由接口 argue_info 下发（AI 生成、危险行为、医学免责、个人观点等），有说明链接时整块可点。 */
@Composable
internal fun VideoContentDeclaration(detail: VideoDetail?, modifier: Modifier = Modifier) {
    val declaration = detail?.takeIf { it.argueMsg.isNotBlank() } ?: return
    val uriHandler = LocalUriHandler.current
    val link = declaration.argueLink.takeIf {
        it.startsWith("https://") || it.startsWith("http://")
    }
    val tint = MiuixTheme.colorScheme.onBackgroundVariant
    Row(
        modifier = modifier.then(
            if (link != null) {
                Modifier.clickable(
                    interactionSource = null,
                    indication = null,
                ) { runCatching { uriHandler.openUri(link) } }
            } else {
                Modifier
            },
        ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AppGlyph(
            MiuixIcons.Symbol.Report,
            tint = tint,
            size = 14.dp,
        )
        Spacer(Modifier.width(2.dp))
        Text(
            text = declaration.argueMsg,
            color = tint,
            fontSize = 12.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

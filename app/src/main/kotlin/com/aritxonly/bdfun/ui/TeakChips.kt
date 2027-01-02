package com.aritxonly.bdfun.ui

import com.aritxonly.teakui.material.teakContentControlShadow
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aritxonly.bdfun.design.LocalBdFunTokens
import com.aritxonly.teakui.material.TeakGlassRecipes
import com.aritxonly.teakui.material.TeakGlassSurface
import com.aritxonly.teakui.material.LocalTeakBackdrop
import com.aritxonly.teakui.material.LocalTeakMaterialSpec
import com.kyant.shapes.Capsule
import top.yukonga.miuix.kmp.theme.MiuixTheme

enum class MenuGlyphKind { Reply, Copy, Report, Block, Delete, Coin, Star }

/** UP 标识：首页卡片与评论区共用同一套样式。 */
@Composable
fun UpBadge() = RoleBadge("UP")

/**
 * 「主播」标识：和 UP 标识同一个组件、同一套颜色/字号，只换文字。
 * 直播卡片上的主播名前缀用它，保证两处视觉一致。
 */
@Composable
fun AnchorBadge() = RoleBadge("主播")

/** 身份小胶囊的统一实现：UP / 主播 默认消费浅色品牌容器底色与无障碍主色文字，自定义色调时保留原色。 */
@Composable
fun RoleBadge(
    text: String,
    color: Color = Color.Unspecified,
    modifier: Modifier = Modifier,
    backgroundAlpha: Float = 0.14f,
    textColor: Color = Color.Unspecified,
    fontSize: androidx.compose.ui.unit.TextUnit = 9.sp,
) {
    val tokens = LocalBdFunTokens.current
    val useBrandSemantic = color == Color.Unspecified
    val resolvedBg = if (useBrandSemantic) tokens.brandContainer else color.copy(alpha = backgroundAlpha)
    val resolvedText = when {
        textColor != Color.Unspecified -> textColor
        useBrandSemantic -> tokens.onBrandContainer
        else -> color
    }
    Box(
        modifier = modifier
            .clip(Capsule())
            .background(resolvedBg)
            .padding(horizontal = 4.dp, vertical = 1.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            color = resolvedText,
            fontSize = fontSize,
            lineHeight = if (fontSize == 9.sp) 10.sp else fontSize * 1.2f,
            style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
        )
    }
}

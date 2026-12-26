package com.aritxonly.bdfun.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aritxonly.bdfun.design.HyperCornerShape

val FullscreenOptionPanelFill = Color.White.copy(alpha = 0.055f)
internal val PanelContentHorizontalInset = 12.dp
internal val PanelContentVerticalInset = 10.dp

/**
 * 全屏二级面板统一的深色磨砂底面：
 * 左侧/顶侧保留轻微透底承接 `SurfaceView` 区域高斯模糊，向右/向下平滑过渡到不透明深灰底，
 * 避免 16:9 视频在超宽屏右侧留黑边时，视频模糊区在画面边缘硬截断形成竖向接缝。
 */
internal fun Modifier.fullscreenPanelBackdrop(
    shape: Shape,
    portrait: Boolean,
): Modifier {
    val fill = if (portrait) {
        Brush.verticalGradient(
            0.0f to Color(0xD817191F),
            0.30f to Color(0xF016181E),
            0.55f to Color(0xFC15171D),
            0.72f to Color(0xFF15171D),
            1.0f to Color(0xFF15171D),
        )
    } else {
        Brush.horizontalGradient(
            0.0f to Color(0xD817191F),
            0.28f to Color(0xF016181E),
            0.48f to Color(0xFC15171D),
            0.65f to Color(0xFF15171D),
            1.0f to Color(0xFF15171D),
        )
    }
    val rim = if (portrait) {
        Brush.verticalGradient(
            0.0f to Color.White.copy(alpha = 0.14f),
            0.12f to Color.White.copy(alpha = 0.04f),
            0.35f to Color.Transparent,
        )
    } else {
        Brush.horizontalGradient(
            0.0f to Color.White.copy(alpha = 0.14f),
            0.12f to Color.White.copy(alpha = 0.04f),
            0.35f to Color.Transparent,
        )
    }
    return this
        .clip(shape)
        .background(fill, shape)
        .border(0.75.dp, rim, shape)
}

@Composable
internal fun PanelHeader(title: String, onClose: () -> Unit) {

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            color = Color.White,
            fontSize = 20.sp,
            fontWeight = FontWeight.Medium,
        )
        Spacer(Modifier.weight(1f))
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .clickable(interactionSource = null, indication = null, onClick = onClose),
            contentAlignment = Alignment.Center,
        ) {
            CloseGlyph()
        }
    }
}

@Composable
internal fun PanelCard(
    title: String,
    maxContentHeight: androidx.compose.ui.unit.Dp? = null,
    centerVertically: Boolean = false,
    modifier: Modifier = Modifier.fillMaxSize(),
    edgeToEdgeContent: Boolean = false,
    headerActions: @Composable () -> Unit = {},
    content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit,
) {

    Column(modifier = modifier) {
        if (centerVertically) Spacer(Modifier.weight(1f))
        Row(Modifier.fillMaxWidth().padding(start = 4.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(title, color = Color.White.copy(alpha = 0.92f), fontSize = 16.sp,
                fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
            headerActions()
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .then(if (maxContentHeight == null) Modifier.weight(1f) else Modifier.heightIn(max = maxContentHeight))
                .clip(HyperCornerShape(16.dp))
                .background(FullscreenOptionPanelFill)
                .then(
                    if (edgeToEdgeContent) Modifier
                    else Modifier.padding(horizontal = PanelContentHorizontalInset, vertical = PanelContentVerticalInset),
                ),
            content = content,
        )
        if (centerVertically) Spacer(Modifier.weight(1f))
    }
}

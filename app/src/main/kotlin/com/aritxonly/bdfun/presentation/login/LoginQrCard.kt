package com.aritxonly.bdfun.ui

import com.aritxonly.teakui.TeakContainer
import android.graphics.Bitmap
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import top.yukonga.miuix.kmp.theme.MiuixTheme


@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun LoginQrCard(bitmap: Bitmap?, loading: Boolean, saveQr: () -> Unit) {
    val colors = MiuixTheme.colorScheme
    TeakContainer(
        color = colors.surfaceContainerHigh,
        modifier = Modifier
            .size(240.dp)
            // 长按二维码也能保存
            .combinedClickable(
                interactionSource = null,
                indication = null,
                onClick = {},
                onLongClick = { saveQr() },
            ),
        contentAlignment = Alignment.Center,
    ) {
        val image = bitmap
        if (image != null) {
            Image(
                bitmap = image.asImageBitmap(),
                contentDescription = "登录二维码",
                modifier = Modifier
                    .size(208.dp)
                    .clip(ContinuousCornerShape(12.dp)),
            )
        } else if (loading) {
            top.yukonga.miuix.kmp.basic.InfiniteProgressIndicator(
                modifier = Modifier.size(28.dp),
                color = colors.primary,
            )
        }
    }

    Spacer(Modifier.height(12.dp))
    LoginActionButton("保存二维码", enabled = bitmap != null, onClick = saveQr)
}

@Composable
internal fun LoginActionButton(label: String, enabled: Boolean, onClick: () -> Unit) {
    val colors = MiuixTheme.colorScheme
    Box(
        modifier = Modifier
            .clip(ContinuousCornerShape(50.dp))
            .background(if (enabled) colors.primary else colors.surfaceContainerHigh)
            .clickable(
                enabled = enabled,
                interactionSource = null,
                indication = null,
                onClick = onClick,
            )
            .padding(horizontal = 22.dp, vertical = 8.dp),
    ) {
        Text(
            text = label,
            color = if (enabled) colors.onPrimary else colors.onBackgroundVariant,
            fontSize = 13.sp,
            fontWeight = FontWeight.Normal,
        )
    }
}

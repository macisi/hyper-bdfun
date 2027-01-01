package com.aritxonly.bdfun.presentation.localvideo

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aritxonly.teakui.icons.AdaptiveTeakUIIcons.Companion.current as teakIcons
import com.kyant.shapes.Capsule

@Composable
internal fun LocalVideoCastingOverlay(
    title: String,
    deviceName: String,
    onBack: () -> Unit,
    onSwitchDevice: () -> Unit,
    onStopCast: () -> Unit,
) {
    Box(Modifier.fillMaxSize().background(Color(0xF2101014))) {
        Row(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .statusBarsPadding()
                .displayCutoutPadding()
                .padding(horizontal = 10.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier.size(40.dp).clip(CircleShape).clickable(onClick = onBack),
                contentAlignment = Alignment.Center,
            ) {
                Icon(teakIcons.ChevronBackward, "返回", Modifier.size(24.dp), Color.White)
            }
            Spacer(Modifier.width(4.dp))
            Text(
                text = title,
                color = Color.White,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
        }
        Column(
            modifier = Modifier.align(Alignment.Center).padding(horizontal = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            val accent = localOverlayAccent()
            Box(
                modifier = Modifier
                    .size(76.dp)
                    .clip(CircleShape)
                    .background(accent.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(teakIcons.ScreenMirroring, null, Modifier.size(38.dp), accent)
            }
            Spacer(Modifier.height(18.dp))
            Text(
                text = "正在投屏至：$deviceName",
                color = Color.White,
                fontSize = 17.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = "保持应用运行以持续推流",
                color = Color.White.copy(alpha = 0.62f),
                fontSize = 13.sp,
            )
            Spacer(Modifier.height(26.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                LocalActionPill("切换设备", primary = false, onClick = onSwitchDevice)
                LocalActionPill("退出投屏", primary = true, onClick = onStopCast)
            }
        }
    }
}

@Composable
internal fun LocalActionPill(label: String, primary: Boolean, onClick: () -> Unit) {
    val accent = localOverlayAccent()
    val labelColor = if (primary) com.aritxonly.bdfun.design.contrastOnAccent(accent) else Color.White
    Box(
        modifier = Modifier
            .clip(Capsule())
            .background(if (primary) accent else Color.White.copy(alpha = 0.16f))
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, color = labelColor, fontSize = 13.5.sp, fontWeight = FontWeight.Medium)
    }
}

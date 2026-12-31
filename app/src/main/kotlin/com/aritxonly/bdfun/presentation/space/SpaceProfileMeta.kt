package com.aritxonly.bdfun

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp

/** 窄屏与宽屏共用的 UID/属地单行元信息：属地放左侧，与 UID 留小间距、不放分隔符。 */
@Composable
internal fun SpaceProfileMetaLine(
    mid: Long,
    ipLocation: String,
    color: Color,
    fontSize: TextUnit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (ipLocation.isNotBlank()) Text("IP属地：$ipLocation", color = color, fontSize = fontSize)
        Text("UID：$mid", color = color, fontSize = fontSize)
    }
}

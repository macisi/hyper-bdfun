package com.aritxonly.bdfun.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aritxonly.bdfun.core.model.library.FavoriteFolder
import com.aritxonly.teakui.chrome.TeakLargeTitle
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 收藏夹详情页头部：大标题与吸顶小标题都取收藏夹名称，副信息补数量、公开状态与简介。
 * 简介为空时只保留数量/公开行，避免空白占位把视频列表推低。
 */
@Composable
internal fun LibraryFavoriteDetailHeader(folder: FavoriteFolder) {
    val colors = MiuixTheme.colorScheme
    val hasIntro = folder.intro.isNotBlank()
    val visibility = when (folder.isPublic) {
        true -> " · 公开"
        false -> " · 私密"
        null -> ""
    }
    Column(Modifier.fillMaxWidth()) {
        TeakLargeTitle(title = folder.title, modifier = Modifier.padding(bottom = 4.dp))
        Text(
            "${folder.count} 个内容$visibility",
            color = colors.onSurfaceVariantSummary,
            fontSize = 13.sp,
            modifier = Modifier.padding(start = 14.dp, end = 10.dp, bottom = if (hasIntro) 4.dp else 10.dp),
        )
        if (hasIntro) {
            Text(
                folder.intro,
                color = colors.onSurfaceVariantSummary,
                fontSize = 13.sp,
                lineHeight = 18.sp,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = 14.dp, end = 10.dp, bottom = 10.dp),
            )
        }
    }
}

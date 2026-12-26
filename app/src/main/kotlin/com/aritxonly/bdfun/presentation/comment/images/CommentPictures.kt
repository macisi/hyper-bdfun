package com.aritxonly.bdfun.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import top.yukonga.miuix.kmp.theme.MiuixTheme
import com.aritxonly.bdfun.design.HyperCornerShape

@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
internal fun CommentPictures(urls: List<String>, onOpen: (Int, PhotoOrigin, Float, List<PhotoOrigin?>) -> Unit) {
    val colors = MiuixTheme.colorScheme
    val density = LocalDensity.current
    val radiusPx = with(density) { CommentPictureRadius.toPx() }
    val photo = LocalPhotoViewer.current
    // 缩略图在窗口里的矩形要交给查看器做共享元素入场，所以这里逐张记录。
    val coordinates = remember(urls) { arrayOfNulls<LayoutCoordinates>(urls.size) }
    // 3 张以上不再只显示前 3 张 + “+N”，而是全部铺出来并在窄屏自动换行。
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        urls.forEachIndexed { index, url ->
            var ratio by remember(url) { mutableFloatStateOf(0f) }
            val pictureSize = if (urls.size == 1) Modifier.fillMaxWidth(commentSingleImageWidthFraction(ratio)).aspectRatio(feedSingleImageAspect(ratio.toDouble()))
                else Modifier.size(96.dp)
            AsyncImage(
                // 单图按宽高比限制显示宽度，多图保留 96dp 方格。
                model = rememberImageRequest(
                    com.aritxonly.bdfun.core.common.biliImageThumbUrl(url, if (urls.size == 1) 720 else 240),
                ),
                contentDescription = "查看评论图片 ${index + 1}/${urls.size}",
                contentScale = ContentScale.Crop,
                onSuccess = {
                    val image = it.result.image
                    PhotoThumbCache.put(url, image.toPhotoBitmapOrNull())
                    if (image.width > 0 && image.height > 0)
                        ratio = image.width.toFloat() / image.height
                },
                modifier = Modifier
                    .then(pictureSize)
                    // 仅在绘制阶段隐藏正被形变层接管的原图及其底色，避免超长/超宽图收窄时重影穿帮。
                    .graphicsLayer {
                        val h = photo.hiddenThumb
                        alpha = if (h != null && h.images === urls && h.url == url) 0f else 1f
                    }
                    .clip(HyperCornerShape(CommentPictureRadius))
                    .background(colors.surfaceContainerHigh)
                    .onPlaced { coordinates[index] = it }
                    .clickable(interactionSource = null, indication = null) {
                        val origins = coordinates.map { it?.toPhotoOrigin() }
                        val tapped = origins[index] ?: PhotoOrigin(Rect.Zero)
                        onOpen(index, tapped, radiusPx, origins)
                    },
            )
        }
    }
}

private val CommentPictureRadius = 8.dp

internal fun commentSingleImageWidthFraction(ratio: Float): Float = when {
    ratio <= 0f -> 1f
    ratio < 0.9f -> 0.6f
    ratio <= 1.1f -> 0.8f
    else -> 1f
}

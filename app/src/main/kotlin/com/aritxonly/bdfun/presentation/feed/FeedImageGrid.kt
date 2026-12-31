package com.aritxonly.bdfun.ui

import com.aritxonly.teakui.teakContainerShape
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import top.yukonga.miuix.kmp.theme.MiuixTheme

private val SingleImageMaxHeight = 380.dp
private const val LongImageAspectThreshold = 0.55

@Composable
internal fun FeedImageGrid(
    images: List<String>,
    imageAspectRatios: Map<String, Double?>,
    /** origins 与 images 同序：查看器靠它把每一页分别收拢回自己的缩略图。 */
    onOpen: (Int, PhotoOrigin, Float, List<PhotoOrigin?>) -> Unit,
) {
    if (images.isEmpty()) return
    // 点击时从坐标对象取实时边界，无需监听所有祖先的位置变化。
    val coords = remember(images) { arrayOfNulls<LayoutCoordinates>(images.size) }
    if (images.size == 1) {
        FeedSingleImage(images, imageAspectRatios, coords, onOpen)
    } else {
        FeedMultiImageGrid(images, imageAspectRatios, coords, onOpen)
    }
}

@Composable
private fun FeedSingleImage(
    images: List<String>,
    imageAspectRatios: Map<String, Double?>,
    coords: Array<LayoutCoordinates?>,
    onOpen: (Int, PhotoOrigin, Float, List<PhotoOrigin?>) -> Unit,
) {
    val colors = MiuixTheme.colorScheme
    val singleRadiusPx = with(androidx.compose.ui.platform.LocalDensity.current) { 12.dp.toPx() }
    val url = images.first()
    val originalRatio = imageAspectRatios[url]
    var measuredRatio by remember(url) { mutableFloatStateOf(0f) }
    val effectiveRatio = originalRatio ?: measuredRatio.toDouble()
    val aspect = feedSingleImageAspect(effectiveRatio)
    val isLongImage = effectiveRatio.isFinite() && effectiveRatio > 0.0 && effectiveRatio < LongImageAspectThreshold
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        // 宽屏瀑布流单张竖长图限制最大高度，避免一图撑满整列。
        val targetHeight = (maxWidth / aspect).coerceAtMost(SingleImageMaxHeight)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(targetHeight)
                .photoViewerThumb(images, index = 0)
                .clip(teakContainerShape(12.dp))
                .background(colors.surfaceContainerHigh)
                .onPlaced { coords[0] = it }
                .clickable(interactionSource = null, indication = null) {
                    val tapped = coords[0]?.toPhotoOrigin() ?: PhotoOrigin(Rect.Zero)
                    onOpen(0, tapped, singleRadiusPx, listOf(tapped))
                },
        ) {
            AsyncImage(
                // 列表里只要一张裁好的缩略图；交给查看器的是原始 url（不裁切）。
                model = rememberImageRequest(biliImageGridUrl(url)),
                contentDescription = "查看图片 1/1",
                contentScale = ContentScale.Crop,
                onSuccess = { result ->
                    val image = result.result.image
                    PhotoThumbCache.put(url, image.toPhotoBitmapOrNull())
                    if (originalRatio == null && image.height > 0) {
                        measuredRatio = image.width.toFloat() / image.height
                    }
                },
                modifier = Modifier.fillMaxSize(),
            )
            if (isLongImage) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(8.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color(0x99000000))
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                ) {
                    Text(
                        text = "长图",
                        color = Color.White,
                        fontSize = 10.sp,
                        lineHeight = 12.sp,
                        fontWeight = FontWeight.Medium,
                    )
                }
            }
        }
    }
}

@Composable
private fun FeedMultiImageGrid(
    images: List<String>,
    imageAspectRatios: Map<String, Double?>,
    coords: Array<LayoutCoordinates?>,
    onOpen: (Int, PhotoOrigin, Float, List<PhotoOrigin?>) -> Unit,
) {
    val colors = MiuixTheme.colorScheme
    val gridRadiusPx = with(androidx.compose.ui.platform.LocalDensity.current) { 10.dp.toPx() }
    val rows = remember(images) { images.take(9).chunked(3) }
    rows.forEachIndexed { rowIndex, row ->
        Row(
            modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            row.forEachIndexed { columnIndex, url ->
                val index = rowIndex * 3 + columnIndex
                val ratio = imageAspectRatios[url]
                val thumbnail = remember(url, ratio) { FeedGridThumbnail(url, ratio) }
                AsyncImage(
                    model = rememberImageRequest(thumbnail),
                    contentDescription = "查看图片 ${index + 1}/${images.size}",
                    contentScale = ContentScale.Crop,
                    onSuccess = { PhotoThumbCache.put(url, it.result.image.toPhotoBitmapOrNull()) },
                    modifier = Modifier
                        .weight(1f)
                        .aspectRatio(1f)
                        .photoViewerThumb(images, index)
                        .clip(teakContainerShape(10.dp))
                        .background(colors.surfaceContainerHigh)
                        .onPlaced { coords[index] = it }
                        .clickable(interactionSource = null, indication = null) {
                            val origins = coords.map { it?.toPhotoOrigin() }
                            val tapped = origins[index] ?: PhotoOrigin(Rect.Zero)
                            onOpen(index, tapped, gridRadiusPx, origins)
                        },
                )
            }
            repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
        }
    }
}

/**
 * 缩略图请求：按显示宽度缩小的**未裁切**原图。
 *
 * 不能再用 `_1c`（服务端居中裁 16:9）：列表再裁一次、查看器按原图裁一次，
 * 两次结果只有 16:9 的图才一致，其他比例收放都会错位。
 * 现在两边都从同一张原图做中心裁切，共用元素动画才对得上。
 */
private fun biliImageGridUrl(url: String): String =
    com.aritxonly.bdfun.core.common.biliImageThumbUrl(url, 720)


internal fun feedSingleImageAspect(ratio: Double): Float {
    val maxRatio = 16f / 9f
    return if (ratio.isFinite() && ratio > 0) ratio.toFloat().coerceIn(1f / maxRatio, maxRatio) else maxRatio
}

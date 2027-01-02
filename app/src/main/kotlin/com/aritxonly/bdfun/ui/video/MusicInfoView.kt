package com.aritxonly.bdfun.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aritxonly.bdfun.core.model.music.BgmDetail
import com.aritxonly.bdfun.core.model.music.BgmHeatPoint
import com.aritxonly.bdfun.design.LocalBdFunTokens
import com.aritxonly.bdfun.design.hyperSheetCardColor
import com.aritxonly.teakui.icons.AppGlyph
import com.aritxonly.teakui.teakContainerShape
import com.aritxonly.teakui.theme.tabularNumbers
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Messages
import top.yukonga.miuix.kmp.icon.symbol.Play
import top.yukonga.miuix.kmp.icon.symbol.Share
import top.yukonga.miuix.kmp.theme.MiuixTheme
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

/** 发现音乐半屏的「音乐信息」子视图：基础档案、4 项核心统计、可交互近 30 日热度趋势图、评论区入口与分享。 */
@Composable
internal fun MusicInfoView(
    detail: BgmDetail,
    contentPadding: PaddingValues,
    onShare: () -> Unit,
    onOpenMv: (String) -> Unit,
    onOpenComments: () -> Unit = {},
    onToggleWish: () -> Unit = {},
) {
    val cardBg = hyperSheetCardColor()
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(contentPadding)
            .padding(horizontal = 16.dp)
            .padding(bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        MusicInfoMetaCard(detail, cardBg, onToggleWish)
        if (detail.heatTrend.size >= 2) {
            MusicHeatTrendCard(detail.heatTrend, detail.hotScore, cardBg)
        }
        Spacer(Modifier.height(4.dp))
        MusicInfoActionsRow(detail, onShare, onOpenMv, onOpenComments)
    }
}

@Composable
private fun MusicInfoActionsRow(
    detail: BgmDetail,
    onShare: () -> Unit,
    onOpenMv: (String) -> Unit,
    onOpenComments: () -> Unit,
) {
    val colors = MiuixTheme.colorScheme
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        if (detail.comment.enabled && detail.flowAttr.allowComment) {
            Button(onClick = onOpenComments, modifier = Modifier.weight(1f).height(44.dp), cornerRadius = 22.dp) {
                AppGlyph(MiuixIcons.Symbol.Messages, tint = colors.onSurface, size = 16.dp)
                Spacer(Modifier.width(5.dp))
                val label = if (detail.comment.count > 0L) "评论 ${formatCount(detail.comment.count)}" else "评论"
                Text(label, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = colors.onSurface, maxLines = 1)
            }
        }
        if (detail.mvBvid.isNotBlank()) {
            Button(onClick = { onOpenMv(detail.mvBvid) }, modifier = Modifier.weight(1f).height(44.dp), cornerRadius = 22.dp) {
                AppGlyph(MiuixIcons.Symbol.Play, tint = colors.onSurface, size = 16.dp)
                Spacer(Modifier.width(5.dp))
                Text("原 MV", fontSize = 14.sp, fontWeight = FontWeight.Medium, color = colors.onSurface, maxLines = 1)
            }
        }
        if (detail.flowAttr.allowShare) {
            Button(
                onClick = onShare,
                colors = ButtonDefaults.buttonColorsPrimary(),
                modifier = Modifier.weight(1f).height(44.dp),
                cornerRadius = 22.dp,
            ) {
                AppGlyph(MiuixIcons.Symbol.Share, tint = colors.onPrimary, size = 16.dp)
                Spacer(Modifier.width(5.dp))
                Text("分享", fontSize = 14.sp, fontWeight = FontWeight.Medium, color = colors.onPrimary, maxLines = 1)
            }
        }
    }
}

@Composable
private fun MusicInfoMetaCard(detail: BgmDetail, cardBg: Color, onToggleWish: () -> Unit) {
    val colors = MiuixTheme.colorScheme
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(teakContainerShape(20.dp))
            .background(cardBg)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Text(detail.title, color = colors.onBackground, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            Spacer(Modifier.width(10.dp))
            MusicWishPill(
                wished = detail.wishListen,
                count = detail.wishCount,
                onClick = onToggleWish,
                idleBackground = colors.background.copy(alpha = 0.55f),
            )
        }
        if (detail.artist.isNotBlank()) MetaDetailLine("原唱", detail.artist)
        if (detail.album.isNotBlank()) MetaDetailLine("专辑", detail.album)
        if (detail.publishDate.isNotBlank()) MetaDetailLine("发行", detail.publishDate)
        if (detail.recreationRank.isNotBlank()) MetaDetailLine("二创榜", detail.recreationRank)
        Spacer(Modifier.height(4.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            MusicStatCell("热歌榜排名", detail.musicRank.ifBlank { "—" }, Modifier.weight(1f))
            MusicStatCell("综合热度", if (detail.hotScore > 0L) formatCount(detail.hotScore) else "—", Modifier.weight(1f))
            MusicStatCell("总播放量", if (detail.listenPv > 0L) formatCount(detail.listenPv) else "—", Modifier.weight(1f))
            MusicStatCell("使用稿件量", if (detail.relationCount > 0L) formatCount(detail.relationCount) else "—", Modifier.weight(1f))
        }
    }
}

@Composable
private fun MetaDetailLine(label: String, value: String) {
    val colors = MiuixTheme.colorScheme
    Row(modifier = Modifier.fillMaxWidth()) {
        Text("$label：", color = colors.onBackgroundVariant, fontSize = 13.sp)
        Text(value, color = colors.onBackground, fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
    }
}

@Composable
private fun MusicStatCell(label: String, value: String, modifier: Modifier = Modifier) {
    val colors = MiuixTheme.colorScheme
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, color = colors.onBackground, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, style = TextStyle().tabularNumbers(), maxLines = 1)
        Spacer(Modifier.height(3.dp))
        Text(text = label, color = colors.onBackgroundVariant, fontSize = 11.5.sp, maxLines = 1)
    }
}

@Composable
private fun MusicHeatTrendCard(points: List<BgmHeatPoint>, latestHeat: Long, cardBg: Color) {
    val colors = MiuixTheme.colorScheme
    val accent = LocalBdFunTokens.current.brandText
    val dateFormat = remember { SimpleDateFormat("M.d", Locale.CHINA) }
    val firstLabel = remember(points.first().dateSeconds) { dateFormat.format(Date(points.first().dateSeconds * 1000L)) }
    val lastLabel = remember(points.last().dateSeconds) { dateFormat.format(Date(points.last().dateSeconds * 1000L)) }
    val maxHeat = remember(points) { points.maxOf { it.heat }.coerceAtLeast(1L) }
    val minHeat = remember(points) { points.minOf { it.heat } }
    var selectedIndex by remember(points) { mutableStateOf<Int?>(null) }
    val selectedPoint = selectedIndex?.let { points.getOrNull(it) }

    Column(
        modifier = Modifier.fillMaxWidth().clip(teakContainerShape(20.dp)).background(cardBg).padding(16.dp),
    ) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("近30日热度趋势", color = colors.onBackground, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            val readout = when {
                selectedPoint != null -> "${dateFormat.format(Date(selectedPoint.dateSeconds * 1000L))} · ${formatCount(selectedPoint.heat)}"
                latestHeat > 0L -> "最新 ${formatCount(latestHeat)}"
                else -> ""
            }
            if (readout.isNotBlank()) {
                Text(
                    text = readout,
                    color = if (selectedPoint != null) accent else colors.onBackgroundVariant,
                    fontSize = 12.sp,
                    fontWeight = if (selectedPoint != null) FontWeight.SemiBold else FontWeight.Normal,
                    style = TextStyle().tabularNumbers(),
                )
            }
        }
        Spacer(Modifier.height(14.dp))
        Row(modifier = Modifier.fillMaxWidth().height(136.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(
                modifier = Modifier.height(136.dp).padding(end = 8.dp),
                verticalArrangement = Arrangement.SpaceBetween,
                horizontalAlignment = Alignment.End,
            ) {
                Text(formatCount(maxHeat), color = colors.onBackgroundVariant, fontSize = 10.5.sp, style = TextStyle().tabularNumbers())
                Text(formatCount((maxHeat + minHeat) / 2), color = colors.onBackgroundVariant, fontSize = 10.5.sp, style = TextStyle().tabularNumbers())
                Text(formatCount(minHeat), color = colors.onBackgroundVariant, fontSize = 10.5.sp, style = TextStyle().tabularNumbers())
            }
            BgmHeatTrendCanvas(
                points = points,
                minHeat = minHeat,
                maxHeat = maxHeat,
                selectedIndex = selectedIndex,
                onSelectIndex = { selectedIndex = it },
                accent = accent,
                gridColor = colors.outline.copy(alpha = 0.25f),
                modifier = Modifier.weight(1f).fillMaxSize(),
            )
        }
        Spacer(Modifier.height(6.dp))
        Row(modifier = Modifier.fillMaxWidth().padding(start = 42.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(firstLabel, color = colors.onBackgroundVariant, fontSize = 11.sp, style = TextStyle().tabularNumbers())
            Text(if (selectedPoint == null) "拖动查看每日" else "", color = colors.onBackgroundVariant.copy(alpha = 0.65f), fontSize = 10.5.sp)
            Text(lastLabel, color = colors.onBackgroundVariant, fontSize = 11.sp, style = TextStyle().tabularNumbers())
        }
    }
}

@Composable
private fun BgmHeatTrendCanvas(
    points: List<BgmHeatPoint>,
    minHeat: Long,
    maxHeat: Long,
    selectedIndex: Int?,
    onSelectIndex: (Int?) -> Unit,
    accent: Color,
    gridColor: Color,
    modifier: Modifier = Modifier,
) {
    val currentOnSelect by rememberUpdatedState(onSelectIndex)
    val indexAtX: (Float, Float) -> Int = { x, width ->
        if (points.size <= 1 || width <= 0f) 0
        else ((x / width).coerceIn(0f, 1f) * (points.size - 1)).roundToInt()
    }
    Canvas(
        modifier = modifier
            .pointerInput(points) {
                detectTapGestures { offset -> currentOnSelect(indexAtX(offset.x, size.width.toFloat())) }
            }
            .pointerInput(points) {
                detectHorizontalDragGestures(
                    onDragStart = { offset -> currentOnSelect(indexAtX(offset.x, size.width.toFloat())) },
                    onHorizontalDrag = { change, _ -> currentOnSelect(indexAtX(change.position.x, size.width.toFloat())) },
                )
            },
    ) {
        val w = size.width
        val h = size.height
        val padY = 6.dp.toPx()
        val usableH = (h - padY * 2).coerceAtLeast(1f)
        repeat(3) { idx ->
            val y = padY + usableH * (idx / 2f)
            drawLine(gridColor, Offset(0f, y), Offset(w, y), strokeWidth = 1.dp.toPx())
        }
        val span = (maxHeat - minHeat).coerceAtLeast(1L).toFloat()
        val coords = points.mapIndexed { index, pt ->
            val x = if (points.size <= 1) 0f else w * (index.toFloat() / (points.size - 1))
            val norm = ((pt.heat - minHeat).toFloat() / span).coerceIn(0f, 1f)
            Offset(x, padY + usableH * (1f - norm))
        }
        val linePath = Path().apply {
            moveTo(coords.first().x, coords.first().y)
            for (i in 1 until coords.size) {
                val prev = coords[i - 1]
                val curr = coords[i]
                val midX = (prev.x + curr.x) / 2f
                cubicTo(midX, prev.y, midX, curr.y, curr.x, curr.y)
            }
        }
        val fillPath = Path().apply { addPath(linePath); lineTo(coords.last().x, h); lineTo(coords.first().x, h); close() }
        drawPath(fillPath, Brush.verticalGradient(listOf(accent.copy(alpha = 0.28f), accent.copy(alpha = 0.02f)), startY = padY, endY = h))
        drawPath(linePath, accent, style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        selectedIndex?.let { coords.getOrNull(it) }?.let { pt ->
            drawLine(
                accent.copy(alpha = 0.55f),
                Offset(pt.x, padY),
                Offset(pt.x, h),
                strokeWidth = 1.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f)),
            )
            drawCircle(Color.White, radius = 5.5.dp.toPx(), center = pt)
            drawCircle(accent, radius = 3.5.dp.toPx(), center = pt)
        }
    }
}

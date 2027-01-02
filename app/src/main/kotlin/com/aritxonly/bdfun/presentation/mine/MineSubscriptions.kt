package com.aritxonly.bdfun.ui

import android.os.SystemClock
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil3.compose.AsyncImage
import com.aritxonly.bdfun.MineListActivity
import com.aritxonly.bdfun.core.common.Outcome
import com.aritxonly.bdfun.core.model.settings.MineSection
import com.aritxonly.bdfun.core.model.video.VideoItem
import com.aritxonly.bdfun.design.HyperCornerShape
import com.aritxonly.bdfun.presentation.common.FullBleedRow
import com.aritxonly.bdfun.presentation.pgc.BangumiVipBadge
import com.aritxonly.bdfun.presentation.pgc.rememberBangumiOpener
import com.aritxonly.teakui.teakContainerShape
import com.aritxonly.teakui.theme.TeakUiStyle
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.theme.MiuixTheme

internal data class MineSeries(
    val id: Long,
    val title: String,
    val cover: String,
    val note: String,
    val progress: String = "",
    val renewal: String = "",
    val vip: Boolean = false,
    val premiere: String = "",
    val areas: String = "",
    val styles: String = "",
)

internal class MineSeriesPages {
    val subscriptions = SubscriptionPages<MineSeries> { it.id }
    val following = SubscriptionPages<MineSeries> { it.id }
}

internal suspend fun MineDependencies.loadSeries(
    mid: Long,
    page: Int,
    anime: Boolean,
): Outcome<Pair<List<MineSeries>, Boolean>> {
    if (anime) {
        return when (val res = following(page)) {
            is Outcome.Success -> {
                val (cards, more) = res.value
                Outcome.Success(
                    cards.map {
                        MineSeries(
                            id = it.seasonId,
                            title = it.title,
                            cover = it.cover,
                            note = it.indexShow,
                            progress = it.progress,
                            renewal = it.renewalTime,
                            vip = it.vip,
                            premiere = it.premiere,
                            areas = it.areas,
                            styles = it.styles,
                        )
                    } to more,
                )
            }
            is Outcome.Failure -> res
        }
    }
    return when (val res = subscriptions(mid, page)) {
        is Outcome.Success -> {
            val (folders, more) = res.value
            Outcome.Success(folders.map { MineSeries(it.id, it.title, it.cover, "共 ${it.count} 个视频") } to more)
        }
        is Outcome.Failure -> res
    }
}

@Composable
internal fun MineSubscriptions(
    section: MineSection,
    mid: Long,
    sessionRevision: Long,
    dependencies: MineDependencies,
    navigation: MineNavigation,
    series: MineSeriesPages,
) {
    val anime = section == MineSection.Following
    val context = LocalContext.current
    val pages = if (anime) series.following else series.subscriptions
    val select = rememberMineSeriesClick(anime, dependencies, navigation.onOpenVideo)
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { pages.refreshIfStale() }
    pages.Load { dependencies.loadSeries(mid, it, anime) }
    Column(verticalArrangement = Arrangement.spacedBy(TeakUiStyle.design.itemSpacing(12.dp, 6.dp))) {
        MinePreviewHeader(if (anime) "我的追番" else "我的订阅") {
            if (anime) {
                navigation.onOpenPgcFollow(0)
            } else {
                MineListActivity.open(context, section, mid, sessionRevision, series = pages.snapshot())
            }
        }
        BoxWithConstraints(
            Modifier
                .fillMaxWidth()
                .clip(TeakUiStyle.design.cardShape(teakContainerShape(22.dp)))
                .background(MiuixTheme.colorScheme.surfaceContainer)
                .padding(16.dp),
            contentAlignment = Alignment.Center,
        ) {
            val width = ((maxWidth - 12.dp).coerceAtLeast(0.dp) / 2).coerceAtMost(180.dp)
            val seriesWidth = (maxWidth * 0.79f).coerceAtMost(290.dp)
            if (pages.rows.isEmpty()) {
                pages.Footer(if (anime) "暂无追番" else "暂无订阅的合集")
            } else {
                FullBleedRow(16.dp, Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp)) {
                    items(pages.rows.take(5), key = { it.id }) { entry ->
                        if (anime) MineSeriesRow(entry, true, select, Modifier.width(seriesWidth))
                        else MineFolderCard(entry.cover, entry.title, entry.note, width) { select(entry) }
                    }
                }
            }
        }
    }
}

@Composable
internal fun rememberMineSeriesClick(
    anime: Boolean,
    dependencies: MineDependencies,
    openVideo: (VideoItem) -> Unit,
): (MineSeries) -> Unit {
    val context = LocalContext.current
    val open = rememberBangumiOpener(context)
    val scope = rememberCoroutineScope()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var busy by remember { mutableStateOf(false) }
    return { entry ->
        if (anime) {
            open(entry.id)
        } else if (!busy) {
            busy = true
            scope.launch {
                try {
                    when (val res = dependencies.firstSeasonVideo(entry.id)) {
                        is Outcome.Success -> {
                            if (!lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) return@launch
                            val first = res.value
                            if (first != null) openVideo(first)
                            else Toast.makeText(context, "暂无可播放的视频", Toast.LENGTH_SHORT).show()
                        }
                        is Outcome.Failure -> {
                            if (!lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) return@launch
                            Toast.makeText(context, "合集加载失败，请重试", Toast.LENGTH_SHORT).show()
                        }
                    }
                } finally {
                    busy = false
                }
            }
        }
    }
}

@Composable
internal fun MineSeriesRow(
    series: MineSeries,
    anime: Boolean,
    select: (MineSeries) -> Unit,
    modifier: Modifier = Modifier,
) {
    val anchor = rememberOneTakeAnchor()
    val context = LocalContext.current
    val radiusPx = with(LocalDensity.current) { 12.dp.toPx() }
    Row(
        modifier
            .then(anchor.modifier)
            .clickable(interactionSource = null, indication = null) {
                if (anime) anchor.openSeason(context, series.id, radiusPx) { select(series) } else select(series)
            },
    ) {
        Box(
            Modifier
                .width(if (anime) 96.dp else 142.dp)
                .aspectRatio(if (anime) 0.75f else 16f / 9f)
                .clip(HyperCornerShape(12.dp))
                .background(MiuixTheme.colorScheme.surfaceContainerHigh),
        ) {
            AsyncImage(
                model = rememberImageRequest(series.cover),
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = if (anime) ContentScale.Fit else ContentScale.Crop,
            )
            if (series.vip) BangumiVipBadge()
        }
        MineSeriesRowInfo(series, anime, Modifier.weight(1f).padding(start = 10.dp))
    }
}

@Composable
private fun MineSeriesRowInfo(series: MineSeries, anime: Boolean, modifier: Modifier) {
    val colors = MiuixTheme.colorScheme
    if (anime) {
        Column(modifier.heightIn(min = 126.dp), verticalArrangement = Arrangement.SpaceBetween) {
            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text(
                    series.title,
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    color = colors.onBackground,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                val origin = listOf(series.premiere, series.areas).filter { it.isNotBlank() }.joinToString(" · ")
                if (origin.isNotBlank()) SeriesMetaText(origin, maxLines = 1)
                if (series.styles.isNotBlank()) SeriesMetaText(series.styles, maxLines = 1)
            }
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                val update = listOf(series.note, series.renewal).filter { it.isNotBlank() }.joinToString(" · ")
                if (update.isNotBlank()) SeriesMetaText(update, maxLines = 2)
                if (series.progress.isNotBlank()) SeriesMetaText(series.progress, maxLines = 1)
            }
        }
    } else {
        Column(modifier.padding(top = 3.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                series.title,
                fontSize = 13.sp,
                lineHeight = 18.sp,
                color = colors.onBackground,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            SeriesMetaText(series.note, maxLines = 1)
        }
    }
}

@Composable
private fun SeriesMetaText(text: String, maxLines: Int) {
    Text(
        text = text,
        color = MiuixTheme.colorScheme.onBackgroundVariant,
        fontSize = 11.sp,
        lineHeight = 15.sp,
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
    )
}

internal data class MinePageSnapshot<T>(val items: List<T>, val page: Int, val more: Boolean)

internal class SubscriptionPages<T>(initial: MinePageSnapshot<T>? = null, val id: (T) -> Any) {
    fun snapshot() = if (completed > 0) MinePageSnapshot(rows.toList(), completed, more) else null

    val rows = mutableStateListOf<T>().apply { initial?.let { addAll(it.items) } }
    private var page by mutableIntStateOf(initial?.page ?: 1)
    private var completed by mutableIntStateOf(initial?.page ?: 0)
    private var failed by mutableStateOf(false)
    private var more by mutableStateOf(initial?.more ?: true)
    private var busy by mutableStateOf(initial == null)
    private var attempt by mutableIntStateOf(0)
    private var loadedAt = 0L
    private var skippedEmptyPage = false

    fun refreshIfStale() {
        if (busy || completed == 0 || SystemClock.elapsedRealtime() - loadedAt < 30_000) return
        completed = 0
        page = 1
        attempt++
    }

    @Composable
    fun Load(fetch: suspend (Int) -> Outcome<Pair<List<T>, Boolean>>) {
        LaunchedEffect(page, attempt) {
            if (page <= completed) return@LaunchedEffect
            busy = true
            failed = false
            try {
                when (val result = fetch(page)) {
                    is Outcome.Failure -> failed = true
                    is Outcome.Success -> {
                        val (items, hasMore) = result.value
                        if (page == 1) rows.clear()
                        loadedAt = SystemClock.elapsedRealtime()
                        val known = rows.mapTo(hashSetOf()) { id(it) }
                        val added = rows.addAll(items.filter { known.add(id(it)) })
                        completed = page
                        // 自动翻页遇到服务端重复返回同一页时停止，避免页尾无限请求。
                        val skipEmpty = items.isEmpty() && (page == 1 || !skippedEmptyPage)
                        more = hasMore && (added || skipEmpty)
                        skippedEmptyPage = skipEmpty
                        if (skipEmpty && more) page++
                    }
                }
            } finally {
                busy = false
            }
        }
    }

    @Composable
    fun Footer(empty: String) {
        when {
            busy -> MiuixLoadingRow(verticalPadding = 8.dp)
            failed -> Text(
                "加载失败，点击重试",
                Modifier
                    .clickable(interactionSource = null, indication = null) { attempt++ }
                    .padding(16.dp),
                color = MiuixTheme.colorScheme.primary,
                fontSize = 13.sp,
            )
            more -> LaunchedEffect(page) {
                if (!busy && !failed && page == completed) {
                    busy = true
                    page++
                }
            }
            rows.isEmpty() -> Text(
                empty,
                Modifier.padding(16.dp),
                color = MiuixTheme.colorScheme.onBackgroundVariant,
                fontSize = 13.sp,
            )
        }
    }
}

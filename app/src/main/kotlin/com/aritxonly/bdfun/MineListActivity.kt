package com.aritxonly.bdfun

import android.content.Context
import android.os.Binder
import android.os.Bundle
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aritxonly.bdfun.core.common.Outcome
import com.aritxonly.bdfun.core.model.settings.MineSection
import com.aritxonly.bdfun.core.model.video.VideoItem
import com.aritxonly.bdfun.core.navigation.Route
import com.aritxonly.bdfun.navigation.createRouteIntent
import com.aritxonly.bdfun.navigation.finishForMissingRoute
import com.aritxonly.bdfun.navigation.readRouteIntent
import com.aritxonly.bdfun.setSessionContent as setContent
import com.aritxonly.bdfun.ui.ActivityPageOptions
import com.aritxonly.bdfun.ui.MineDependencies
import com.aritxonly.bdfun.ui.MinePageSnapshot
import com.aritxonly.bdfun.ui.MineSeries
import com.aritxonly.bdfun.ui.MineSeriesRow
import com.aritxonly.bdfun.ui.RegisterScrollTop
import com.aritxonly.bdfun.ui.SearchResultRow
import com.aritxonly.bdfun.ui.SubscriptionPages
import com.aritxonly.bdfun.ui.TeakActivityScaffold
import com.aritxonly.bdfun.ui.loadSeries
import com.aritxonly.bdfun.ui.rememberMineSeriesClick
import com.aritxonly.bdfun.ui.rememberOneTakeAnchor
import com.aritxonly.bdfun.ui.rememberStatusBarTop
import com.aritxonly.teakui.TeakPageTitle
import com.aritxonly.teakui.chrome.LocalTeakPageScrollState
import com.aritxonly.teakui.chrome.TrackTeakPageScroll
import top.yukonga.miuix.kmp.theme.MiuixTheme

private class MineInitialPage(
    val revision: Long,
    val likes: List<VideoItem>?,
    val series: MinePageSnapshot<MineSeries>?,
) : Binder()

class MineListActivity : BdFunActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val route = readRouteIntent(intent) as? Route.MineList ?: return finishForMissingRoute("列表类型")
        val mid = route.mid
        val section = route.section
        val title = when (section) {
            MineSection.Likes -> "最近点赞"
            MineSection.Subscriptions -> "我的订阅"
            MineSection.Following -> "我的追番"
            else -> return finishForMissingRoute("列表类型")
        }
        val initial = intent.getBundleExtra(EXTRA_PREVIEW)?.getBinder("page") as? MineInitialPage
        val dependencies = AppGraph.mineDependencies
        setContent {
            if (mid <= 0 || AppGraph.session.value?.mid != mid) {
                LaunchedEffect(Unit) { finish() }
                return@setContent
            }
            val revision = AppGraph.session.identity.revision
            TeakActivityScaffold(
                settings = AppGraph.settings,
                onBack = ::finish,
                options = ActivityPageOptions(title = title),
            ) {
                key(revision) {
                    MineListPage(section, title, mid, initial?.takeIf { it.revision == revision }, dependencies)
                }
            }
        }
    }

    companion object {
        private const val EXTRA_PREVIEW = "preview"

        internal fun open(
            context: Context,
            section: MineSection,
            mid: Long,
            sessionRevision: Long,
            likes: List<VideoItem>? = null,
            series: MinePageSnapshot<MineSeries>? = null,
        ) {
            // 同进程只传首屏引用。进程重建后 Binder 失效时按账号重新请求。
            val preview = MineInitialPage(sessionRevision, likes, series)
            context.startActivity(
                createRouteIntent(context, Route.MineList(section, mid))
                    .putExtra(EXTRA_PREVIEW, Bundle().apply { putBinder("page", preview) }),
            )
        }
    }
}

@Composable
private fun MineListPage(
    section: MineSection,
    title: String,
    mid: Long,
    initial: MineInitialPage?,
    deps: MineDependencies,
) {
    val context = LocalContext.current
    val likes = section == MineSection.Likes
    val anime = section == MineSection.Following
    val list = rememberLazyListState()
    val statusBarTop = rememberStatusBarTop()
    TrackTeakPageScroll(list)
    RegisterScrollTop(list, section.key)
    val videos = remember {
        SubscriptionPages(initial?.likes?.let { MinePageSnapshot(it, 1, it.size >= 20) }) { it.bvid }
    }
    val series = remember { SubscriptionPages(initial?.series) { it.id } }
    val select = rememberMineSeriesClick(anime, deps) { navigateToVideo(context, it) }
    if (likes) {
        videos.Load { page ->
            when (val res = deps.recentLikes(mid, page)) {
                is Outcome.Success -> Outcome.Success(res.value to (res.value.size >= 20))
                is Outcome.Failure -> res
            }
        }
    } else {
        series.Load { deps.loadSeries(mid, it, anime) }
    }
    val radiusPx = with(LocalDensity.current) { 10.dp.toPx() }
    LazyColumn(
        state = list,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = statusBarTop + 8.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(if (likes) 4.dp else 16.dp),
    ) {
        item("header") { MineListHeader(title) }
        if (likes) {
            items(videos.rows, key = { it.bvid }) { video ->
                val anchor = rememberOneTakeAnchor()
                SearchResultRow(
                    video = video,
                    modifier = anchor.modifier,
                    onClick = {
                        deps.playbackQueue.set(videos.rows.toList(), video.bvid, title)
                        anchor.open(context, video, radiusPx) { navigateToVideo(context, video) }
                    },
                )
            }
            item { videos.Footer("暂无最近点赞的视频") }
        } else {
            items(series.rows, key = { it.id }) { MineSeriesRow(it, anime, select, Modifier.fillMaxWidth()) }
            item { series.Footer(if (anime) "暂无追番" else "暂无订阅的合集") }
        }
    }
}

@Composable
private fun MineListHeader(title: String) {
    val colors = MiuixTheme.colorScheme
    Column(modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp)) {
        TeakPageTitle(title) {
            val pageChrome = LocalTeakPageScrollState.current
            Spacer(Modifier.height(52.dp))
            Text(
                text = title,
                modifier = Modifier
                    .padding(start = 10.dp)
                    .graphicsLayer {
                        val p = (pageChrome.collapse / 0.65f).coerceIn(0f, 1f)
                        alpha = 1f - p
                        clip = true
                        val radius = 12.dp.toPx() * p
                        renderEffect = if (p > 0f && p < 1f) BlurEffect(radius, radius, TileMode.Clamp) else null
                    },
                color = colors.onBackground,
                fontSize = 30.sp,
                fontWeight = FontWeight.Normal,
            )
        }
    }
}

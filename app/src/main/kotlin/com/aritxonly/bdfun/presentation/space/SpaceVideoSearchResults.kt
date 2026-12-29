package com.aritxonly.bdfun

import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aritxonly.bdfun.feature.library.application.historyProgress
import com.aritxonly.bdfun.input.dismissImeOnScroll
import com.aritxonly.bdfun.ui.SearchCoverOptions
import com.aritxonly.bdfun.ui.SearchResultRow
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
internal fun ColumnScope.SpaceVideoSearchResults(runtime: SpaceScreenRuntime) {
    val controller = runtime.controller.tools
    val state by controller.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val list = rememberLazyGridState()
    val latest by rememberUpdatedState(state)
    LaunchedEffect(list) {
        snapshotFlow { list.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1 }.collect { index ->
            val current = latest
            if (current.page > 0 && index >= current.videos.lastIndex - 3 && !current.loading &&
                !current.end && current.message == null) controller.search()
        }
    }
    LaunchedEffect(state.query) { list.scrollToItem(0) }
    LazyVerticalGrid(columns = GridCells.Adaptive(360.dp), state = list, modifier = Modifier.weight(1f).dismissImeOnScroll(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        items(state.videos, key = { it.bvid }, contentType = { "space_video" }) { video ->
            SearchResultRow(
                video, { navigateToVideo(context, video) },
                coverOptions = SearchCoverOptions(
                    isSubmission = true,
                    history = runtime.content.snapshot.recent[video.bvid, video.cid]?.historyProgress(),
                ),
            )
        }
        if (state.loading) item(span = { GridItemSpan(maxLineSpan) }, contentType = "space_loading") {
            Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = androidx.compose.ui.Alignment.Center) {
                top.yukonga.miuix.kmp.basic.InfiniteProgressIndicator(size = 32.dp)
            }
        }
        if (!state.loading && state.videos.isEmpty() && state.message == null) item(span = { GridItemSpan(maxLineSpan) }, contentType = "space_empty") {
            Text(if (state.page > 0) "没有找到相关视频" else "输入关键词，搜索这个 UP 的视频",
                color = MiuixTheme.colorScheme.onBackgroundVariant, fontSize = 13.sp, modifier = Modifier.padding(16.dp))
        }
        state.message?.let { error -> item(span = { GridItemSpan(maxLineSpan) }, contentType = "space_error") {
            Column(Modifier.padding(16.dp)) {
                Text(error, color = MiuixTheme.colorScheme.onBackgroundVariant)
                TextButton(
                    text = "重新搜索",
                    onClick = { runtime.scope.launch { controller.search() } },
                    modifier = Modifier.padding(top = 8.dp),
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                )
            }
        } }
    }
}

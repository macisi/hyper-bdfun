package com.aritxonly.bdfun.widget

import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.aritxonly.bdfun.AppGraph
import com.aritxonly.bdfun.BdFunActivity
import com.aritxonly.bdfun.BrandPink
import com.aritxonly.bdfun.design.HyperCornerShape
import com.aritxonly.bdfun.input.setContent
import com.aritxonly.bdfun.ui.ActivityPageOptions
import com.aritxonly.bdfun.ui.TeakActivityScaffold
import com.aritxonly.bdfun.ui.showToast
import com.aritxonly.teakui.chrome.TrackTeakPageScroll
import com.aritxonly.teakui.teakOverlayTitleBarInset
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.SearchClearButton
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.theme.MiuixTheme

private data class UpCandidateItem(
    val mid: Long,
    val name: String,
    val face: String,
    val desc: String,
)

class SpecialUpWidgetConfigActivity : BdFunActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AppGraph.ensure(applicationContext)
        val widgetId = intent?.getIntExtra(
            AppWidgetManager.EXTRA_APPWIDGET_ID,
            AppWidgetManager.INVALID_APPWIDGET_ID,
        ) ?: AppWidgetManager.INVALID_APPWIDGET_ID
        setResult(RESULT_CANCELED)
        if (widgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
            finish()
            return
        }
        setContent {
            TeakActivityScaffold(
                settings = AppGraph.settings,
                onBack = { finish() },
                options = ActivityPageOptions(title = "选择特别关注 UP 主", backRevealed = false, titleAlwaysVisible = true),
            ) {
                SpecialUpConfigContent(
                    onPickCandidate = { item -> confirmSelection(widgetId, item) },
                )
            }
        }
    }

    private fun confirmSelection(widgetId: Int, item: UpCandidateItem) {
        val resultIntent = Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
        val config = SpecialUpWidgetConfig(widgetId, item.mid, item.name, item.face)
        WidgetSnapshotStore.writeSpecialUpConfig(this, config)
        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Main).launch {
            WidgetDataRepository.refreshSpecialUp(this@SpecialUpWidgetConfigActivity, item.mid, item.name)
            SpecialUpWidgetProvider.updateWidget(this@SpecialUpWidgetConfigActivity, widgetId)
            setResult(RESULT_OK, resultIntent)
            finish()
        }
    }
}

@Composable
private fun SpecialUpConfigContent(onPickCandidate: (UpCandidateItem) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    TrackTeakPageScroll(listState)
    val queryState = rememberTextFieldState()
    val query = queryState.text.toString()
    var followings by remember { mutableStateOf<List<UpCandidateItem>>(emptyList()) }
    var searchResults by remember { mutableStateOf<List<UpCandidateItem>?>(null) }
    var loading by remember { mutableStateOf(true) }
    var saving by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        followings = WidgetDataRepository.loadFollowings(context).map { UpCandidateItem(it.mid, it.name, it.face, it.sign) }
        loading = false
    }
    LaunchedEffect(query) {
        if (query.isBlank()) searchResults = null
    }

    val items = searchResults ?: followings
    val directUid = query.trim().toLongOrNull()?.takeIf { it > 0L }
    val runSearch: () -> Unit = {
        val keyword = query.trim()
        if (keyword.isBlank()) searchResults = null else scope.launch {
            loading = true
            searchResults = WidgetDataRepository.searchUsers(context, keyword).map { UpCandidateItem(it.mid, it.name, it.face, it.sign) }
            loading = false
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(top = teakOverlayTitleBarInset() + 8.dp)
            .navigationBarsPadding()
            .padding(horizontal = 16.dp),
    ) {
        SpecialUpSearchBar(queryState = queryState, onClear = { searchResults = null }, onSearch = runSearch)
        if (directUid != null) {
            Spacer(Modifier.height(10.dp))
            DirectUidQuickPickCard(directUid, saving) { saving = true; onPickCandidate(UpCandidateItem(directUid, "UID $directUid", "", "")) }
        }
        Spacer(Modifier.height(10.dp))
        SpecialUpCandidateList(listState, items, loading, saving) { candidate ->
            if (!saving) { saving = true; context.showToast("正在同步 ${candidate.name} 最新动态…"); onPickCandidate(candidate) }
        }
    }
}

@Composable
private fun DirectUidQuickPickCard(uid: Long, saving: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(HyperCornerShape(14.dp))
            .background(BrandPink.copy(alpha = 0.14f))
            .clickable(interactionSource = null, indication = null, enabled = !saving, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
    ) {
        Text(
            text = "直接添加 UID $uid 为特别关注小组件",
            color = BrandPink,
            fontSize = 13.5.sp,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
private fun SpecialUpSearchBar(
    queryState: TextFieldState,
    onClear: () -> Unit,
    onSearch: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        TextField(
            state = queryState,
            label = "搜索 UP 主昵称或输入数字 UID",
            useLabelAsPlaceholder = true,
            lineLimits = TextFieldLineLimits.SingleLine,
            onKeyboardAction = { onSearch() },
            trailingIcon = if (queryState.text.isNotEmpty()) {
                {
                    SearchClearButton(
                        onClick = {
                            queryState.setTextAndPlaceCursorAtEnd("")
                            onClear()
                        },
                        modifier = Modifier.size(36.dp),
                        contentDescription = "清空搜索",
                    )
                }
            } else null,
            modifier = Modifier.weight(1f),
        )
        TextButton(
            text = "搜索",
            onClick = onSearch,
            colors = ButtonDefaults.textButtonColorsPrimary(),
            minHeight = 44.dp,
        )
    }
}

@Composable
private fun SpecialUpCandidateList(
    listState: LazyListState,
    items: List<UpCandidateItem>,
    loading: Boolean,
    saving: Boolean,
    onPick: (UpCandidateItem) -> Unit,
) {
    val colors = MiuixTheme.colorScheme
    if (loading && items.isEmpty()) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(text = "正在加载关注列表…", color = colors.onBackgroundVariant, fontSize = 13.sp)
        }
        return
    }
    if (items.isEmpty()) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(text = "暂无匹配 UP 主，可输入数字 UID 直接添加", color = colors.onBackgroundVariant, fontSize = 13.sp)
        }
        return
    }
    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(items, key = { it.mid }) { item ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(HyperCornerShape(16.dp))
                    .background(colors.surfaceContainer)
                    .clickable(interactionSource = null, indication = null, enabled = !saving) { onPick(item) }
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AsyncImage(
                    model = item.face,
                    contentDescription = item.name,
                    modifier = Modifier.size(40.dp).clip(CircleShape).background(colors.onBackgroundVariant.copy(alpha = 0.15f)),
                    contentScale = ContentScale.Crop,
                )
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = item.name,
                        color = colors.onBackground,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (item.desc.isNotBlank()) {
                        Text(
                            text = item.desc,
                            color = colors.onBackgroundVariant,
                            fontSize = 11.5.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

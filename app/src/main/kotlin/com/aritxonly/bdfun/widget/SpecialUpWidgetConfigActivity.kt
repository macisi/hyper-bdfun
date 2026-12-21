package com.aritxonly.bdfun.widget

import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import androidx.activity.enableEdgeToEdge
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.aritxonly.bdfun.AppGraph
import com.aritxonly.bdfun.BdFunActivity
import com.aritxonly.bdfun.BrandPink
import com.aritxonly.bdfun.input.setContent
import com.aritxonly.bdfun.ui.TeakBareTheme
import com.aritxonly.bdfun.ui.showToast
import com.kyant.shapes.Capsule
import kotlinx.coroutines.launch

private data class UpCandidateItem(
    val mid: Long,
    val name: String,
    val face: String,
    val desc: String,
)

class SpecialUpWidgetConfigActivity : BdFunActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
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
            TeakBareTheme(settings = AppGraph.settings) { dark, _ ->
                SpecialUpConfigContent(
                    dark = dark,
                    onPickCandidate = { item ->
                        confirmSelection(widgetId, item)
                    },
                    onCancel = { finish() },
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

private data class SpecialUpPalette(
    val bg: Color,
    val cardBg: Color,
    val primaryText: Color,
    val secondaryText: Color,
) {
    companion object {
        fun of(dark: Boolean) = SpecialUpPalette(
            bg = if (dark) Color(0xFF121318) else Color(0xFFF5F6FA),
            cardBg = if (dark) Color(0xFF1E2028) else Color.White,
            primaryText = if (dark) Color(0xFFF5F6FA) else Color(0xFF18191C),
            secondaryText = if (dark) Color(0xFFA6AAB4) else Color(0xFF61666D),
        )
    }
}

@Composable
private fun SpecialUpConfigContent(
    dark: Boolean,
    onPickCandidate: (UpCandidateItem) -> Unit,
    onCancel: () -> Unit,
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf("") }
    var followings by remember { mutableStateOf<List<UpCandidateItem>>(emptyList()) }
    var searchResults by remember { mutableStateOf<List<UpCandidateItem>?>(null) }
    var loading by remember { mutableStateOf(true) }
    var saving by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        followings = WidgetDataRepository.loadFollowings(context).map { UpCandidateItem(it.mid, it.name, it.face, it.sign) }
        loading = false
    }

    val palette = SpecialUpPalette.of(dark)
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
        modifier = Modifier.fillMaxSize().background(palette.bg).statusBarsPadding().navigationBarsPadding().padding(horizontal = 16.dp),
    ) {
        SpecialUpHeader(palette.primaryText, palette.secondaryText, onCancel)
        SpecialUpSearchBar(query, { query = it; if (it.isBlank()) searchResults = null }, runSearch, palette.cardBg, palette.primaryText, palette.secondaryText)
        if (directUid != null) {
            Spacer(Modifier.height(10.dp))
            DirectUidQuickPickCard(directUid, saving) { saving = true; onPickCandidate(UpCandidateItem(directUid, "UID $directUid", "", "")) }
        }
        Spacer(Modifier.height(10.dp))
        SpecialUpCandidateList(items, loading, saving, palette.cardBg, palette.primaryText, palette.secondaryText) { candidate ->
            if (!saving) { saving = true; context.showToast("正在同步 ${candidate.name} 最新动态…"); onPickCandidate(candidate) }
        }
    }
}

@Composable
private fun DirectUidQuickPickCard(uid: Long, saving: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(BrandPink.copy(alpha = 0.14f))
            .clickable(enabled = !saving, onClick = onClick)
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
private fun SpecialUpHeader(primaryText: Color, secondaryText: Color, onCancel: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "取消",
            color = secondaryText,
            fontSize = 14.sp,
            modifier = Modifier.clickable(onClick = onCancel).padding(end = 12.dp, top = 4.dp, bottom = 4.dp),
        )
        Text(
            text = "选择特别关注 UP 主",
            color = primaryText,
            fontSize = 17.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun SpecialUpSearchBar(
    query: String,
    onQueryChange: (String) -> Unit,
    onSearch: () -> Unit,
    cardBg: Color,
    primaryText: Color,
    secondaryText: Color,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(cardBg)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(modifier = Modifier.weight(1f)) {
            if (query.isEmpty()) {
                Text(
                    text = "搜索 UP 主昵称，或直接输入数字 UID",
                    color = secondaryText,
                    fontSize = 13.5.sp,
                )
            }
            BasicTextField(
                value = query,
                onValueChange = onQueryChange,
                singleLine = true,
                textStyle = TextStyle(color = primaryText, fontSize = 14.sp),
                cursorBrush = SolidColor(BrandPink),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        Spacer(Modifier.width(8.dp))
        Box(
            modifier = Modifier
                .clip(Capsule())
                .background(BrandPink)
                .clickable(onClick = onSearch)
                .padding(horizontal = 12.dp, vertical = 6.dp),
        ) {
            Text(text = "搜索", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Medium)
        }
    }
}

@Composable
private fun SpecialUpCandidateList(
    items: List<UpCandidateItem>,
    loading: Boolean,
    saving: Boolean,
    cardBg: Color,
    primaryText: Color,
    secondaryText: Color,
    onPick: (UpCandidateItem) -> Unit,
) {
    if (loading && items.isEmpty()) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(text = "正在加载关注列表…", color = secondaryText, fontSize = 13.sp)
        }
        return
    }
    if (items.isEmpty()) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(text = "暂无匹配 UP 主，可输入数字 UID 直接添加", color = secondaryText, fontSize = 13.sp)
        }
        return
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(items, key = { it.mid }) { item ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(cardBg)
                    .clickable(enabled = !saving) { onPick(item) }
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AsyncImage(
                    model = item.face,
                    contentDescription = item.name,
                    modifier = Modifier.size(40.dp).clip(CircleShape).background(secondaryText.copy(alpha = 0.15f)),
                    contentScale = ContentScale.Crop,
                )
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = item.name,
                        color = primaryText,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (item.desc.isNotBlank()) {
                        Text(
                            text = item.desc,
                            color = secondaryText,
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

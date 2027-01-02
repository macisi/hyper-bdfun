package com.aritxonly.bdfun.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.aritxonly.bdfun.appMaterialColors
import com.aritxonly.bdfun.core.application.EmojiPanelStateHolder
import com.aritxonly.bdfun.core.application.EmoteStore
import com.aritxonly.bdfun.core.application.VideoLinkTitleStore
import com.aritxonly.bdfun.core.common.Outcome
import com.aritxonly.bdfun.core.domain.DynamicFeedTab
import com.aritxonly.bdfun.core.domain.DynamicReportReason
import com.aritxonly.bdfun.core.domain.EmoteRepository
import com.aritxonly.bdfun.core.domain.FeedPageRepository
import com.aritxonly.bdfun.core.domain.SearchHistoryCodec
import com.aritxonly.bdfun.core.domain.SettingsEditor
import com.aritxonly.bdfun.core.domain.SettingsPreferences
import com.aritxonly.bdfun.core.domain.VideoLinkTitleRepository
import com.aritxonly.bdfun.core.model.comment.EmoteItem
import com.aritxonly.bdfun.core.model.feed.FeedAttachments
import com.aritxonly.bdfun.core.model.feed.FeedAuthor
import com.aritxonly.bdfun.core.model.feed.FeedCounts
import com.aritxonly.bdfun.core.model.feed.FeedItem
import com.aritxonly.bdfun.core.model.feed.FeedItemAuthor
import com.aritxonly.bdfun.core.model.feed.FeedLiveUser
import com.aritxonly.bdfun.core.model.feed.FeedPage
import com.aritxonly.bdfun.core.model.feed.FeedPortal
import com.aritxonly.bdfun.core.model.feed.FeedUpPage
import com.aritxonly.bdfun.core.model.video.ResolvedVideoLink
import com.aritxonly.bdfun.core.model.video.VideoItem
import com.aritxonly.bdfun.core.model.video.VideoItemExtras
import com.aritxonly.bdfun.feature.feed.application.FeedStateHolder
import com.aritxonly.bdfun.feature.settings.application.SettingsStateHolder
import com.aritxonly.bdfun.feature.settings.presentation.LocalSettingsBindings
import com.aritxonly.bdfun.feature.settings.presentation.SettingsBindings
import com.aritxonly.bdfun.hyperDarkColors
import com.aritxonly.bdfun.hyperLightColors
import com.aritxonly.bdfun.presentation.EmotePresentationState
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.runBlocking
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Preview(name = "动态页 · 手机", widthDp = 393, heightDp = 852, showBackground = true)
@Composable
internal fun FeedPagePhonePreview() = FeedPagePreviewSurface(dark = false)

@Preview(name = "动态页 · 平板宽屏", widthDp = 880, heightDp = 1100, showBackground = true)
@Composable
internal fun FeedPageTabletPreview() = FeedPagePreviewSurface(dark = false)

/**
 * 组装动态页预览宿主：用纯内存依赖替代 AppGraph 单例，避免 layoutlib 未跑 Application.onCreate 时崩溃。
 */
@Composable
private fun FeedPagePreviewSurface(dark: Boolean) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val settings = rememberPreviewSettingsBindings(scope)
    val richText = rememberPreviewRichTextDependencies(scope)
    val photoViewer = remember { PhotoViewerStateHolder() }
    val feedState = rememberPreviewFeedState(scope)
    val menuUi = remember { FeedCardMenuUi() }
    val actions = rememberFeedActions(
        state = feedState,
        scope = scope,
        context = context,
        loggedIn = true,
        menu = menuUi,
        onOpenVideo = {},
        onOpenFeed = {},
    )
    val autoPlayId = remember { mutableStateOf<String?>(null) }
    val statusTop = rememberStatusBarTop()
    // 不走 rememberFeedMedia，避免预览态直接读取 AppGraph.settings。
    val media = remember {
        FeedMedia(autoPlay = false, autoPlayId = autoPlayId, muted = true, onToggleMute = {})
    }
    val ring = remember { FeedAvatarRingState() }

    BdFunTheme(
        dark = dark,
        lightColors = hyperLightColors(),
        darkColors = hyperDarkColors(),
        materialColors = appMaterialColors(dark),
        blurEnabled = false,
        refractionEnabled = false,
        fontScale = 1f,
        hapticsEnabled = false,
        predictiveBackEnabled = false,
    ) {
        WithOfficialMiuixGlass {
            CompositionLocalProvider(
                LocalSettingsBindings provides settings,
                LocalRichTextDependencies provides richText,
                LocalPhotoViewer provides photoViewer,
            ) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(MiuixTheme.colorScheme.background),
                ) {
                    FeedGrid(
                        state = feedState,
                        statusTop = statusTop,
                        actions = actions,
                        media = media,
                        ring = ring,
                        onSelectUp = {},
                        onExitUp = {},
                        listState = rememberLazyStaggeredGridState(),
                    )
                    val sidebarInset = dynamicSidebarWidth(LocalConfiguration.current.screenWidthDp.toFloat()).dp
                    FeedTopBar(
                        tabs = DynamicFeedTab.entries,
                        selectedIndex = 0,
                        onSelect = {},
                        startInset = sidebarInset,
                        modifier = Modifier.align(Alignment.TopCenter),
                    )
                }
            }
        }
    }
}

@Composable
private fun rememberPreviewFeedState(scope: CoroutineScope): FeedState = remember(scope) {
    val holder = FeedStateHolder(PreviewFeedPageRepository(), initialType = "all", loadPortal = true)
    // 首帧渲染前同步灌入样例数据，layoutlib 静态截图也能直接看到完整列表与 UP 栏。
    runBlocking { holder.ensureLoaded(loggedIn = true) }
    FeedState(holder, scope)
}

@Composable
private fun rememberPreviewSettingsBindings(scope: CoroutineScope): SettingsBindings = remember(scope) {
    val holder = SettingsStateHolder.create(PreviewSettingsPreferences(), PreviewSearchHistoryCodec(), scope)
    SettingsBindings(scope, holder)
}

@Composable
private fun rememberPreviewRichTextDependencies(scope: CoroutineScope): RichTextDependencies = remember(scope) {
    val emoteStore = EmoteStore(object : EmoteRepository {
        override suspend fun replyEmotes(): Outcome<List<EmoteItem>> = Outcome.Success(emptyList())
    })
    val titleStore = VideoLinkTitleStore(object : VideoLinkTitleRepository {
        override suspend fun resolve(token: String): Outcome<ResolvedVideoLink?> = Outcome.Success(null)
    })
    RichTextDependencies(
        emotes = EmotePresentationState(emoteStore, scope),
        titles = titleStore,
        createEmojiPanel = { EmojiPanelStateHolder(emoteStore, it) },
        openVideo = { _, _ -> },
    )
}

private class PreviewSettingsPreferences : SettingsPreferences {
    private val data = mutableMapOf<String, Any?>()
    override fun contains(key: String): Boolean = data.containsKey(key)
    override fun getBoolean(key: String, default: Boolean): Boolean = data[key] as? Boolean ?: default
    override fun getInt(key: String, default: Int): Int = data[key] as? Int ?: default
    override fun getFloat(key: String, default: Float): Float = data[key] as? Float ?: default
    override fun getString(key: String, default: String?): String? = data[key] as? String ?: default
    @Suppress("UNCHECKED_CAST")
    override fun getStringSet(key: String, default: Set<String>?): Set<String>? =
        data[key] as? Set<String> ?: default
    override fun edit(): SettingsEditor = object : SettingsEditor {
        private val pending = mutableMapOf<String, Any?>()
        private val removals = mutableSetOf<String>()
        override fun putBoolean(key: String, value: Boolean) = apply { pending[key] = value }
        override fun putInt(key: String, value: Int) = apply { pending[key] = value }
        override fun putFloat(key: String, value: Float) = apply { pending[key] = value }
        override fun putString(key: String, value: String?) = apply { pending[key] = value }
        override fun putStringSet(key: String, value: Set<String>?) = apply { pending[key] = value }
        override fun remove(key: String) = apply { removals.add(key) }
        override fun apply() {
            removals.forEach(data::remove)
            data.putAll(pending)
        }
    }
}

private class PreviewSearchHistoryCodec : SearchHistoryCodec {
    override fun decode(raw: String): List<String> = emptyList()
    override fun encode(items: List<String>): String = ""
}

private class PreviewFeedPageRepository : FeedPageRepository {
    override suspend fun dynamicPage(type: String, offset: String, hostMid: Long?): Outcome<FeedPage> =
        Outcome.Success(FeedPage(items = previewFeedItems(), offset = "", hasMore = false))

    override suspend fun dynamicPortal(): Outcome<FeedPortal> = Outcome.Success(
        FeedPortal(
            upList = FeedUpPage(items = previewAuthors(), offset = "", hasMore = false),
            liveUsers = listOf(
                FeedLiveUser(mid = 1001L, name = "影视飓风", face = "", roomId = 21452505L, title = "4K 拍摄幕后直播"),
            ),
            liveCount = 1,
        ),
    )

    override suspend fun dynamicUpList(offset: String): Outcome<FeedUpPage> =
        Outcome.Success(FeedUpPage(items = emptyList(), offset = "", hasMore = false))

    override suspend fun likeFeed(id: String, like: Boolean): Outcome<Boolean> = Outcome.Success(true)
    override suspend fun reportDynamic(dynamicId: String, accusedMid: Long, reason: DynamicReportReason): Outcome<Unit> =
        Outcome.Success(Unit)
}

private fun previewAuthors(): List<FeedAuthor> = listOf(
    FeedAuthor(mid = 163637592L, name = "老师好我叫何同学", face = "", hasUpdate = true),
    FeedAuthor(mid = 25876945L, name = "极客湾Geekerwan", face = "", hasUpdate = true),
    FeedAuthor(mid = 254463269L, name = "毕导", face = "", hasUpdate = false),
    FeedAuthor(mid = 23947287L, name = "小约翰可汗", face = "", hasUpdate = true),
    FeedAuthor(mid = 517327498L, name = "罗翔说刑法", face = "", hasUpdate = false),
    FeedAuthor(mid = 9824766L, name = "泛式", face = "", hasUpdate = false),
)

private fun previewFeedItems(): List<FeedItem> = listOf(
    previewVideoFeedItem(),
    previewImageFeedItem(),
    previewTextFeedItem(),
    previewForwardedFeedItem(),
    previewPgcFeedItem(),
)

private fun previewVideoFeedItem() = FeedItem(
    id = "9001001",
    author = FeedItemAuthor(name = "极客湾Geekerwan", face = "", mid = 25876945L, authorVip = true, ipLocation = "浙江"),
    time = "18 分钟前 · 投稿了视频",
    text = "实测这一代移动端 GPU 的能效曲线，高频下的功耗墙控制比预期稳了不少，完整测试数据放在视频里了。",
    images = emptyList(),
    video = VideoItem(
        bvid = "BV1xx411c7mD",
        aid = 1001001L,
        title = "年度旗舰芯片横评：性能、能效与重载游戏表现全解析",
        cover = "preview://video-cover-1",
        ownerName = "极客湾Geekerwan",
        ownerFace = "",
        ownerMid = 25876945L,
        play = 684_000L,
        danmaku = 5_420L,
        duration = 1_125,
        pubdate = 1_760_000_000L,
        extras = VideoItemExtras(isFollowed = true),
    ),
    counts = FeedCounts(like = 34200, comment = 2180, forward = 960, liked = false),
)

private fun previewImageFeedItem() = FeedItem(
    id = "9001002",
    author = FeedItemAuthor(name = "老师好我叫何同学", face = "", mid = 163637592L, authorVip = false, ipLocation = "北京"),
    time = "1 小时前",
    text = "工作室新搭好的工作台试拍了几组样张，自然光透过百叶窗打在桌面上的层次感很舒服，周末把花絮剪出来。",
    images = listOf("preview://img1", "preview://img2", "preview://img3"),
    video = null,
    counts = FeedCounts(like = 18900, comment = 1240, forward = 430, liked = true),
    attachments = FeedAttachments(title = "新桌面工作台阶段记录"),
)

private fun previewTextFeedItem() = FeedItem(
    id = "9001003",
    author = FeedItemAuthor(name = "罗翔说刑法", face = "", mid = 517327498L, authorVip = true, ipLocation = "北京"),
    time = "3 小时前",
    text = "读书的时候常常发现，真正难的不是记住结论，而是在具体情境里分辨权利与义务的边界。与诸君共勉。",
    images = emptyList(),
    video = null,
    counts = FeedCounts(like = 25600, comment = 1830, forward = 2150, liked = true),
)

private fun previewForwardedFeedItem() = FeedItem(
    id = "9001004",
    author = FeedItemAuthor(name = "泛式", face = "", mid = 9824766L, authorVip = true, ipLocation = "上海"),
    time = "5 小时前",
    text = "这一期讲得太扎实了，尤其是对比不同年代动画分镜节奏的那段，值得反复拉进度条看一遍！",
    images = emptyList(),
    video = null,
    counts = FeedCounts(like = 8420, comment = 512, forward = 308),
    attachments = FeedAttachments(
        orig = FeedItem(
            id = "9000999",
            author = FeedItemAuthor(name = "瓶子君152", face = "", mid = 7349L),
            time = "昨天",
            text = "耗时两周把近十年剧场版名场面剪进同一条时间线，欢迎在评论区聊聊你最喜欢的一幕。",
            images = emptyList(),
            video = VideoItem(
                bvid = "BV1yy411c7xK",
                aid = 1000999L,
                title = "十年剧场版作画高光混剪",
                cover = "preview://video-cover-2",
                ownerName = "瓶子君152",
                ownerFace = "",
                ownerMid = 7349L,
                play = 412_000L,
                danmaku = 3_190L,
                duration = 486,
                pubdate = 1_759_900_000L,
            ),
            counts = FeedCounts(like = 15200, comment = 870, forward = 620),
        ),
    ),
)

private fun previewPgcFeedItem() = FeedItem(
    id = "9001005",
    author = FeedItemAuthor(name = "哔哩哔哩番剧", face = "", mid = 928123L, authorVip = false),
    time = "6 小时前 · 更新了剧集",
    text = "第 12 话现已上线，本周继续开启北方高原的新旅程。",
    images = emptyList(),
    video = null,
    counts = FeedCounts(like = 42100, comment = 3650, forward = 1480),
    attachments = FeedAttachments(
        pgcCover = "preview://pgc-cover",
        pgcTitle = "葬送的芙莉莲 第二季 第 12 话",
        pgcLabel = "番剧",
        pgcSeasonId = 48001L,
        pgcEpId = 90012L,
    ),
)

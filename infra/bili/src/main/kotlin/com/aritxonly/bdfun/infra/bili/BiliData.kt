package com.aritxonly.bdfun.infra.bili

import com.aritxonly.bdfun.core.common.Outcome
import com.aritxonly.bdfun.core.domain.*
import com.aritxonly.bdfun.core.model.settings.AUTO_CDN_ID
import com.aritxonly.bdfun.core.model.user.UserProfile
import com.aritxonly.bdfun.core.model.video.DanmakuItem
import com.aritxonly.bdfun.core.model.video.VideoDimension
import com.aritxonly.bdfun.core.model.video.VideoItem
import com.aritxonly.bdfun.infra.bili.live.BiliLiveConnection
import com.aritxonly.bdfun.infra.bili.live.LiveDanmakuClient
import kotlinx.coroutines.CoroutineScope
import okhttp3.OkHttpClient

/** B 站数据源统一深门面：收口鉴权、CDN 自动选路、会话与全部领域仓储，对上不暴露传输层细节。 */
class BiliData private constructor(
    private val api: BiliApiContext,
    val automaticCdn: AutoCdnSelector,
    webFeed: () -> Boolean,
) {
    val loginStatus: LoginStatus = LoginStatus { api.isLoggedIn }
    val isLoggedIn: Boolean get() = api.isLoggedIn
    val mid: Long get() = api.mid

    fun cookieHeader(): String = api.cookieJar.header()
    fun cachedVideoDimension(bvid: String): VideoDimension? = api.cachedVideoDimension(bvid)
    fun prefetchVideoDimensions(items: List<VideoItem>) = api.prefetchVideoDimensions(items)
    suspend fun refreshOAuthTokenIfNeeded(): Boolean = api.refreshOAuthTokenIfNeeded()
    suspend fun playbackFallback(request: VideoStreamRequest): String? =
        api.resolvePlaybackFallback(request.detail, request.cid, request.quality)
    suspend fun danmakuSegment(cid: Long, index: Int): List<DanmakuItem> = api.danmakuSegment(cid, index)
    fun liveDanmakuConnection(scope: CoroutineScope): LiveDanmakuConnection =
        BiliLiveConnection(LiveDanmakuClient(scope, webSocketFactory = api.webSocketClient, log = api.log))

    private val webLogin by lazy { BiliWebLoginRepository(api) }
    suspend fun completeWebLogin(header: String): Outcome<UserProfile> = webLogin.complete(header)

    private val tracking by lazy { BiliPlaybackTrackingRepository(api) }
    val account: AccountRepository by lazy { BiliAccountRepository(api) }
    val qrLogin: QrLoginRepository by lazy { BiliQrLoginRepository(api) }
    val feed: FeedRepository by lazy { BiliFeedRepository(api, webFeed) }
    val feedPage: FeedPageRepository by lazy { BiliFeedPageRepository(api) }
    val feedDetail: FeedDetailRepository by lazy { BiliFeedDetailRepository(api) }
    val dynamicBadge: DynamicBadgeRepository by lazy { BiliDynamicBadgeRepository(api) }
    val video: VideoRepository by lazy { BiliVideoRepository(api) }
    val videoEntry: VideoEntryRepository by lazy { BiliVideoEntryRepository(api) }
    val videoPlayback: VideoPlaybackRepository by lazy { BiliVideoPlaybackRepository(api) }
    val videoMetadata: VideoMetadataRepository by lazy { BiliVideoMetadataRepository(api) }
    val videoActions: VideoActionsRepository by lazy { BiliVideoActionsRepository(api) }
    val playbackTracking: PlaybackHistoryRepository get() = tracking
    val sponsor: SponsorRepository get() = tracking
    val inlineVideo: InlineVideoRepository by lazy { BiliInlineVideoRepository(api) }
    val videoLinkTitle: VideoLinkTitleRepository by lazy { BiliVideoLinkTitleRepository(api) }
    val portraitFeed: PortraitFeedRepository by lazy { BiliPortraitFeedRepository(api) }
    val recommendationActions: RecommendationActionsRepository by lazy { BiliRecommendationActionsRepository(api) }
    val commentContent: CommentContentRepository by lazy { BiliCommentContentRepository(api) }
    val commentImage: CommentImageRepository by lazy { BiliCommentImageRepository(api) }
    val emote: EmoteRepository by lazy { BiliEmoteRepository(api) }
    val library: LibraryRepository by lazy { BiliLibraryRepository(api) }
    val space: SpaceRepository by lazy { BiliSpaceRepository(api) }
    val relation: RelationRepository by lazy { BiliRelationRepository(api) }
    val followGroups: FollowGroupRepository by lazy { BiliFollowGroupRepository(api) }
    val followResults: kotlinx.coroutines.flow.SharedFlow<Pair<Long, Boolean>> get() = api.followResults
    val search: SearchRepository by lazy { BiliSearchRepository(api) }
    val mine: MineRepository by lazy { BiliMineRepository(api) }
    val mineCollection: MineCollectionRepository by lazy { BiliMineCollectionRepository(api) }
    val live: LiveRepository by lazy { BiliLiveRepository(api) }
    val liveDiscover: LiveDiscoverRepository by lazy { BiliLiveDiscoverRepository(api) }
    val bangumiDiscover: PgcDiscoverRepository by lazy { BiliPgcDiscoverRepository(api, cinema = false) }
    val cinemaDiscover: PgcDiscoverRepository by lazy { BiliPgcDiscoverRepository(api, cinema = true) }
    val pgcRank: PgcRankRepository by lazy { BiliPgcRankRepository(api) }
    val pgcFollow: PgcFollowRepository by lazy { BiliPgcFollowRepository(api) }
    val popular: PopularRepository by lazy { BiliPopularRepository(api) }
    val privateChat: PrivateChatRepository by lazy { BiliPrivateChatRepository(api) }
    val messageSessions: MessageSessionsRepository by lazy { BiliMessageSessionsRepository(api) }
    val messageManagement: MessageManagementRepository by lazy { BiliMessageManagementRepository(api) }
    val messageBadge: MessageBadgeRepository by lazy { BiliMessageBadgeRepository(api) }
    val messageFeed: MessageFeedRepository by lazy { BiliMessageFeedRepository(api) }
    val bgm: BgmRepository by lazy { BiliBgmRepository(api) }
    val topic: TopicRepository by lazy { BiliTopicRepository(api) }

    companion object {
        internal fun create(
            cookieJar: BiliCookieJar,
            client: OkHttpClient,
            webSocketClient: OkHttpClient = client,
            host: BiliHost = BiliHost.JvmDefault,
            debug: Boolean = false,
            log: (String, String) -> Unit = { _, _ -> },
            autoCdnCache: AutoCdnCache? = null,
            initialWbiKeys: Pair<String, String>? = null,
            webFeed: () -> Boolean = { false },
        ): BiliData {
            var resolveAutoCdn: () -> CdnService? = { null }
            val api = BiliApiContext(
                cookieJar = cookieJar,
                client = client,
                webSocketClient = webSocketClient,
                host = host,
                debug = debug,
                log = log,
                cdnResolver = { id ->
                    if (id == AUTO_CDN_ID) {
                        resolveAutoCdn() ?: CdnServices.first()
                    } else {
                        CdnServices.firstOrNull { it.id == id } ?: CdnServices.first()
                    }
                },
                initialWbiKeys = initialWbiKeys,
            )
            val selector = AutoCdnSelector(
                sampleUrl = { cancellableCatching { api.cdnSampleUrl() }.getOrNull() },
                cache = autoCdnCache,
                log = log,
            )
            resolveAutoCdn = selector::currentService
            return BiliData(api, selector, webFeed)
        }
    }
}

package com.aritxonly.bdfun.di

import com.aritxonly.bdfun.playback.publishFeedLiveUsers
import com.aritxonly.bdfun.playback.publishLiveFollowers
import com.aritxonly.bdfun.navigateToVideoByBvid
import android.content.Context
import com.aritxonly.bdfun.feature.feed.presentation.FeedState
import com.aritxonly.bdfun.feature.home.presentation.HomeFeedState
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.map
import com.aritxonly.bdfun.core.domain.*
import com.aritxonly.bdfun.core.application.SessionResourceSlot
import com.aritxonly.bdfun.core.application.identity
import com.aritxonly.bdfun.infra.bili.BILI_UA
import com.aritxonly.bdfun.infra.bili.BiliData
import com.aritxonly.bdfun.BuildConfig
import com.aritxonly.bdfun.AppThemePalette
import com.aritxonly.bdfun.core.application.rollout.RemoteSettingsController
import com.aritxonly.bdfun.core.model.pgc.PgcRankChannel
import com.aritxonly.bdfun.data.*
import com.aritxonly.bdfun.feature.pgc.application.toSpec
import com.aritxonly.teakui.settings.TeakDebugLog

/** 使用 applicationContext，避免进程级依赖持有 Activity。 */
internal class AppContainer(
    private val bili: BiliData,
    val settings: SettingsStore,
    context: Context?,
    private val remoteSettings: RemoteSettingsController,
) {
    val themePalette = AppThemePalette { settings.colorStyle }
    private var closed = false
    private val closeables = java.util.concurrent.CopyOnWriteArrayList<() -> Unit>()
    private val sessionResets = com.aritxonly.bdfun.core.application.SessionResetRegistry()
    private val presentationScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    val videoCache by lazy { context?.let { app ->
        com.aritxonly.bdfun.core.application.DownloadQueueStateHolder(
            com.aritxonly.bdfun.infra.storage.AndroidVideoCacheStorage(app),
            com.aritxonly.bdfun.infra.bili.BiliVideoCacheTransfer(),
            CoroutineScope(SupervisorJob() + Dispatchers.IO), Dispatchers.Main.immediate,
            { CacheService.start(app) },
            refreshSource = { refreshCacheSource(bili, it, settings.codecPreference, settings.cdnService) { sessionController.identity } },
        ).also { it.initialize() }
    } }
    val loginStatus: LoginStatus = bili.loginStatus
    /** 视频页「回到首页」需要跨 Activity 通知主壳切回推荐页。 */
    val mainTabRequests = com.aritxonly.bdfun.MainTabRequestStateHolder()
    val videoLinkResolver: VideoLinkResolver = com.aritxonly.bdfun.infra.bili.BiliVideoLinkResolver()
    val liveReads by lazy {
        com.aritxonly.bdfun.feature.live.application.LiveReadAccess(
            bili.live, loginStatus,
            com.aritxonly.bdfun.infra.bili.mapper.BiliLiveMessageDecoder())
    }
    fun liveDanmakuConnection(scope: CoroutineScope): LiveDanmakuConnection = bili.liveDanmakuConnection(scope)
    fun createLivePlayback(context: Context): com.aritxonly.bdfun.feature.live.presentation.LivePlaybackRuntime =
        com.aritxonly.bdfun.playback.AndroidLivePlaybackRuntime(
            com.aritxonly.bdfun.infra.playback.Media3LivePlayback(
                context.applicationContext,
                com.aritxonly.bdfun.R.layout.teak_player_view,
                // 直播 CDN 要 Cookie/Referer，否则有地址也黑屏。
                bili.cookieHeader(),
            ))
    fun liveRoomState(id: Long, scope: CoroutineScope, connection: LiveDanmakuConnection, playback: LivePlayback) =
        createLiveRoomStateHolder(id, liveReads, connection, playback, scope, settings) {
            if (loginStatus.isLoggedIn()) session.value?.mid ?: 0L else 0L
        }
    val accountRepository: AccountRepository get() = bili.account
    val collectionDependencies by lazy { createCollectionDependencies(bili) }
    fun relationFeedStateHolder(mid: Long, fans: Boolean, frequent: Boolean): com.aritxonly.bdfun.feature.relations.application.RelationFeedStateHolder {
        val identity = sessionController.identity
        return com.aritxonly.bdfun.feature.relations.application.RelationFeedStateHolder(
            bili.relation, mid, fans, frequent,
            identity.mid, { sessionController.state.value.user?.mid }, bili::isLoggedIn,
            { !closed && sessionController.identity == identity })
    }
    fun createQrLogin() = com.aritxonly.bdfun.feature.login.application.QrLoginStateHolder(bili.qrLogin)
    val sessionController = createSessionController(context)
    val session = com.aritxonly.bdfun.presentation.SessionPresentationStateHolder(sessionController, presentationScope)
    private fun createSessionController(context: Context?): com.aritxonly.bdfun.core.application.SessionStateHolder {
        val cache = context?.let { com.aritxonly.bdfun.infra.storage.AndroidSessionProfileCache(it) }
        val cached = cache?.let {
            com.aritxonly.bdfun.core.application.restoreCachedSessionProfile(it, bili.isLoggedIn, bili.mid)
        }
        return com.aritxonly.bdfun.core.application.SessionStateHolder(accountRepository, cache, cached)
    }
    val videoReadCache = com.aritxonly.bdfun.feature.video.application.VideoReadCache {
        sessionController.state.value.let {
            com.aritxonly.bdfun.feature.video.application.VideoReadCacheOwner(it.user?.mid, it.revision)
        }
    }
    // 同一实例供自动选档与「默认清晰度按网络类型二选一」复用，避免两处各造一份网络读取逻辑。
    val networkBandwidthSource = com.aritxonly.bdfun.infra.playback.AndroidNetworkBandwidthSource(context)
    val automaticVideoQuality = AutomaticVideoQualitySelector(networkBandwidthSource)
    val playbackProgress: PlaybackProgressRepository by lazy { com.aritxonly.bdfun.infra.storage.AndroidPlaybackProgressRepository(context, accountId = ::effectiveAccountMid) }
    val playbackTrackingRepository get() = bili.playbackTracking
    val videoEntryRepository: VideoEntryRepository get() = bili.videoEntry
    internal val portraitPreloader = PortraitPreloader(
        context?.applicationContext,
        bili.portraitFeed,
        bili.video,
        bili.videoPlayback,
        bili::playbackFallback,
        automaticVideoQuality,
    ) {
        com.aritxonly.bdfun.core.domain.resolveInitialVideoAudioOnly(
            settings.defaultAudioOnlyMode,
            networkBandwidthSource.isCellular(),
        )
    }
    val videoRepository: VideoRepository = portraitPreloader.repository()
    val videoMetadataRepository: VideoMetadataRepository get() = bili.videoMetadata
    private val liveDanmakuCache by lazy { LiveDanmakuRulesCache(videoMetadataRepository) }
    fun liveDanmakuRules() = liveDanmakuCache.current(sessionController.identity)
    val videoActionsRepository: VideoActionsRepository get() = bili.videoActions
    val videoPlaybackRepository: VideoPlaybackRepository = portraitPreloader.playbackRepository()
    private val bufferHistory by lazy { com.aritxonly.bdfun.infra.storage.AndroidBufferHistoryStore(requireNotNull(context)) }
    fun createPlaybackController(context: Context, decoderMode: Int): com.aritxonly.bdfun.feature.video.presentation.VideoPlaybackPlatform = com.aritxonly.bdfun.playback.AndroidVideoPlaybackPlatform(
            com.aritxonly.bdfun.infra.playback.Media3PlaybackController(context.applicationContext, decoderMode,
                com.aritxonly.bdfun.core.domain.buffering.BufferSession(bufferHistory),
                { (effectiveAccountMid().takeIf { it > 0L }?.toString().orEmpty()) to settings.adaptiveBuffering },
                settings.loudnessEq,
                if (BuildConfig.DEBUG) { message -> LogCollector.record("PLAYBACK_TRACE", message) } else null), mediaControls, playbackNotifications, decoderMode)
    private val playbackSession = com.aritxonly.bdfun.core.application.PlaybackSessionStateHolder(presentationScope)
    val playbackSessionState get() = playbackSession.state
    val appScope: CoroutineScope get() = presentationScope
    val liveUpdateNotifier = context?.let { com.aritxonly.bdfun.playback.HyperLiveUpdateNotifier(it.applicationContext) }
    private val backgroundQueueLoader by lazy {
        com.aritxonly.bdfun.core.application.BackgroundQueueLoader(videoRepository, videoPlaybackRepository, playbackQueue) {
            defaultVideoQuality(networkBandwidthSource.isCellular(), settings.wifiQualityPreference, settings.cellularQualityPreference)
        }
    }
    private val listenContinuation by lazy {
        com.aritxonly.bdfun.playback.createListenContinuationCoordinator(
            context, settings, networkBandwidthSource::isCellular, playbackSession, playbackQueue, backgroundQueueLoader,
        )
    }
    val backgroundPlayback by lazy {
        com.aritxonly.bdfun.ui.BackgroundPlaybackStateHolder(playbackSession, presentationScope,
            backgroundQueueLoader, com.aritxonly.bdfun.playback.backgroundPlaybackPorts { settings },
            playbackQueue,
            { detail, cid -> liveUpdateNotifier?.onEpisodeMetadata(detail, cid) },
            { enabled -> liveUpdateNotifier?.onAudioOnlyChanged(enabled) },
            playbackNotifications).also { it.bindContinuation(listenContinuation) }
    }
    val listenMusic by lazy {
        com.aritxonly.bdfun.playback.createListenMusicRuntime(
            context, bili.library, playbackSession, playbackQueue, localVideoCollection, listenContinuation,
        )
    }
    val discDependencies by lazy {
        com.aritxonly.bdfun.ui.DiscDependencies(backgroundPlayback, com.aritxonly.bdfun.ui.DiscDiagnostics(
            { if (BuildConfig.DEBUG) LiveCounters.discInstances++ },
            { if (BuildConfig.DEBUG) LiveCounters.discInstances-- },
            { message -> FreezeWatchdog.log("DISC", message) },
        ))
    }
    val playbackQueue = sessionResets.register(com.aritxonly.bdfun.core.application.PlaybackQueueStateHolder()) {
        it.clear()
        playbackSession.clearListenListSelection()
    }
    val localVideoCollection = com.aritxonly.bdfun.core.application.LocalVideoCollectionStateHolder()
    val mediaControls = com.aritxonly.bdfun.core.application.MediaControlsRegistry()
    val playbackNotifications by lazy {
        com.aritxonly.bdfun.infra.playback.PlaybackMediaNotificationCoordinator(context).also { closeables += it::close }
    }
    val playbackPauses = com.aritxonly.bdfun.core.application.PlaybackPauseRegistry()
    val pictureInPicturePages = com.aritxonly.bdfun.core.application.PictureInPicturePageRegistry()
    private val emoteImages by lazy { context?.let(::createEmoteImageLoader) }
    private fun effectiveAccountMid(): Long =
        sessionController.state.value.user?.mid ?: bili.mid.takeIf { bili.isLoggedIn && it > 0L } ?: 0L

    private val emoteStore by sessionResets.lazy({ com.aritxonly.bdfun.core.application.EmoteStore(
        bili.emote,
        context?.let { com.aritxonly.bdfun.infra.storage.FileEmoteCache(java.io.File(it.filesDir, "emote_panels")) },
        ::effectiveAccountMid) }, { it.clear() })
    val emotes by lazy { com.aritxonly.bdfun.presentation.EmotePresentationState(emoteStore, presentationScope) }
    private val linkTitles by sessionResets.lazy({ com.aritxonly.bdfun.core.application.VideoLinkTitleStore(bili.videoLinkTitle) }, { it.clear() })
    val richTextDependencies by lazy {
        com.aritxonly.bdfun.ui.RichTextDependencies(emotes, linkTitles,
            { scope -> com.aritxonly.bdfun.core.application.EmojiPanelStateHolder(emoteStore, scope) },
            { context, bvid -> navigateToVideoByBvid(context, bvid) }, emoteImages)
    }
    val commentLikesStore = sessionResets.register(com.aritxonly.bdfun.core.application.CommentLikeStore()) { it.clear() }
    val commentLikes by lazy { com.aritxonly.bdfun.presentation.CommentLikePresentationState(commentLikesStore, presentationScope) }
    val commentContentRepository: CommentContentRepository get() = bili.commentContent
    val feedRepository: FeedRepository get() = bili.feed
    private data class HomeSlot(val job: Job, val view: HomeFeedState)
    private val homeFirstScreenReadiness = com.aritxonly.bdfun.core.application.HomeFirstScreenReadiness()
    val homeFirstScreenReady = homeFirstScreenReadiness.state
    /** 首页推荐与视频页「相关推荐」共用同一份反馈实现。 */
    val recommendationActions: RecommendationActionsRepository get() = bili.recommendationActions
    private val homeSlot = sessionResets.register(
        SessionResourceSlot({ sessionController.identity }, {
            val job = SupervisorJob(presentationScope.coroutineContext[Job])
            val scope = CoroutineScope(presentationScope.coroutineContext + job)
            val view = com.aritxonly.bdfun.feature.home.presentation.createHomeFeedState(
                feedRepository, videoRepository,
                recommendationActions, scope,
                optimizer = null,
                cache = context?.let { createHomeRecommendationCache(it, effectiveAccountMid(), web = false, prefetchDimensions = bili::prefetchVideoDimensions) },
                blockUser = { mid -> commentContentRepository.block(mid) })
            homeFirstScreenReadiness.bind(view.firstScreenReady, scope)
            HomeSlot(job, view)
        }, { slot -> homeFirstScreenReadiness.clear(); slot.view.close(); slot.job.cancel() }),
    ) { it.clearStale() }
    val homeFeedState: HomeFeedState get() = homeSlot.get().view
    // 首页「直播」「番剧」两段：与推荐页同一套壳，状态在各自 feature 下，接口走 infra 仓储。
    val livePageState by sessionResets.lazy({
        com.aritxonly.bdfun.presentation.live.LivePageStateHolder(
            bili.liveDiscover, liveUpdateNotifier::publishLiveFollowers)
    }, { it.clear() })
    val bangumiPageState by sessionResets.lazy({
        com.aritxonly.bdfun.presentation.pgc.BangumiPageStateHolder(bili.bangumiDiscover)
    }, { it.clear() })
    // 首页「热门」段：单列表分页，接口与 PiliPlus 热门页一致。
    val popularPageState by lazy {
        com.aritxonly.bdfun.presentation.popular.PopularPageStateHolder(bili.popular)
    }
    val bangumiRankState by lazy {
        com.aritxonly.bdfun.feature.pgc.application.BangumiRankStateHolder(
            repository = bili.pgcRank,
            channelSpec = PgcRankChannel.Bangumi.toSpec(),
        ).also { closeables += it::close }
    }
    // 首页「影视」段：界面与番剧页完全同构，只是数据换成电影/电视剧/纪录片/综艺。
    val cinemaPageState by sessionResets.lazy({
        com.aritxonly.bdfun.presentation.pgc.BangumiPageStateHolder(bili.cinemaDiscover)
    }, { it.clear() })
    val cinemaRankState by lazy {
        com.aritxonly.bdfun.feature.pgc.application.BangumiRankStateHolder(
            repository = bili.pgcRank,
            channelSpec = PgcRankChannel.Cinema.toSpec(),
        ).also { closeables += it::close }
    }
    /** 单榜全量页用：每次进页面建一个，退出即丢，不占进程缓存。 */
    fun bangumiRankBoardState(
        rankId: Long,
        oid: String,
        title: String,
        channel: PgcRankChannel = PgcRankChannel.None,
    ): com.aritxonly.bdfun.feature.pgc.application.BangumiRankBoardStateHolder {
        val initialTab = com.aritxonly.bdfun.core.model.pgc.BangumiRankTab(rankId, title, oid)
        val sourceHolder = when (channel) {
            PgcRankChannel.Bangumi -> bangumiRankState
            PgcRankChannel.Cinema -> cinemaRankState
            PgcRankChannel.None -> null
        }
        return com.aritxonly.bdfun.feature.pgc.application.BangumiRankBoardStateHolder(
            repository = bili.pgcRank,
            initialTab = initialTab,
            initialTabs = sourceHolder?.currentTabs().orEmpty(),
            initialVipSeasons = sourceHolder?.cachedVipSeasons().orEmpty(),
            channelSpec = channel.toSpec(),
        )
    }

    private val dynamicFeedSlots by sessionResets.lazy({ DynamicFeedSlots(bili.feedPage, { sessionController.identity },
        { sessionController.identity.mid != null }, presentationScope, liveUpdateNotifier::publishFeedLiveUsers) }, { it.clearStale() })
    /** 动态页每个 Tab 独立列表状态；UP/直播 portal 只在「全部」加载后共享。 */
    fun dynamicFeedStateFor(type: String): FeedState = dynamicFeedSlots.stateFor(type)
    val dynamicFeedState: FeedState get() = dynamicFeedSlots.stateFor("all")
    fun inlineVideoStateHolder(bvid: String, quality: Int = settings.dynamicAutoPlayQuality) =
        com.aritxonly.bdfun.feature.feed.application.InlineVideoStateHolder(bili.inlineVideo, bvid) {
            InlineVideoPreferences(quality, settings.codecPreference, settings.cdnService)
        }
    fun createInlinePlayback(context: Context, bvid: String, muted: Boolean): com.aritxonly.bdfun.ui.InlinePlaybackRuntime {
        val controller = com.aritxonly.bdfun.infra.playback.Media3InlinePlaybackController(context, muted, BILI_UA,
            mapOf("Referer" to "https://www.bilibili.com/video/$bvid/"))
        return com.aritxonly.bdfun.ui.InlinePlaybackRuntime(controller, controller::bindSurface)
    }
    fun dynamicDetailStateHolder(initial: com.aritxonly.bdfun.data.FeedItem) =
        com.aritxonly.bdfun.feature.feed.application.FeedDetailStateHolder(bili.feedDetail, initial)
    val messageStore by sessionResets.lazy({
        com.aritxonly.bdfun.feature.message.application.MessageStateFactory(
            privateChat = bili.privateChat,
            sessions = bili.messageSessions,
            management = bili.messageManagement,
            badge = bili.messageBadge,
            feed = bili.messageFeed,
            currentIdentity = { sessionController.identity },
            isClosed = { closed },
        )
    }, { it.reset() })

    fun friendShareSender(): suspend (Long, String, Long, Long) -> Boolean {
        val owner = sessionController.identity
        return send@ { mid, text, aid, epId ->
            if (closed || owner.mid == null || sessionController.identity != owner) return@send false
            val result = bili.privateChat.shareToFriend(mid, text, aid, epId)
            result is com.aritxonly.bdfun.core.common.Outcome.Success && result.value
        }
    }

    fun privateChatStateHolder(session: MessageSession) = messageStore.privateChat(session)
    fun searchStateHolder() = com.aritxonly.bdfun.feature.search.application.SearchStateHolder(bili.search)
    fun messageSessionsStateHolder(pageType: Int = 1) = messageStore.sessions(pageType)
    fun messageToolsStateHolder(tool: com.aritxonly.bdfun.feature.message.application.MessageTool) = messageStore.tools(tool)
    fun messageBadgeStateHolder(owner: Long?) = messageStore.badge(owner)
    fun messageFeedStateHolder(kind: com.aritxonly.bdfun.feature.message.application.MessageFeedKind) = messageStore.feed(kind)
    val automaticCdn get() = bili.automaticCdn
    val dynamicBadgeRepository: DynamicBadgeRepository get() = bili.dynamicBadge
    val liveDiscoverRepository: LiveDiscoverRepository get() = bili.liveDiscover
    val libraryRepository: LibraryRepository get() = bili.library
    val spaceRepository: SpaceRepository get() = bili.space
    val relationRepository: RelationRepository get() = bili.relation
    val searchRepository: SearchRepository get() = bili.search
    fun cachedVideoDimension(bvid: String) = bili.cachedVideoDimension(bvid)
    suspend fun completeWebLogin(header: String) = bili.completeWebLogin(header)
    fun settingsCdnStateHolder() = com.aritxonly.bdfun.feature.settings.application.CdnSettingsStateHolder(automaticCdn)
    val mineLayout by lazy { com.aritxonly.bdfun.core.application.MineLayoutStateHolder(
        context?.let { com.aritxonly.bdfun.infra.storage.AndroidMineLayoutPreferences(it) } ?: object : MineLayoutPreferences {
            private var layout = com.aritxonly.bdfun.core.model.settings.MineLayout()
            override fun read() = layout
            override fun write(layout: com.aritxonly.bdfun.core.model.settings.MineLayout) { this.layout = layout }
        }) }
    private val mineProfileStore by sessionResets.lazy({ com.aritxonly.bdfun.feature.mine.application.MineProfileStore(System::currentTimeMillis) }, { it.clear() })
    val mineDependencies by lazy {
        createMineDependencies(
            mineRepository = bili.mine,
            libraryRepository = bili.library,
            mineCollectionRepository = bili.mineCollection,
            pgcFollowRepository = bili.pgcFollow,
            mineProfileStore = mineProfileStore,
            recent = sentHistory?.records ?: kotlinx.coroutines.flow.MutableStateFlow(emptyList()),
            mineLayout = mineLayout,
            playbackQueue = playbackQueue,
            currentIdentity = { sessionController.identity },
            isActive = { !closed },
        )
    }
    val libraryDependencies by lazy {
        createLibraryDependencies(bili.library, settings, playbackQueue, localVideoCollection) { sessionController.identity }
    }
    fun pgcFollowStateHolder(initialType: com.aritxonly.bdfun.core.model.pgc.PgcFollowType) =
        createPgcFollowStateHolder(bili.pgcFollow, initialType) { sessionController.identity }
    fun libraryStateHolder(): com.aritxonly.bdfun.feature.library.application.LibraryStateHolder {
        val identity = sessionController.identity
        return com.aritxonly.bdfun.feature.library.application.LibraryStateHolder(
            bili.library, { sessionController.identity == identity },
        )
    }
    fun spacePageResources(mid: Long) = SessionResourceSlot({ sessionController.identity }, {
        val identity = sessionController.identity
        com.aritxonly.bdfun.feature.space.application.SpaceStateHolder(
            mid, bili.space, bili.library,
            { !closed && sessionController.identity == identity })
    }, { it.close() })
    fun onboardingStateHolder(scope: CoroutineScope, step: Int) =
        com.aritxonly.bdfun.feature.onboarding.application.OnboardingStateHolder(
            settings.repository.appearance, settings.repository.general, settings.repository.playback,
            settings.state.map { Unit }, scope, step,
        )
    val videoStateFactory by lazy { com.aritxonly.bdfun.feature.video.application.VideoStateFactory(
        videoEntryRepository, videoRepository, videoPlaybackRepository, videoMetadataRepository,
        videoActionsRepository, playbackTrackingRepository, bili.sponsor) }
    val danmakuSegmentFeed by sessionResets.lazy({ com.aritxonly.bdfun.core.application.DanmakuSegmentFeed(bili::danmakuSegment) }, { it.clear() })
    val videoPageDependencies by lazy {
        com.aritxonly.bdfun.ui.VideoPageDependencies(videoStateFactory,
            com.aritxonly.bdfun.ui.PortraitDependencies(portraitPreloader), playbackProgress,
            com.aritxonly.bdfun.ui.VideoStorageDependencies(
                { checkNotNull(videoCache) { "视频下载存储尚未初始化" } }, { checkNotNull(sentHistory) { "发送记录存储尚未初始化" } }),
            backgroundPlayback, playbackQueue, localVideoCollection, ::createPlaybackController, LogCollector::record,
            com.aritxonly.bdfun.ui.CommentDependencies(
                com.aritxonly.bdfun.feature.comment.application.CommentStateFactory(
                    commentContentRepository, bili.commentImage, commentLikesStore, ::commentAiBlockConfig),
                session, commentLikes, commentLikesStore.generationState, { keyword -> bili.search.mentionUsers(keyword) }, { keyword -> bili.search.users(keyword) },
                { oid, type -> (commentContentRepository.page(CommentQuery(oid, type, 0L), 1) as? com.aritxonly.bdfun.core.common.Outcome.Success)?.value?.items.orEmpty() }),
            danmakuSegmentFeed, com.aritxonly.bdfun.ui.VideoListenHooks({ listenMusic.clearListenListSelection() }, { listenMusic.requestNextEntryAudioOnly() }))
    }
    fun close() { closed = true; closeables.forEach { it() }; closeables.clear(); homeSlot.close(); dynamicFeedSlots.close(); videoReadCache.close(); settings.close(); presentationScope.cancel() }
    fun refreshRemoteSettings() { presentationScope.launch { remoteSettings.refresh() } }
    /** 评论屏蔽设置每次拉取时现读，用户改完下一次刷新/翻页就生效。 */
    private fun commentAiBlockConfig() = com.aritxonly.bdfun.core.domain.CommentAiBlockConfig(
        enabled = settings.repository.message.commentAiBlockEnabled,
        strength = settings.repository.message.commentAiBlockStrength,
        replyMode = settings.repository.message.commentAiBlockReplyMode,
    )
    val sentHistory: SentHistoryStore? by sessionResets.lazy({ context?.let { SentHistoryStore(it.applicationContext, accountId = ::effectiveAccountMid) } }, { it?.onAccountChanged() })
    init {
        if (bili.isLoggedIn) presentationScope.launch { sessionController.refresh() }
        if (bili.isLoggedIn) presentationScope.launch { bili.refreshOAuthTokenIfNeeded() }
        liveUpdateNotifier?.let { n -> presentationScope.launch { playbackSession.state.collect(n::onPlaybackSessionChanged) } }
        presentationScope.launch {
            var previousIdentity = sessionController.identity
            sessionController.state.collect { state ->
                if (state.identity != previousIdentity) {
                    sessionResets.resetAll()
                    previousIdentity = state.identity
                }
            }
        }
        TeakDebugLog.enabled = BuildConfig.DEBUG
        TeakDebugLog.sink = if (BuildConfig.DEBUG) { tag, message -> LogCollector.record(tag, message); if (tag == "MENU") LogCollector.flushSync() } else null
        context?.applicationContext?.let { app -> if (BuildConfig.DEBUG) FreezeWatchdog.start(app) }
    }
}

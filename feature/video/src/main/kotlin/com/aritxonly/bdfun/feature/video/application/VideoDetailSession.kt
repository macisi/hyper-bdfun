package com.aritxonly.bdfun.feature.video.application

import com.aritxonly.bdfun.core.domain.DanmakuVote
import com.aritxonly.bdfun.core.domain.SessionAutoQualityLock
import com.aritxonly.bdfun.core.domain.resolveSessionAutoQuality
import com.aritxonly.bdfun.core.domain.selectManualVideoQuality
import com.aritxonly.bdfun.core.model.video.Quality
import com.aritxonly.bdfun.core.model.video.VideoItem
import com.aritxonly.bdfun.core.model.video.VideoPage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/**
 * 视频详情统一会话模块：将详情加载瀑布流、离线/内存缓存合并、互动乐观更新与 `relationToken` 竞态、
 * 弹幕/字幕/AI 摘要/UP 主元数据及切集回滚收敛到单一纯 Kotlin 接缝背后。
 */
class VideoDetailSession internal constructor(
    internal val detailHolder: VideoDetailStateHolder,
    internal val interactionHolder: VideoInteractionStateHolder,
    internal val metadataHolder: VideoMetadataStateHolder,
    internal var launchRequest: VideoDetailLaunchRequest,
    initialDependencies: VideoDetailSessionDependencies?,
    parentScope: CoroutineScope,
) {
    internal var depsOrNull: VideoDetailSessionDependencies? = initialDependencies
    internal val deps: VideoDetailSessionDependencies
        get() = checkNotNull(depsOrNull) { "VideoDetailSession 尚未绑定宿主依赖" }

    internal var sessionScope: CoroutineScope = newSessionScope(parentScope)
    internal val selectionHolder = createInitialSelectionHolder(launchRequest, initialDependencies)

    internal val effectsChannel = MutableSharedFlow<VideoDetailSessionEffect>(extraBufferCapacity = 32)
    internal val mutableMetaReady = MutableStateFlow(false)
    internal val mutableFailedSwitchPage = MutableStateFlow<VideoPage?>(null)

    private var autoQualityLock = SessionAutoQualityLock()
    private var autoQualityLockKey = ""
    private val metadataCoordinator = SessionMetadataCoordinator(this)

    private val mutableState = MutableStateFlow(
        projectState(
            read = detailHolder.state.value,
            selection = selectionHolder.state.value,
            interaction = interactionHolder.state.value,
            metadata = metadataHolder.state.value,
            metaReady = false,
            failedSwitchPage = null,
        ),
    )

    /** 统一只读详情会话快照。 */
    val state: StateFlow<VideoDetailSessionState> = mutableState.asStateFlow()

    /** 播完自动续播的一次性起播许可。 */
    val continuation: PlaybackContinuationStateHolder get() = detailHolder.continuation

    /** 一次性 UI 副作用事件流（轻提示、弹层控制、进度重置、分享）。 */
    val effects: SharedFlow<VideoDetailSessionEffect> = effectsChannel.asSharedFlow()

    /** 弹幕屏蔽状态持有者。 */
    val danmakuModeration: DanmakuModerationStateHolder get() = metadataHolder.danmakuModeration

    /** 弹幕点赞状态流。 */
    val danmakuVotes: StateFlow<Map<Pair<Long, Long>, DanmakuVote>>
        get() = metadataHolder.danmakuVotes

    /** 启动本次会话的初始视频请求。 */
    val launchVideo: VideoItem get() = launchRequest.video

    /** 竖屏预加载时选定的目标画质。 */
    var preferredQuality: Int = 0
        private set

    /** 竖屏预加载解析出的目标分 P cid。 */
    var preparedCid: Long = 0L
        private set

    /** 竖屏后台预加载协程句柄。 */
    var loading: Job? = null

    /** 当前是否已备好可播流。 */
    val playable: Boolean get() = detailHolder.state.value.playInfo != null

    /** 当前选中分 P 的 bvid。 */
    val currentBvid: String get() = selectionHolder.state.value.bvid

    /** 当前选中分 P 的 cid。 */
    val currentCid: Long get() = selectionHolder.state.value.cid

    private var started = false
    internal var preparedFromPortrait = false
    private var observerJob: Job? = null

    init {
        startStateProjection()
    }

    /** 检查竖屏预加载会话是否匹配当前打开的视频与默认画质。 */
    fun matchesPortraitPreload(video: VideoItem, defaultQuality: Int): Boolean =
        preparedFromPortrait &&
            launchRequest.video.bvid == video.bvid &&
            launchRequest.video.cid == video.cid &&
            preferredQuality == defaultQuality

    /** 将预加载完成的竖屏会话过继给正式详情页宿主并合并依赖。 */
    fun adoptIntoHost(
        request: VideoDetailLaunchRequest,
        dependencies: VideoDetailSessionDependencies,
        hostScope: CoroutineScope,
    ) {
        if (depsOrNull === dependencies && started && sessionScope.coroutineContext[Job]?.isActive == true) return
        observerJob?.cancel()
        sessionScope.cancel()
        sessionScope = newSessionScope(hostScope)
        launchRequest = request
        depsOrNull = dependencies
        started = false
        selectionHolder.clearResumeForAdoptedPreload()
        if (preparedCid > 0L) selectionHolder.restoreCid(preparedCid, request.video.cid)
        mutableMetaReady.value = true
        startStateProjection()
    }

    /** 仅在竖屏信息流预加载期使用：提前拉取流、标签、作者与字幕状态。 */
    suspend fun preloadPortrait(
        quality: Int,
        codec: String,
        cdn: String,
        loggedIn: Boolean,
        onStream: () -> Unit,
    ) {
        preferredQuality = quality
        preparedFromPortrait = true
        val item = launchRequest.video
        coroutineScope {
            detailHolder.load(
                item.bvid,
                quality,
                codec,
                cdn,
                resume = { false },
                requestedCid = item.cid,
                onPartSelected = { part ->
                    preparedCid = part
                    selectionHolder.restoreCid(part, item.cid)
                    val d = requireNotNull(detailHolder.state.value.detail)
                    val isRealBvid = d.bvid.startsWith("BV", ignoreCase = true)
                    metadataCoordinator.skipPortraitTagsKey = d.bvid.takeIf { isRealBvid }?.let { it to part }
                    metadataCoordinator.skipPortraitAuthorMid = d.ownerMid.takeIf { it > 0L }
                    metadataCoordinator.skipPortraitPageKey = d.aid to part
                    interactionHolder.bind(d)
                    val token = interactionHolder.relationToken()
                    val staffToken = interactionHolder.staffRelationToken()
                    launch { metadataHolder.loadOnline(d.aid, part) }
                    if (isRealBvid) launch { metadataHolder.loadTags(d.bvid, part) }
                    launch { metadataHolder.loadSubtitles(d.aid, part) }
                    if (d.ownerMid > 0) {
                        launch {
                            val memberRelations = metadataHolder.loadAuthor(
                                d.ownerMid, loggedIn, d.isFollowed, staffMids = d.staff.map { it.mid },
                            ) { followed, mutual ->
                                interactionHolder.restoreFollowed(followed, token, mutual)
                            }
                            interactionHolder.restoreStaffRelations(memberRelations, staffToken)
                        }
                    }
                },
                onReady = { onStream() },
            )
        }
    }

    /** 注入稍后再看等本地合集；切换本地合集后同步关闭合集订阅状态。 */
    fun setLocalCollection(items: List<VideoItem>, title: String) {
        detailHolder.setLocalCollection(items, title)
    }

    /** 启动详情页完整加载瀑布流与跨持有者元数据协调；同请求幂等。 */
    fun start(portraitActive: Boolean = false) {
        if (started) return
        started = true
        metadataCoordinator.start()
        sessionScope.launch { runInitialWaterfall(portraitActive) }
    }

    /** 刷新收藏面板打开时的预取兜底：未加载成功过则立即补拉。 */
    fun onFavoritesSheetOpened() {
        if (!interactionHolder.state.value.favoritesLoaded && deps.isLoggedIn()) {
            sessionScope.launch { interactionHolder.loadFavorites() }
        }
    }

    /** 当前页退出或重建时释放内部协程任务。 */
    fun close() {
        started = false
        metadataCoordinator.cancelTimer()
        observerJob?.cancel()
        sessionScope.cancel()
    }

    private fun startStateProjection() {
        observerJob?.cancel()
        observerJob = sessionScope.launch {
            combine(
                combine(
                    detailHolder.state,
                    selectionHolder.state,
                    interactionHolder.state,
                    metadataHolder.state,
                    mutableMetaReady,
                ) { read, selection, interaction, metadata, metaReady ->
                    projectState(read, selection, interaction, metadata, metaReady, null)
                },
                mutableFailedSwitchPage,
            ) { projected, failedSwitchPage ->
                projected.copy(failedSwitchPage = failedSwitchPage)
            }.collect { projected ->
                mutableState.value = projected
            }
        }
    }

    private fun projectState(
        read: VideoDetailReadState,
        selection: VideoPlaybackSelection,
        interaction: VideoInteractionState,
        metadata: VideoMetadataState,
        metaReady: Boolean,
        failedSwitchPage: VideoPage?,
    ): VideoDetailSessionState {
        val sanitizedRead = if (read.playInfoCid == selection.cid) read else read.copy(playInfo = null)
        val qualities = sanitizedRead.playInfo?.qualities.orEmpty()
        val quality = resolveQuality(selection, qualities)
        return VideoDetailSessionState(
            video = launchRequest.video,
            read = sanitizedRead,
            selection = selection,
            interaction = interaction,
            metadata = metadata,
            quality = quality,
            loggedIn = depsOrNull?.isLoggedIn?.invoke() == true,
            metaReady = metaReady,
            failedSwitchPage = failedSwitchPage,
        )
    }

    private fun resolveQuality(selection: VideoPlaybackSelection, qualities: List<Quality>): Quality? {
        val automatic = depsOrNull?.automaticQuality ?: return selectManualVideoQuality(qualities, selection.quality)
        if (!selection.autoQuality) {
            autoQualityLockKey = ""
            autoQualityLock = SessionAutoQualityLock()
            return selectManualVideoQuality(qualities, selection.quality)
        }
        val key = "${selection.bvid}:${selection.cid}"
        if (autoQualityLockKey != key) {
            autoQualityLockKey = key
            autoQualityLock = SessionAutoQualityLock()
        }
        val (resolved, updatedLock) = resolveSessionAutoQuality(automatic, key, qualities, autoQualityLock)
        autoQualityLock = updatedLock
        return resolved
    }

    internal fun emitToast(message: String) {
        effectsChannel.tryEmit(VideoDetailSessionEffect.ShowToast(message))
    }

    internal fun emitEffect(effect: VideoDetailSessionEffect) {
        effectsChannel.tryEmit(effect)
    }

    internal fun setFailedSwitchPage(page: VideoPage?) {
        mutableFailedSwitchPage.value = page
    }

    internal fun ensureLogin(): Boolean {
        if (deps.isLoggedIn()) return true
        emitToast("请先登录")
        return false
    }
}

private fun newSessionScope(parent: CoroutineScope): CoroutineScope =
    CoroutineScope(parent.coroutineContext + SupervisorJob(parent.coroutineContext[Job]))

private fun createInitialSelectionHolder(
    request: VideoDetailLaunchRequest,
    deps: VideoDetailSessionDependencies?,
): VideoPlaybackSelectionStateHolder {
    val video = request.video
    val settings = deps?.settings?.invoke()
    val explicit = when {
        request.initialSeekMs > 0L -> request.initialSeekMs
        settings?.resumePlayback == true -> video.startPositionMs
        else -> 0L
    }
    val local = if (explicit <= 0L && settings?.resumePlayback == true) {
        deps.progressResume(video.bvid, video.cid)
    } else {
        0L
    }
    return VideoPlaybackSelectionStateHolder(
        video.bvid,
        video.cid,
        request.defaultQuality,
        if (explicit > 0L) explicit else local,
    )
}
